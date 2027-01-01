package com.plankreplay.combat;

import com.plankreplay.replay.ReplayCapture;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HeadIcon;
import net.runelite.api.Hitsplat;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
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
 * Keeps a lightweight rolling 20-second ring buffer of per-tick prayers, incoming attacks,
 * damage hitsplats, and healing events. All reads happen on the client thread; analysis runs
 * only after death on a background thread.
 */
public final class CombatTracker
{
	private static final long WINDOW_MS = 20_000;
	private static final int MAX_PENDING_ATTACKS = 64;
	private static final int MAX_EVENTS = 256;
	private static final int MAX_TICKS = 64;

	private static final class RawTick
	{
		final long timeMs;
		final int tick;
		final int hp;
		final int maxHp;
		final int prayer;
		final HeadIcon overhead;
		final String offensive;
		final boolean switched;
		final boolean flicked;

		RawTick(long timeMs, int tick, int hp, int maxHp, int prayer, HeadIcon overhead,
			String offensive, boolean switched, boolean flicked)
		{
			this.timeMs = timeMs;
			this.tick = tick;
			this.hp = hp;
			this.maxHp = maxHp;
			this.prayer = prayer;
			this.overhead = overhead;
			this.offensive = offensive;
			this.switched = switched;
			this.flicked = flicked;
		}
	}

	private static final class PendingAttack
	{
		final long timeMs;
		final int launchTick;
		final int impactTick;
		final String source;
		final boolean isPlayer;
		final CombatRecord.AttackStyle style;
		final HeadIcon overheadAtLaunch;
		final boolean fromProjectile;
		boolean consumed;

		PendingAttack(long timeMs, int launchTick, int impactTick, String source, boolean isPlayer,
			CombatRecord.AttackStyle style, HeadIcon overheadAtLaunch, boolean fromProjectile)
		{
			this.timeMs = timeMs;
			this.launchTick = launchTick;
			this.impactTick = impactTick;
			this.source = source;
			this.isPlayer = isPlayer;
			this.style = style;
			this.overheadAtLaunch = overheadAtLaunch;
			this.fromProjectile = fromProjectile;
		}
	}

	private static final class RawEvent
	{
		final long timeMs;
		final int tick;
		final CombatRecord.EventKind kind;
		final int amount;
		final String source;
		final CombatRecord.AttackStyle style;
		final CombatRecord.PrayerVerdict verdict;
		final HeadIcon overheadAtImpact;
		final HeadIcon overheadAtLaunch;
		final boolean lateSwitch;
		final boolean earlyDrop;
		final boolean fatal;
		final String detail;

		RawEvent(long timeMs, int tick, CombatRecord.EventKind kind, int amount, String source,
			CombatRecord.AttackStyle style, CombatRecord.PrayerVerdict verdict,
			HeadIcon overheadAtImpact, HeadIcon overheadAtLaunch,
			boolean lateSwitch, boolean earlyDrop, boolean fatal, String detail)
		{
			this.timeMs = timeMs;
			this.tick = tick;
			this.kind = kind;
			this.amount = amount;
			this.source = source;
			this.style = style;
			this.verdict = verdict;
			this.overheadAtImpact = overheadAtImpact;
			this.overheadAtLaunch = overheadAtLaunch;
			this.lateSwitch = lateSwitch;
			this.earlyDrop = earlyDrop;
			this.fatal = fatal;
			this.detail = detail;
		}
	}

	private final Client client;
	private final BooleanSupplier enabled;
	private final BooleanSupplier trackBossStyles;
	private final Deque<RawTick> ticks = new ArrayDeque<>();
	private final Deque<PendingAttack> attacks = new ArrayDeque<>();
	private final Deque<RawEvent> events = new ArrayDeque<>();
	private HeadIcon lastOverhead;
	private HeadIcon prevTickOverhead;
	private int lastHp = -1;
	private int lastPrayer = -1;
	private int lastFoodCount = -1;
	private int lastTickSeen = -1;

