package com.plankreplay.combat;

import com.plankreplay.replay.ReplayCapture;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HeadIcon;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

/**
 * Maintains a private 20-second ring buffer of recent combat events in memory.
 * Recorded and labelled in memory only; nothing is displayed during gameplay.
 * The buffer is snapshotted after death to render labels into the saved MP4 replay.
 */
public final class CombatTracker
{
	private static final long WINDOW_MS = 20_000;
	private static final int MAX_RECORDED_ATTACKS = 64;
	private static final int MAX_EVENTS = 256;
	private static final int MAX_TICKS = 64;
	private static final int INVENTORY_SLOTS = 28;

	@AllArgsConstructor
	private static final class RecordedAttack
	{
		final long timeMs;
		final int attackTick;
		final int landedTick;
		final String source;
		CombatRecord.AttackStyle style;
		final HeadIcon overheadAtAttack;
		final HeadIcon prevTickOverheadAtAttack;
		final boolean fromProjectile;
	}

	private final Client client;
	private final BooleanSupplier enabled;
	private final BooleanSupplier trackNpcStyles;
	private final Deque<CombatRecord.TickSample> ticks = new ArrayDeque<>();
	private final Deque<RecordedAttack> attacks = new ArrayDeque<>();
	private final Deque<CombatRecord.CombatEvent> events = new ArrayDeque<>();
	private final Map<Projectile, Integer> seenProjectiles = new IdentityHashMap<>();

	/** Preserved history if the player logs out or hops right after dying before the clip finalizes. */
	private List<CombatRecord.TickSample> parkedTicks;
	private List<CombatRecord.CombatEvent> parkedEvents;

	private HeadIcon lastOverhead;
	private int lastOverheadSwitchTick = -1;
	private int lastHp = -1;
	private int lastPrayer = -1;
	private int lastFoodCount = -1;
	private int lastHealHitsplatTick = -1;
	private int[] lastItems;

	public CombatTracker(Client client, BooleanSupplier enabled, BooleanSupplier trackNpcStyles)
	{
		this.client = client;
		this.enabled = enabled;
		this.trackNpcStyles = trackNpcStyles;
	}

	public synchronized void reset()
	{
		clearActive();
		parkedTicks = null;
		parkedEvents = null;
	}

	private void clearActive()
	{
		ticks.clear();
		attacks.clear();
		events.clear();
		seenProjectiles.clear();
		lastOverhead = null;
		lastOverheadSwitchTick = -1;
		lastHp = -1;
		lastPrayer = -1;
		lastFoodCount = -1;
		lastHealHitsplatTick = -1;
		lastItems = null;
	}

	private boolean active()
	{
		return enabled.getAsBoolean()
			&& client.getGameState() == GameState.LOGGED_IN
			&& client.getLocalPlayer() != null;
	}

	@Subscribe
	public synchronized void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN && event.getGameState() != GameState.LOADING)
		{
			// Park recent data so a logout/hop right after death still keeps telemetry for the clip
			if (!ticks.isEmpty() || !events.isEmpty())
			{
				parkedTicks = new ArrayList<>(ticks);
				parkedEvents = new ArrayList<>(events);
			}
			clearActive();
		}
	}

	@Subscribe
	public synchronized void onGameTick(GameTick event)
	{
		if (!active())
		{
			return;
		}
		long now = ReplayCapture.now();
		int tick = client.getTickCount();
		Player local = client.getLocalPlayer();
		int hp = Math.max(0, client.getBoostedSkillLevel(Skill.HITPOINTS));
		int prayer = Math.max(0, client.getBoostedSkillLevel(Skill.PRAYER));
		HeadIcon overhead = local.getOverheadIcon();

		// Ignore overhead clearing caused by hitting 0 HP on death
		boolean alive = hp > 0;
		if (alive && lastHp >= 0 && overhead != lastOverhead)
		{
			lastOverheadSwitchTick = tick;
			if (prayer == 0 && lastPrayer > 0 && overhead == null)
			{
				addNote(CombatRecord.EventKind.PRAYER_DROP, 0, "Out of prayer");
			}
			else if (CombatStyles.isProtectionOverhead(overhead) || CombatStyles.isProtectionOverhead(lastOverhead))
			{
				addNote(CombatRecord.EventKind.PRAYER_SWITCH, 0,
					CombatStyles.overheadLabel(lastOverhead) + " -> " + CombatStyles.overheadLabel(overhead));
			}
		}

		// Detect eating even on ticks where incoming damage exceeded the heal (require lastHp > 0 to ignore respawn)
		int food = countFood();
		int gained = lastHp > 0 ? Math.max(0, hp - lastHp) : 0;
		if (alive && lastHp > 0 && food < lastFoodCount)
		{
			addNote(CombatRecord.EventKind.HEAL, gained, "Ate food");
		}
		else if (alive && gained >= 3 && lastHealHitsplatTick != tick && lastHealHitsplatTick != tick - 1)
		{
			addNote(CombatRecord.EventKind.HEAL, gained, "Healed");
		}

		lastOverhead = overhead;
		lastHp = hp;
		lastPrayer = prayer;
		lastFoodCount = food;

		// Hold on to what was carried at death, as the items go before the clip ends
		int[] items = alive || lastItems == null ? inventory() : lastItems;
		lastItems = Arrays.equals(items, lastItems) ? lastItems : items;

		ticks.addLast(new CombatRecord.TickSample(now, overhead, activeOffensivePrayer(), lastItems));
		prune(now, tick);
	}

	@Subscribe
	public synchronized void onProjectileMoved(ProjectileMoved event)
	{
		if (!active())
		{
			return;
		}
		Player local = client.getLocalPlayer();
		Projectile proj = event.getProjectile();
		if (proj == null || proj.getTargetActor() != local)
		{
			return;
		}
		// Track each projectile instance exactly once by identity
		if (seenProjectiles.containsKey(proj))
		{
			return;
		}
		int tick = client.getTickCount();
		seenProjectiles.put(proj, tick);

		Actor source = proj.getSourceActor();
		boolean isPlayer = source instanceof Player && source != local;
		CombatRecord.AttackStyle style = isPlayer
			? CombatStyles.fromPlayerProjectile(proj.getId())
			: (trackNpcStyles.getAsBoolean() ? CombatStyles.fromNpcProjectile(proj.getId()) : CombatRecord.AttackStyle.UNKNOWN);

		String sourceName = source != null && source.getName() != null
			? Text.removeTags(source.getName())
			: inferSourceName(local);

		int remainingCycles = Math.max(0, proj.getEndCycle() - client.getGameCycle());
		int landedTick = tick + Math.max(1, (remainingCycles + 15) / 30);

		// Replace any unconsumed animation-only record from the same source within 2 ticks to avoid duplicates,
		// preserving the animation's style if this projectile ID is unmapped.
		Iterator<RecordedAttack> it = attacks.iterator();
		while (it.hasNext())
		{
			RecordedAttack existing = it.next();
			if (!existing.fromProjectile && existing.source.equals(sourceName) && tick - existing.attackTick <= 2)
			{
				if (style == CombatRecord.AttackStyle.UNKNOWN)
				{
					style = existing.style;
				}
				it.remove();
			}
		}

		addAttack(new RecordedAttack(ReplayCapture.now(), tick, landedTick, sourceName,
			style, local.getOverheadIcon(), lastOverhead, true));
	}

	@Subscribe
	public synchronized void onAnimationChanged(AnimationChanged event)
	{
		if (!active())
		{
			return;
		}
		Player local = client.getLocalPlayer();
		Actor actor = event.getActor();
		if (actor == null || actor == local || actor.getInteracting() != local)
		{
			return;
		}
		int anim = actor.getAnimation();
		if (anim < 0)
		{
			return;
		}
		boolean isPlayer = actor instanceof Player;
		CombatRecord.AttackStyle style = isPlayer
			? CombatStyles.fromPlayerAnimation(anim)
			: (trackNpcStyles.getAsBoolean() ? CombatStyles.fromNpcAnimation(anim) : CombatRecord.AttackStyle.UNKNOWN);
		if (style == CombatRecord.AttackStyle.UNKNOWN)
		{
			return;
		}
		String sourceName = actor.getName() != null ? Text.removeTags(actor.getName()) : "Unknown";
		int tick = client.getTickCount();

		// If a record from the same source already exists on this tick, upgrade its style if UNKNOWN; otherwise skip
		for (RecordedAttack existing : attacks)
		{
			if (existing.source.equals(sourceName) && Math.abs(tick - existing.attackTick) <= 1)
			{
				if (existing.style == CombatRecord.AttackStyle.UNKNOWN)
				{
					existing.style = style;
				}
				return;
			}
		}

		int landedTick = style == CombatRecord.AttackStyle.MELEE ? tick : tick + 1;
		addAttack(new RecordedAttack(ReplayCapture.now(), tick, landedTick, sourceName,
			style, local.getOverheadIcon(), lastOverhead, false));
	}

	@Subscribe
	public synchronized void onHitsplatApplied(HitsplatApplied event)
	{
		if (!active())
		{
			return;
		}
		Player local = client.getLocalPlayer();
		if (event.getActor() != local)
		{
			return;
		}
		Hitsplat splat = event.getHitsplat();
		int type = splat.getHitsplatType();
		int amount = splat.getAmount();
		int tick = client.getTickCount();
		HeadIcon currentOverhead = local.getOverheadIcon();
		int prayerPoints = Math.max(0, client.getBoostedSkillLevel(Skill.PRAYER));
		boolean fatal = amount > 0 && client.getBoostedSkillLevel(Skill.HITPOINTS) <= 0;

		if (type == HitsplatID.HEAL)
		{
			if (amount > 0)
			{
				lastHealHitsplatTick = tick;
				addNote(CombatRecord.EventKind.HEAL, amount, "Healed");
			}
			return;
		}

		String dot = CombatStyles.dotLabel(type);
		if (dot != null)
		{
			addEvent(CombatRecord.EventKind.DAMAGE, amount, dot, CombatRecord.AttackStyle.DOT,
				CombatRecord.PrayerVerdict.DOT, 0, fatal, CombatRecord.AttackStyle.DOT.label());
			return;
		}

		// Ignore non-HP hitsplats (prayer drain, sanity drain/restore, stat drain, doom stacks, etc.)
		if (!CombatStyles.isDamageOrBlockHitsplat(type))
		{
			return;
		}

		RecordedAttack match = matchAttack(tick);
		String source;
		CombatRecord.AttackStyle style = CombatRecord.AttackStyle.UNKNOWN;
		HeadIcon attackOverhead = currentOverhead;
		HeadIcon prevAttackOverhead = lastOverhead;
		int attackTick = tick;
		if (match != null)
		{
			attacks.remove(match);
			source = match.source;
			style = match.style;
			attackOverhead = match.overheadAtAttack;
			prevAttackOverhead = match.prevTickOverheadAtAttack;
			attackTick = match.attackTick;
		}
		else
		{
			source = amount > 0 && trackNpcStyles.getAsBoolean() ? adjacentHazardNpc(local) : null;
			if (source != null)
			{
				style = CombatRecord.AttackStyle.HAZARD;
			}
			else
			{
				source = inferSourceName(local);
			}
		}

		// Skip unclassified 0-damage blocks; keep all known-style 0s (both on-pray and off-pray) for fair accuracy
		if (amount == 0 && !style.isPrayable())
		{
			return;
		}

		CombatRecord.PrayerVerdict verdict;
		int lateByTicks = 0;
		String detail;
		if (style == CombatRecord.AttackStyle.HAZARD)
		{
			verdict = CombatRecord.PrayerVerdict.HAZARD;
			detail = style.label();
		}
		else if (style.isPrayable())
		{
			String result = "off-pray";
			verdict = CombatRecord.PrayerVerdict.OFF_PRAY;
			if (CombatStyles.protectsAgainst(attackOverhead, style))
			{
				verdict = CombatRecord.PrayerVerdict.ON_PRAY;
				result = "on-pray";
			}
			else if (CombatStyles.protectsAgainst(currentOverhead, style))
			{
				// The switch shows on the player before GameTick records it, so a change since then happened this tick
				int switchTick = currentOverhead == lastOverhead && lastOverheadSwitchTick >= attackTick
					? lastOverheadSwitchTick : tick;
				lateByTicks = Math.max(1, switchTick - attackTick);
				result = lateByTicks + "t late";
			}
			else if (attackOverhead == null && CombatStyles.protectsAgainst(prevAttackOverhead, style))
			{
				result = "dropped pray";
			}
			detail = style.label() + ", " + result;
		}
		else if (!CombatStyles.isProtectionOverhead(currentOverhead) || prayerPoints == 0)
		{
			verdict = CombatRecord.PrayerVerdict.UNPROTECTED;
			detail = prayerPoints == 0 ? "0 prayer" : "no pray";
		}
		else
		{
			verdict = CombatRecord.PrayerVerdict.UNKNOWN;
			detail = "praying " + CombatStyles.overheadLabel(currentOverhead);
		}
		addEvent(CombatRecord.EventKind.DAMAGE, amount, source, style, verdict, lateByTicks, fatal, detail);
	}

	private RecordedAttack matchAttack(int tick)
	{
		RecordedAttack best = null;
		int bestScore = Integer.MAX_VALUE;
		for (RecordedAttack attack : attacks)
		{
			if (tick < attack.attackTick || tick - attack.attackTick > 7)
			{
				continue;
			}
			int delta = Math.abs(tick - attack.landedTick);
			if (delta > 2)
			{
				continue;
			}
			int score = delta * 10 + (attack.fromProjectile ? 0 : 3) + (attack.style.isPrayable() ? 0 : 5);
			if (score < bestScore)
			{
				bestScore = score;
				best = attack;
			}
		}
		return best;
	}

	private String adjacentHazardNpc(Player local)
	{
		WorldView view = client.getTopLevelWorldView();
		if (view == null)
		{
			return null;
		}
		for (NPC npc : view.npcs())
		{
			String hazard = CombatStyles.hazardNpcName(npc.getId());
			if (hazard != null && npc.getWorldLocation().distanceTo(local.getWorldLocation()) <= 2)
			{
				return hazard;
			}
		}
		return null;
	}

	private String inferSourceName(Player local)
	{
		WorldView view = client.getTopLevelWorldView();
		if (view == null)
		{
			return "Unknown";
		}
		if (isPvp())
		{
			Actor pker = view.players().stream()
				.filter(p -> p != local && p.getInteracting() == local && p.getName() != null)
				.min(Comparator.comparingInt(p -> p.getWorldLocation().distanceTo(local.getWorldLocation())))
				.orElse(null);
			if (pker != null)
			{
				return Text.removeTags(pker.getName());
			}
		}
		Actor npc = view.npcs().stream()
			.filter(n ->
			{
				NPCComposition c = n.getTransformedComposition();
				return c != null && c.isInteractible() && !c.isFollower() && c.getCombatLevel() > 0
					&& n.getInteracting() == local && n.getName() != null;
			})
			.min(Comparator.comparingInt(n -> n.getWorldLocation().distanceTo(local.getWorldLocation())))
			.orElse(null);
		return npc != null ? Text.removeTags(npc.getName()) : "Unknown";
	}

	private boolean isPvp()
	{
		return client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) > 0
			|| WorldType.isPvpWorld(client.getWorldType());
	}

	private String activeOffensivePrayer()
	{
		if (client.getVarbitValue(VarbitID.PRAYER_PIETY) != 0) return "Piety";
		if (client.getVarbitValue(VarbitID.PRAYER_RIGOUR) != 0) return "Rigour";
		if (client.getVarbitValue(VarbitID.PRAYER_AUGURY) != 0) return "Augury";
		if (client.getVarbitValue(VarbitID.PRAYER_DEADEYE) != 0) return "Deadeye";
		if (client.getVarbitValue(VarbitID.PRAYER_MYSTICVIGOUR) != 0) return "Mystic Vigour";
		if (client.getVarbitValue(VarbitID.PRAYER_CHIVALRY) != 0) return "Chivalry";
		if (client.getVarbitValue(VarbitID.PRAYER_EAGLEEYE) != 0) return "Eagle Eye";
		if (client.getVarbitValue(VarbitID.PRAYER_MYSTICMIGHT) != 0) return "Mystic Might";
		return "";
	}

	private int[] inventory()
	{
		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		if (inv == null)
		{
			return null;
		}
		int[] items = new int[INVENTORY_SLOTS * 2];
		for (int i = 0; i < INVENTORY_SLOTS; i++)
		{
			Item item = inv.getItem(i);
			boolean empty = item == null || item.getId() < 0 || item.getQuantity() <= 0;
			items[i * 2] = empty ? -1 : item.getId();
			items[i * 2 + 1] = empty ? 0 : item.getQuantity();
		}
		return items;
	}

	private int countFood()
	{
		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		if (inv == null)
		{
			return 0;
		}
		int count = 0;
		for (Item item : inv.getItems())
		{
			if (item.getId() >= 0
				&& Arrays.asList(client.getItemDefinition(item.getId()).getInventoryActions()).contains("Eat"))
			{
				count++;
			}
		}
		return count;
	}

	private void addAttack(RecordedAttack attack)
	{
		attacks.addLast(attack);
		while (attacks.size() > MAX_RECORDED_ATTACKS)
		{
			attacks.removeFirst();
		}
	}

	private void addNote(CombatRecord.EventKind kind, int amount, String text)
	{
		addEvent(kind, amount, text, CombatRecord.AttackStyle.UNKNOWN, CombatRecord.PrayerVerdict.UNKNOWN, 0, false, "");
	}

	private void addEvent(CombatRecord.EventKind kind, int amount, String source, CombatRecord.AttackStyle style,
		CombatRecord.PrayerVerdict verdict, int lateByTicks, boolean fatal, String detail)
	{
		events.addLast(new CombatRecord.CombatEvent(ReplayCapture.now(), kind, amount, source, style, verdict,
			lateByTicks, fatal, detail));
		while (events.size() > MAX_EVENTS)
		{
			events.removeFirst();
		}
	}

	private void prune(long now, int tick)
	{
		long cutoff = now - WINDOW_MS;
		while (!ticks.isEmpty() && (ticks.peekFirst().getTimeMs() < cutoff || ticks.size() > MAX_TICKS))
		{
			ticks.removeFirst();
		}
		while (!events.isEmpty() && events.peekFirst().getTimeMs() < cutoff)
		{
			events.removeFirst();
		}
		attacks.removeIf(a -> a.timeMs < cutoff || tick - a.attackTick > 12);
		seenProjectiles.entrySet().removeIf(e -> tick - e.getValue() > 15);
		if (seenProjectiles.size() > 128)
		{
			seenProjectiles.clear();
		}
		if (parkedTicks != null && !ticks.isEmpty() && ticks.peekFirst().getTimeMs() > cutoff)
		{
			parkedTicks = null;
			parkedEvents = null;
		}
	}

	/**
	 * Captures an immutable snapshot aligned to the replay clip's monotonic time bounds.
	 * Uses parked telemetry if the player logged out or hopped before the clip finalized.
	 */
	public synchronized CombatRecord.Snapshot snapshot(long clipStartMs, long clipEndMs, boolean test)
	{
		List<CombatRecord.TickSample> outTicks = collectTicks(ticks, clipStartMs, clipEndMs);
		List<CombatRecord.CombatEvent> outEvents = collectEvents(events, clipStartMs, clipEndMs);

		if (outTicks.isEmpty() && outEvents.isEmpty() && parkedTicks != null)
		{
			outTicks = collectTicks(parkedTicks, clipStartMs, clipEndMs);
			outEvents = collectEvents(parkedEvents, clipStartMs, clipEndMs);
			parkedTicks = null;
			parkedEvents = null;
		}

		// Ensure at most one hit is flagged FATAL (the last fatal hit, or last damage hit if HP hit 0 afterwards)
		if (test)
		{
			for (int i = 0; i < outEvents.size(); i++)
			{
				if (outEvents.get(i).isFatal())
				{
					outEvents.set(i, outEvents.get(i).withFatal(false));
				}
			}
		}
		else
		{
			int lastFatal = -1;
			for (int i = outEvents.size() - 1; i >= 0; i--)
			{
				if (outEvents.get(i).isFatal())
				{
					if (lastFatal < 0)
					{
						lastFatal = i;
					}
					else
					{
						outEvents.set(i, outEvents.get(i).withFatal(false));
					}
				}
			}
			if (lastFatal < 0)
			{
				for (int i = outEvents.size() - 1; i >= 0; i--)
				{
					CombatRecord.CombatEvent e = outEvents.get(i);
					if (e.getKind() == CombatRecord.EventKind.DAMAGE && e.getAmount() > 0)
					{
						outEvents.set(i, e.withFatal(true));
						break;
					}
				}
			}
		}
		return new CombatRecord.Snapshot(outTicks, outEvents);
	}

	/** Reaches back a little further than the clip, so its first moments still have an overhead to show. */
	private static List<CombatRecord.TickSample> collectTicks(Collection<CombatRecord.TickSample> source,
		long clipStartMs, long clipEndMs)
	{
		return source.stream()
			.filter(t -> t.getTimeMs() >= clipStartMs - 1_000 && t.getTimeMs() <= clipEndMs)
			.map(t -> t.withTimeMs(Math.max(0, t.getTimeMs() - clipStartMs)))
			.collect(Collectors.toList());
	}

	private static List<CombatRecord.CombatEvent> collectEvents(Collection<CombatRecord.CombatEvent> source,
		long clipStartMs, long clipEndMs)
	{
		return source.stream()
			.filter(e -> e.getTimeMs() >= clipStartMs && e.getTimeMs() <= clipEndMs)
			.map(e -> e.withTimeMs(e.getTimeMs() - clipStartMs))
			.collect(Collectors.toCollection(ArrayList::new));
	}
}