	public CombatTracker(Client client, BooleanSupplier enabled, BooleanSupplier trackBossStyles)
	{
		this.client = client;
		this.enabled = enabled;
		this.trackBossStyles = trackBossStyles;
	}

	public synchronized void reset()
	{
		ticks.clear();
		attacks.clear();
		events.clear();
		lastOverhead = null;
		prevTickOverhead = null;
		lastHp = -1;
		lastPrayer = -1;
		lastFoodCount = -1;
		lastTickSeen = -1;
	}

	private boolean active()
	{
		return enabled.getAsBoolean()
			&& client.getGameState() == GameState.LOGGED_IN
			&& client.getLocalPlayer() != null;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN && event.getGameState() != GameState.LOADING)
		{
			reset();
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
		int maxHp = client.getRealSkillLevel(Skill.HITPOINTS);
		int prayer = Math.max(0, client.getBoostedSkillLevel(Skill.PRAYER));
		HeadIcon overhead = local.getOverheadIcon();
		String offensive = activeOffensivePrayer();

		boolean switched = lastTickSeen >= 0 && overhead != lastOverhead;
		boolean flicked = switched && overhead != null && (lastOverhead == null || prayer == lastPrayer);

		if (switched)
		{
			if (prayer == 0 && lastPrayer > 0 && overhead == null)
			{
				addEvent(new RawEvent(now, tick, CombatRecord.EventKind.PRAYER_DROP, 0, "Prayer",
					CombatRecord.AttackStyle.UNKNOWN, CombatRecord.PrayerVerdict.UNPROTECTED,
					null, lastOverhead, false, false, false, "Out of prayer"));
			}
			else if (CombatStyles.isProtectionOverhead(overhead) || CombatStyles.isProtectionOverhead(lastOverhead))
			{
				String detail = CombatStyles.overheadLabel(lastOverhead) + " -> " + CombatStyles.overheadLabel(overhead);
				addEvent(new RawEvent(now, tick, CombatRecord.EventKind.PRAYER_SWITCH, 0, "Prayer",
					CombatRecord.AttackStyle.UNKNOWN, CombatRecord.PrayerVerdict.UNKNOWN,
					overhead, lastOverhead, false, false, false, detail));
			}
		}

		// Detect healing (food/brew/natural heal)
		int foodNow = countFood(client);
		if (lastHp >= 0 && hp > lastHp && lastHp > 0)
		{
			int gained = hp - lastHp;
			// Ignore small +1 natural regen unless food was consumed
			boolean consumedFood = lastFoodCount >= 0 && foodNow < lastFoodCount;
			if (gained >= 3 || consumedFood)
			{
				String label = consumedFood ? "Ate food" : "Healed";
				addEvent(new RawEvent(now, tick, CombatRecord.EventKind.HEAL, gained, label,
					CombatRecord.AttackStyle.UNKNOWN, CombatRecord.PrayerVerdict.UNKNOWN,
					overhead, overhead, false, false, false, "+" + gained + " HP"));
			}
		}

		prevTickOverhead = lastOverhead;
		lastOverhead = overhead;
		lastHp = hp;
		lastPrayer = prayer;
		lastFoodCount = foodNow;
		lastTickSeen = tick;

		ticks.addLast(new RawTick(now, tick, hp, maxHp, prayer, overhead, offensive, switched, flicked));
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
		var proj = event.getProjectile();
		if (proj == null || proj.getTargetActor() != local)
		{
			return;
		}
		int cycle = client.getGameCycle();
		// Record near launch so we capture the player's overhead on the attack roll tick
		if (cycle > proj.getStartCycle() + 2)
		{
			return;
		}
		Actor source = proj.getSourceActor();
		boolean isPlayer = source instanceof Player && source != local;
		CombatRecord.AttackStyle style = isPlayer
			? CombatStyles.fromPlayerProjectile(proj.getId())
			: (trackBossStyles.getAsBoolean() ? CombatStyles.fromNpcProjectile(proj.getId()) : CombatRecord.AttackStyle.UNKNOWN);

		String sourceName = source != null && source.getName() != null
			? Text.removeTags(source.getName())
			: inferSourceName(local);

		int tick = client.getTickCount();
		int remainingCycles = Math.max(0, proj.getEndCycle() - cycle);
		int impactTick = tick + Math.max(1, (remainingCycles + 15) / 30);

		// Avoid duplicate records for the same projectile within the same launch tick
		for (PendingAttack existing : attacks)
		{
			if (existing.fromProjectile && existing.launchTick == tick && existing.impactTick == impactTick
				&& existing.style == style && existing.source.equals(sourceName))
			{
				return;
			}
		}
		addAttack(new PendingAttack(ReplayCapture.now(), tick, impactTick, sourceName, isPlayer,
			style, local.getOverheadIcon(), true));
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
			: (trackBossStyles.getAsBoolean() ? CombatStyles.fromNpcAnimation(anim) : CombatRecord.AttackStyle.UNKNOWN);
		if (style == CombatRecord.AttackStyle.UNKNOWN)
		{
			return;
		}
		String sourceName = actor.getName() != null ? Text.removeTags(actor.getName()) : "Unknown";
		int tick = client.getTickCount();
		int impactTick = style == CombatRecord.AttackStyle.MELEE ? tick : tick + 1;
		addAttack(new PendingAttack(ReplayCapture.now(), tick, impactTick, sourceName, isPlayer,
			style, local.getOverheadIcon(), false));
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
		long now = ReplayCapture.now();
		int tick = client.getTickCount();
		HeadIcon currentOverhead = local.getOverheadIcon();
		int prayerPoints = Math.max(0, client.getBoostedSkillLevel(Skill.PRAYER));
		int hpNow = Math.max(0, client.getBoostedSkillLevel(Skill.HITPOINTS));

		if (CombatStyles.isHealHitsplat(type))
		{
			if (amount > 0)
			{
				addEvent(new RawEvent(now, tick, CombatRecord.EventKind.HEAL, amount, "Healed",
					CombatRecord.AttackStyle.UNKNOWN, CombatRecord.PrayerVerdict.UNKNOWN,
					currentOverhead, currentOverhead, false, false, false, "+" + amount + " HP"));
			}
			return;
		}

		// DoT hitsplats (poison, venom, burn, bleed, corruption, disease, doom)
		String dot = CombatStyles.dotLabel(type);
		if (dot != null)
		{
			addEvent(new RawEvent(now, tick, CombatRecord.EventKind.DAMAGE, amount, dot,
				CombatRecord.AttackStyle.DOT, CombatRecord.PrayerVerdict.DOT,
				currentOverhead, currentOverhead, false, false, hpNow == 0 && amount > 0, dot));
			return;
		}

		// Skip zero-damage blocks unless we want to count successful on-pray blocks
		PendingAttack match = matchAttack(tick);
		String hazardNpc = trackBossStyles.getAsBoolean() ? adjacentHazardNpc(local) : null;

		String source;
		CombatRecord.AttackStyle style;
		HeadIcon launchOverhead;
		if (match != null)
		{
			match.consumed = true;
			source = match.source;
			style = match.style;
			launchOverhead = match.overheadAtLaunch;
		}
		else if (hazardNpc != null && amount > 0)
		{
			source = hazardNpc;
			style = CombatRecord.AttackStyle.HAZARD;
			launchOverhead = currentOverhead;
		}
		else
		{
			source = inferSourceName(local);
			style = CombatRecord.AttackStyle.UNKNOWN;
			launchOverhead = currentOverhead;
		}

		// If it's a 0-damage block with unknown style, skip cluttering the event feed
		if (amount == 0 && style == CombatRecord.AttackStyle.UNKNOWN)
		{
			return;
		}

		CombatRecord.PrayerVerdict verdict;
		boolean lateSwitch = false;
		boolean earlyDrop = false;
		if (style == CombatRecord.AttackStyle.HAZARD)
		{
			verdict = CombatRecord.PrayerVerdict.HAZARD;
		}
		else if (style.isTribrid())
		{
			if (CombatStyles.protectsAgainst(launchOverhead, style))
			{
				verdict = CombatRecord.PrayerVerdict.ON_PRAY;
			}
			else
			{
				verdict = CombatRecord.PrayerVerdict.OFF_PRAY;
				if (CombatStyles.protectsAgainst(currentOverhead, style))
				{
					lateSwitch = true;
				}
				else if (CombatStyles.protectsAgainst(prevTickOverhead, style) && launchOverhead == null)
				{
					earlyDrop = true;
				}
			}
		}
		else if (!CombatStyles.isProtectionOverhead(currentOverhead) || prayerPoints == 0)
		{
			verdict = CombatRecord.PrayerVerdict.UNPROTECTED;
		}
		else
		{
			verdict = CombatRecord.PrayerVerdict.UNKNOWN;
		}

		// For 0-damage blocks on a known style, only log if we were ON_PRAY (clean flick!)
		if (amount == 0 && verdict != CombatRecord.PrayerVerdict.ON_PRAY)
		{
			return;
		}

		boolean fatal = hpNow == 0 && amount > 0;
		String detail = buildDetail(style, verdict, currentOverhead, lateSwitch, earlyDrop, prayerPoints);
		addEvent(new RawEvent(now, tick, CombatRecord.EventKind.DAMAGE, amount, source,
			style, verdict, currentOverhead, launchOverhead, lateSwitch, earlyDrop, fatal, detail));
	}

	private static String buildDetail(CombatRecord.AttackStyle style, CombatRecord.PrayerVerdict verdict,
		HeadIcon currentOverhead, boolean lateSwitch, boolean earlyDrop, int prayerPoints)
	{
		switch (verdict)
		{
			case ON_PRAY:
				return style.label() + " · ON-PRAY";
			case OFF_PRAY:
				if (lateSwitch)
				{
					return style.label() + " · 1T LATE";
				}
				if (earlyDrop)
				{
					return style.label() + " · DROPPED PRAY";
				}
				return style.label() + " · OFF-PRAY";
			case UNPROTECTED:
				return prayerPoints == 0 ? "0 PRAYER" : "NO PRAY";
			case HAZARD:
				return "HAZARD";
			case DOT:
				return "DOT";
			default:
				return "Pray " + CombatStyles.overheadLabel(currentOverhead);
		}
	}

	private PendingAttack matchAttack(int tick)
	{
		PendingAttack best = null;
		int bestScore = Integer.MAX_VALUE;
		for (PendingAttack attack : attacks)
		{
			if (attack.consumed)
			{
				continue;
			}
			if (tick < attack.launchTick || tick - attack.launchTick > 7)
			{
				continue;
			}
			int delta = Math.abs(tick - attack.impactTick);
			if (delta > 2)
			{
				continue;
			}
			// Prefer exact impact-tick projectile matches over animations
			int score = delta * 10 + (attack.fromProjectile ? 0 : 3) + (attack.style.isTribrid() ? 0 : 5);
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
		boolean pvp = isPvp();
		if (pvp)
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

	public static int countFood(Client client)
	{
		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		if (inv == null)
		{
			return 0;
		}
		int count = 0;
		for (Item item : inv.getItems())
		{
			if (item.getId() >= 0)
			{
				ItemComposition comp = client.getItemDefinition(item.getId());
				if (comp != null && isFood(comp))
				{
					count++;
				}
			}
		}
		return count;
	}

	private static boolean isFood(ItemComposition item)
	{
		String name = item.getName();
		if (name == null)
		{
			return false;
		}
		if (name.startsWith("Saradomin brew"))
		{
			return true;
		}
		String[] actions = item.getInventoryActions();
		return actions != null && Arrays.asList(actions).contains("Eat") && !name.toLowerCase().contains("rock cake");
	}

	private void addAttack(PendingAttack attack)
	{
		attacks.addLast(attack);
		while (attacks.size() > MAX_PENDING_ATTACKS)
		{
			attacks.removeFirst();
		}
	}

	private void addEvent(RawEvent event)
	{
		events.addLast(event);
		while (events.size() > MAX_EVENTS)
		{
			events.removeFirst();
		}
	}

	private void prune(long now, int tick)
	{
		long cutoff = now - WINDOW_MS;
		while (!ticks.isEmpty() && (ticks.peekFirst().timeMs < cutoff || ticks.size() > MAX_TICKS))
		{
			ticks.removeFirst();
		}
		while (!events.isEmpty() && events.peekFirst().timeMs < cutoff)
		{
			events.removeFirst();
		}
		Iterator<PendingAttack> it = attacks.iterator();
		while (it.hasNext())
		{
			PendingAttack a = it.next();
			if (a.consumed || a.timeMs < cutoff || tick - a.launchTick > 12)
			{
				it.remove();
			}
		}
	}

	/**
	 * Captures an immutable snapshot aligned to the replay clip's time origin ({@code deathTimeMs - 10_000}).
	 * Safe to call on the client thread or worker thread.
	 */
	public synchronized CombatRecord.Snapshot snapshot(long clipStartMs, long clipEndMs,
		int foodLeftAtDeath, String killerName, boolean pvp, boolean test)
	{
		List<CombatRecord.TickSample> outTicks = new ArrayList<>();
		for (RawTick t : ticks)
		{
			if (t.timeMs < clipStartMs - 1_000 || t.timeMs > clipEndMs)
			{
				continue;
			}
			int rel = (int) Math.max(0, t.timeMs - clipStartMs);
			outTicks.add(new CombatRecord.TickSample(rel, t.tick, t.hp, t.maxHp, t.prayer,
				t.overhead, t.offensive, t.switched, t.flicked));
		}

		List<CombatRecord.CombatEvent> outEvents = new ArrayList<>();
		for (RawEvent e : events)
		{
			if (e.timeMs < clipStartMs || e.timeMs > clipEndMs)
			{
				continue;
			}
			int rel = (int) (e.timeMs - clipStartMs);
			outEvents.add(new CombatRecord.CombatEvent(rel, e.tick, e.kind, e.amount, e.source,
				e.style, e.verdict, e.overheadAtImpact, e.overheadAtLaunch,
				e.lateSwitch, e.earlyDrop, e.fatal, e.detail));
		}

		// Mark the last damage event as fatal if none was already flagged and this is a real death
		if (!test)
		{
			boolean hasFatal = outEvents.stream().anyMatch(CombatRecord.CombatEvent::isFatal);
			if (!hasFatal)
			{
				for (int i = outEvents.size() - 1; i >= 0; i--)
				{
					CombatRecord.CombatEvent e = outEvents.get(i);
					if (e.getKind() == CombatRecord.EventKind.DAMAGE && e.getAmount() > 0)
					{
						outEvents.set(i, new CombatRecord.CombatEvent(e.getTimeMs(), e.getTick(), e.getKind(),
							e.getAmount(), e.getSource(), e.getStyle(), e.getVerdict(),
							e.getOverheadAtImpact(), e.getOverheadAtLaunch(),
							e.isLateSwitch(), e.isEarlyDrop(), true, e.getDetail()));
						break;
					}
				}
			}
		}

		return new CombatRecord.Snapshot(outTicks, outEvents, foodLeftAtDeath, killerName, pvp, test);
	}
}
