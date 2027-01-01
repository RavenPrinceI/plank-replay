package com.plankreplay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.plankreplay.combat.CombatRecord;
import com.plankreplay.combat.CombatStyles;
import com.plankreplay.combat.CombatTracker;
import com.plankreplay.combat.OverlayOptions;
import com.plankreplay.replay.ReplayCapture;
import com.plankreplay.replay.ReplayOverlay;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HeadIcon;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public class CombatAnalysisTest
{
	private static NPC mockNpc(String name, WorldPoint loc, Player interacting, boolean follower, int combatLevel)
	{
		NPC npc = mock(NPC.class);
		NPCComposition comp = mock(NPCComposition.class);
		when(npc.getName()).thenReturn(name);
		when(npc.getWorldLocation()).thenReturn(loc);
		when(npc.getInteracting()).thenReturn(interacting);
		when(npc.getTransformedComposition()).thenReturn(comp);
		when(comp.isInteractible()).thenReturn(true);
		when(comp.isFollower()).thenReturn(follower);
		when(comp.getCombatLevel()).thenReturn(combatLevel);
		return npc;
	}

	@SuppressWarnings("unchecked")
	private static Client mockBaseClient(Player local, List<NPC> npcList)
	{
		Client client = mock(Client.class);
		WorldView view = mock(WorldView.class);
		IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
		when(npcs.iterator()).thenAnswer(inv -> npcList.iterator());
		when(npcs.stream()).thenAnswer(inv -> npcList.stream());
		doReturn(npcs).when(view).npcs();

		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getLocalPlayer()).thenReturn(local);
		when(client.getTopLevelWorldView()).thenReturn(view);
		when(client.getWorldType()).thenReturn(EnumSet.noneOf(WorldType.class));
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(0);
		when(client.getRealSkillLevel(Skill.HITPOINTS)).thenReturn(99);
		when(client.getBoostedSkillLevel(Skill.PRAYER)).thenReturn(60);
		when(local.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
		return client;
	}

	private static HitsplatApplied damage(Player target, int amount)
	{
		Hitsplat splat = mock(Hitsplat.class);
		when(splat.getHitsplatType()).thenReturn(amount == 0 ? HitsplatID.BLOCK_ME : HitsplatID.DAMAGE_ME);
		when(splat.getAmount()).thenReturn(amount);
		HitsplatApplied applied = new HitsplatApplied();
		applied.setActor(target);
		applied.setHitsplat(splat);
		return applied;
	}

	@Test
	public void classifiesVerifiedGamevalStylesAndProtectionOverheads()
	{
		assertEquals(CombatRecord.AttackStyle.MAGIC, CombatStyles.fromPlayerAnimation(AnimationID.TOA_SOT_CAST_B));
		assertEquals(CombatRecord.AttackStyle.MAGIC, CombatStyles.fromPlayerAnimation(AnimationID.POG_WARPED_SCEPTRE_ATTACK));
		assertEquals(CombatRecord.AttackStyle.UNKNOWN, CombatStyles.fromPlayerAnimation(AnimationID.DH_SWORD_UPDATE_BLOCK));
		assertEquals(CombatRecord.AttackStyle.MELEE, CombatStyles.fromPlayerAnimation(AnimationID.HUMAN_DRAGON_CLAWS_SPEC));
		assertEquals(CombatRecord.AttackStyle.RANGED, CombatStyles.fromPlayerAnimation(AnimationID.XBOWS_HUMAN_FIRE_AND_RELOAD_PVN));

		// Verify corrected boss projectile mappings
		assertEquals(CombatRecord.AttackStyle.MAGIC, CombatStyles.fromNpcProjectile(SpotanimID.PROJECTILE_MUSPAH_ATTACK_MAGIC_01));
		assertEquals(CombatRecord.AttackStyle.RANGED, CombatStyles.fromNpcProjectile(SpotanimID.PROJECTILE_MUSPAH_ATTACK_RANGED_01));
		assertEquals(CombatRecord.AttackStyle.MAGIC, CombatStyles.fromNpcProjectile(SpotanimID.ZEBAK_MAGE_PROJANIM_SPLIT));
		assertEquals(CombatRecord.AttackStyle.RANGED, CombatStyles.fromNpcProjectile(SpotanimID.ZEBAK_RANGED_FRAGMENT01));
		assertEquals(CombatRecord.AttackStyle.MAGIC, CombatStyles.fromNpcProjectile(SpotanimID.TOB_SOTETSEG_MAGING));
		assertEquals(CombatRecord.AttackStyle.UNKNOWN, CombatStyles.fromNpcProjectile(SpotanimID.TOB_SOTETSEG_SHAREDATTACK));
		assertEquals(CombatRecord.AttackStyle.RANGED, CombatStyles.fromNpcProjectile(SpotanimID.OLM_WEAK_RANGE_PROJ));
		assertEquals(CombatRecord.AttackStyle.MELEE, CombatStyles.fromNpcProjectile(SpotanimID.OLM_WEAK_MELEE_PROJ));
		assertEquals(CombatRecord.AttackStyle.UNKNOWN, CombatStyles.fromNpcAnimation(AnimationID.HUNLLEF_ATTACK_SPECIAL));

		assertEquals("Venom", CombatStyles.dotLabel(HitsplatID.VENOM));
		assertEquals("Burn", CombatStyles.dotLabel(HitsplatID.BURN));

		assertTrue(CombatStyles.protectsAgainst(HeadIcon.MAGIC, CombatRecord.AttackStyle.MAGIC));
		assertTrue(CombatStyles.protectsAgainst(HeadIcon.RANGED, CombatRecord.AttackStyle.RANGED));
		assertTrue(CombatStyles.protectsAgainst(HeadIcon.MELEE, CombatRecord.AttackStyle.MELEE));
		assertFalse(CombatStyles.protectsAgainst(HeadIcon.RANGED, CombatRecord.AttackStyle.MAGIC));
		assertFalse(CombatStyles.protectsAgainst(null, CombatRecord.AttackStyle.MELEE));
	}

	@Test
	public void trackerMeasuresExactLateSwitchTicksAndCountsZeroDamageOffPray()
	{
		Player local = mock(Player.class);
		NPC hunllef = mock(NPC.class);
		when(hunllef.getName()).thenReturn("Corrupted Hunllef");
		Client client = mockBaseClient(local, Collections.emptyList());

		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;

		// Tick 10: Hunllef launches MAGIC projectile while player prays RANGED
		when(client.getTickCount()).thenReturn(10);
		when(client.getGameCycle()).thenReturn(100);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(60);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.RANGED);
		tracker.onGameTick(new GameTick());

		Projectile proj = mock(Projectile.class);
		when(proj.getTargetActor()).thenReturn(local);
		when(proj.getSourceActor()).thenReturn(hunllef);
		when(proj.getId()).thenReturn(SpotanimID.CRYSTAL_HUNLLEF_MAGIC_TRAVEL);
		when(proj.getStartCycle()).thenReturn(100);
		when(proj.getEndCycle()).thenReturn(220); // 4 ticks flight -> lands tick 14

		ProjectileMoved moved = new ProjectileMoved();
		moved.setProjectile(proj);
		tracker.onProjectileMoved(moved);

		// Tick 13: Player switches to MAGIC (3 ticks after attack tick 10)
		when(client.getTickCount()).thenReturn(13);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MAGIC);
		tracker.onGameTick(new GameTick());

		// Tick 14: Projectile lands for 0 damage (off-pray 0 must still count!)
		when(client.getTickCount()).thenReturn(14);
		tracker.onHitsplatApplied(damage(local, 0));

		CombatRecord.Snapshot snap = tracker.snapshot(startMs, ReplayCapture.now() + 500, false);
		CombatRecord.CombatEvent ev = snap.getEvents().stream()
			.filter(e -> e.getKind() == CombatRecord.EventKind.DAMAGE)
			.findFirst().orElse(null);
		assertNotNull(ev);
		assertEquals(CombatRecord.PrayerVerdict.OFF_PRAY, ev.getVerdict());
		assertEquals(3, ev.getLateByTicks());
		assertTrue(ev.getDetail().contains("3t late"));
	}

	@Test
	public void deduplicatesRepeatedProjectileEventsAndDoesNotStealHazardHit()
	{
		Player local = mock(Player.class);
		NPC hunllef = mock(NPC.class);
		when(hunllef.getName()).thenReturn("Corrupted Hunllef");
		NPC tornado = mock(NPC.class);
		when(tornado.getId()).thenReturn(NpcID.CRYSTAL_HUNLLEF_CRYSTALS_HM);
		when(tornado.getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, 0));

		Client client = mockBaseClient(local, Collections.singletonList(tornado));
		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;

		when(client.getTickCount()).thenReturn(20);
		when(client.getGameCycle()).thenReturn(200);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(80);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MAGIC);

		// Same Projectile instance fires ProjectileMoved on tick 20 AND tick 21
		Projectile proj = mock(Projectile.class);
		when(proj.getTargetActor()).thenReturn(local);
		when(proj.getSourceActor()).thenReturn(hunllef);
		when(proj.getId()).thenReturn(SpotanimID.CRYSTAL_HUNLLEF_MAGIC_TRAVEL_HM);
		when(proj.getStartCycle()).thenReturn(200);
		when(proj.getEndCycle()).thenReturn(260);

		ProjectileMoved m1 = new ProjectileMoved();
		m1.setProjectile(proj);
		tracker.onProjectileMoved(m1);

		when(client.getTickCount()).thenReturn(21);
		when(client.getGameCycle()).thenReturn(202);
		ProjectileMoved m2 = new ProjectileMoved();
		m2.setProjectile(proj);
		tracker.onProjectileMoved(m2);

		// Tick 22: First hitsplat consumes Hunllef's magic attack; second hitsplat is tornado hazard
		when(client.getTickCount()).thenReturn(22);
		tracker.onHitsplatApplied(damage(local, 10));

		tracker.onHitsplatApplied(damage(local, 15));

		CombatRecord.Snapshot snap = tracker.snapshot(startMs, ReplayCapture.now() + 500, false);
		assertEquals(2, snap.getEvents().size());
		assertEquals(CombatRecord.PrayerVerdict.ON_PRAY, snap.getEvents().get(0).getVerdict());
		assertEquals("Corrupted Tornado", snap.getEvents().get(1).getSource());
		assertEquals(CombatRecord.PrayerVerdict.HAZARD, snap.getEvents().get(1).getVerdict());
	}

	@Test
	public void preservesTelemetryAcrossLogoutAndDetectsEatingThroughDamage()
	{
		Player local = mock(Player.class);
		Client client = mockBaseClient(local, Collections.emptyList());

		ItemContainer inv = mock(ItemContainer.class);
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inv);
		ItemComposition shark = mock(ItemComposition.class);
		when(shark.getInventoryActions()).thenReturn(new String[] {"Eat", null, null, null, "Drop"});
		when(client.getItemDefinition(385)).thenReturn(shark);

		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;

		// Tick 30: 70 HP, 2 sharks
		when(client.getTickCount()).thenReturn(30);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(70);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MAGIC);
		when(inv.getItems()).thenReturn(new Item[] {new Item(385, 1), new Item(385, 1)});
		tracker.onGameTick(new GameTick());

		// Tick 31: ate 1 shark (+20) on same tick as a 35 hit -> net HP drops to 55
		when(client.getTickCount()).thenReturn(31);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(55);
		when(inv.getItems()).thenReturn(new Item[] {new Item(385, 1)});
		tracker.onGameTick(new GameTick());

		// Tick 32: hits 0 HP and overhead clears -> must NOT log a false prayer switch
		when(client.getTickCount()).thenReturn(32);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(0);
		when(local.getOverheadIcon()).thenReturn(null);
		tracker.onGameTick(new GameTick());

		// Player logs out before clip finishes -> parked telemetry must still be returned by snapshot()
		GameStateChanged logout = new GameStateChanged();
		logout.setGameState(GameState.LOGIN_SCREEN);
		tracker.onGameStateChanged(logout);

		CombatRecord.Snapshot snap = tracker.snapshot(startMs, ReplayCapture.now() + 500, false);
		assertEquals(3, snap.getTicks().size());
		assertTrue(snap.getEvents().stream().anyMatch(e -> e.getKind() == CombatRecord.EventKind.HEAL && "Ate food".equals(e.getSource())));
		assertFalse(snap.getEvents().stream().anyMatch(e -> e.getKind() == CombatRecord.EventKind.PRAYER_SWITCH));
	}

	@Test
	@SuppressWarnings("unchecked")
	public void unmatchedHitNamesTheAttackingBossOrPkerButNotPetsOrFriends()
	{
		Player self = mock(Player.class);
		Player friend = mock(Player.class);
		when(friend.getName()).thenReturn("Friend");
		when(friend.getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, 0));
		when(friend.getInteracting()).thenReturn(self);
		NPC pet = mockNpc("Vorki", new WorldPoint(3200, 3201, 0), self, true, 100);
		NPC boss = mockNpc("Corrupted Hunllef", new WorldPoint(3208, 3200, 0), self, false, 894);
		NPC banker = mockNpc("Banker", new WorldPoint(3200, 3201, 0), null, false, 0);

		Client client = mockBaseClient(self, Arrays.asList(pet, banker, boss));
		IndexedObjectSet<Player> players = mock(IndexedObjectSet.class);
		when(players.stream()).thenAnswer(inv -> Arrays.asList(self, friend).stream());
		WorldView view = client.getTopLevelWorldView();
		doReturn(players).when(view).players();
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(80);

		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;
		tracker.onHitsplatApplied(damage(self, 10));
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(1);
		tracker.onHitsplatApplied(damage(self, 11));

		List<CombatRecord.CombatEvent> events = tracker.snapshot(startMs, ReplayCapture.now() + 500, false).getEvents();
		assertEquals("Corrupted Hunllef", events.get(0).getSource());
		assertEquals("Friend", events.get(1).getSource());
	}

	@Test
	public void lastDamageIsFatalInADeathButNotInATestClip()
	{
		Player local = mock(Player.class);
		Client client = mockBaseClient(local, Collections.emptyList());
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(40);
		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;
		tracker.onHitsplatApplied(damage(local, 10));
		tracker.onHitsplatApplied(damage(local, 30));

		List<CombatRecord.CombatEvent> death = tracker.snapshot(startMs, ReplayCapture.now() + 500, false).getEvents();
		assertFalse(death.get(0).isFatal());
		assertTrue(death.get(1).isFatal());
		assertTrue(tracker.snapshot(startMs, ReplayCapture.now() + 500, true).getEvents().stream()
			.noneMatch(CombatRecord.CombatEvent::isFatal));
	}

	@Test
	public void ignoresNonHpHitsplatsAndMarksAtMostOneFatalHit()
	{
		Player local = mock(Player.class);
		NPC whisperer = mock(NPC.class);
		when(whisperer.getName()).thenReturn("The Whisperer");
		Client client = mockBaseClient(local, Collections.emptyList());

		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;

		when(client.getTickCount()).thenReturn(70);
		when(client.getGameCycle()).thenReturn(700);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(50);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MAGIC);

		Projectile proj = mock(Projectile.class);
		when(proj.getTargetActor()).thenReturn(local);
		when(proj.getSourceActor()).thenReturn(whisperer);
		when(proj.getId()).thenReturn(SpotanimID.PROJ_WHISPERER_01_MAGIC_01);
		when(proj.getStartCycle()).thenReturn(700);
		when(proj.getEndCycle()).thenReturn(760);
		ProjectileMoved pm = new ProjectileMoved();
		pm.setProjectile(proj);
		tracker.onProjectileMoved(pm);

		// Tick 72: non-HP splats arrive first and must NOT consume the Whisperer projectile or log as damage
		when(client.getTickCount()).thenReturn(72);
		for (int nonHpType : new int[]
		{
			HitsplatID.PRAYER_DRAIN,
			HitsplatID.SANITY_DRAIN,
			HitsplatID.SANITY_RESTORE,
			HitsplatID.CYAN_UP,
			HitsplatID.DISEASE_BLOCKED
		})
		{
			Hitsplat s = mock(Hitsplat.class);
			when(s.getHitsplatType()).thenReturn(nonHpType);
			when(s.getAmount()).thenReturn(5);
			HitsplatApplied a = new HitsplatApplied();
			a.setActor(local);
			a.setHitsplat(s);
			tracker.onHitsplatApplied(a);
		}

		// Two real hits arrive at 0 HP: first consumes the preserved Whisperer magic projectile, only the last is FATAL
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(0);
		tracker.onHitsplatApplied(damage(local, 20));
		tracker.onHitsplatApplied(damage(local, 15));

		List<CombatRecord.CombatEvent> events = tracker.snapshot(startMs, ReplayCapture.now() + 500, false).getEvents();
		assertEquals(2, events.size());
		assertEquals("The Whisperer", events.get(0).getSource());
		assertEquals(CombatRecord.AttackStyle.MAGIC, events.get(0).getStyle());
		assertEquals(CombatRecord.PrayerVerdict.ON_PRAY, events.get(0).getVerdict());
		assertFalse(events.get(0).isFatal());
		assertEquals(15, events.get(1).getAmount());
		assertTrue(events.get(1).isFatal());
	}

	@Test
	public void mergesAnimationAndProjectileFromSameAttackerWithoutDuplicate()
	{
		Player local = mock(Player.class);
		Player pker = mock(Player.class);
		when(pker.getName()).thenReturn("PKer");
		when(pker.getInteracting()).thenReturn(local);
		when(pker.getAnimation()).thenReturn(AnimationID.XBOWS_HUMAN_FIRE_AND_RELOAD);

		Client client = mockBaseClient(local, Collections.emptyList());
		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;

		when(client.getTickCount()).thenReturn(40);
		when(client.getGameCycle()).thenReturn(400);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(70);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.RANGED);

		AnimationChanged animEv = new AnimationChanged();
		animEv.setActor(pker);
		tracker.onAnimationChanged(animEv);

		Projectile bolt = mock(Projectile.class);
		when(bolt.getTargetActor()).thenReturn(local);
		when(bolt.getSourceActor()).thenReturn(pker);
		when(bolt.getId()).thenReturn(SpotanimID.DRAGON_CROSSBOWBOLT_TRAVEL);
		when(bolt.getStartCycle()).thenReturn(400);
		when(bolt.getEndCycle()).thenReturn(460);

		ProjectileMoved projEv = new ProjectileMoved();
		projEv.setProjectile(bolt);
		tracker.onProjectileMoved(projEv);

		// First hit consumes the merged projectile; second hit has no leftover spare record
		when(client.getTickCount()).thenReturn(42);
		tracker.onHitsplatApplied(damage(local, 14));

		tracker.onHitsplatApplied(damage(local, 9));

		CombatRecord.Snapshot snap = tracker.snapshot(startMs, ReplayCapture.now() + 500, false);
		assertEquals(2, snap.getEvents().size());
		assertEquals(CombatRecord.AttackStyle.RANGED, snap.getEvents().get(0).getStyle());
		assertEquals(CombatRecord.AttackStyle.UNKNOWN, snap.getEvents().get(1).getStyle());
	}

	@Test
	public void unmappedProjectilePreservesAnimationStyleInBothEventOrders()
	{
		for (boolean projectileFirst : new boolean[] {false, true})
		{
			Player local = mock(Player.class);
			Player pker = mock(Player.class);
			when(pker.getName()).thenReturn("PKer");
			when(pker.getInteracting()).thenReturn(local);
			when(pker.getAnimation()).thenReturn(AnimationID.XBOWS_HUMAN_FIRE_AND_RELOAD);

			Client client = mockBaseClient(local, Collections.emptyList());
			CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
			long startMs = ReplayCapture.now() - 500;

			when(client.getTickCount()).thenReturn(50);
			when(client.getGameCycle()).thenReturn(500);
			when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(70);
			when(local.getOverheadIcon()).thenReturn(HeadIcon.RANGED);

			AnimationChanged animEv = new AnimationChanged();
			animEv.setActor(pker);

			Projectile unmappedBolt = mock(Projectile.class);
			when(unmappedBolt.getTargetActor()).thenReturn(local);
			when(unmappedBolt.getSourceActor()).thenReturn(pker);
			when(unmappedBolt.getId()).thenReturn(1181); // unmapped ACB spec bolt
			when(unmappedBolt.getStartCycle()).thenReturn(500);
			when(unmappedBolt.getEndCycle()).thenReturn(560);
			ProjectileMoved projEv = new ProjectileMoved();
			projEv.setProjectile(unmappedBolt);

			if (projectileFirst)
			{
				tracker.onProjectileMoved(projEv);
				tracker.onAnimationChanged(animEv);
			}
			else
			{
				tracker.onAnimationChanged(animEv);
				tracker.onProjectileMoved(projEv);
			}

			when(client.getTickCount()).thenReturn(52);
			tracker.onHitsplatApplied(damage(local, 30));

			CombatRecord.Snapshot snap = tracker.snapshot(startMs, ReplayCapture.now() + 500, false);
			assertEquals(1, snap.getEvents().size());
			assertEquals(CombatRecord.AttackStyle.RANGED, snap.getEvents().get(0).getStyle());
			assertEquals(CombatRecord.PrayerVerdict.ON_PRAY, snap.getEvents().get(0).getVerdict());
		}
	}

	@Test
	public void realTickOrderComputesExactLateTicksAfterIntermediateSwitchAndOneTickEarlyDrop()
	{
		Player local = mock(Player.class);
		NPC hunllef = mock(NPC.class);
		when(hunllef.getName()).thenReturn("Corrupted Hunllef");
		Client client = mockBaseClient(local, Collections.emptyList());

		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;

		// Tick 9: overhead is MAGIC for 1 tick only, then GameTick posts at end of tick 9
		when(client.getTickCount()).thenReturn(9);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(80);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MAGIC);
		tracker.onGameTick(new GameTick());

		// Tick 10: overhead dropped to null right as MAGIC projectile launches; GameTick posts AFTER events
		when(client.getTickCount()).thenReturn(10);
		when(client.getGameCycle()).thenReturn(100);
		when(local.getOverheadIcon()).thenReturn(null);
		Projectile p1 = mock(Projectile.class);
		when(p1.getTargetActor()).thenReturn(local);
		when(p1.getSourceActor()).thenReturn(hunllef);
		when(p1.getId()).thenReturn(SpotanimID.CRYSTAL_HUNLLEF_MAGIC_TRAVEL);
		when(p1.getStartCycle()).thenReturn(100);
		when(p1.getEndCycle()).thenReturn(190); // lands tick 13
		ProjectileMoved m1 = new ProjectileMoved();
		m1.setProjectile(p1);
		tracker.onProjectileMoved(m1);
		tracker.onGameTick(new GameTick());

		// Tick 11: player switches to MELEE (wrong prayer) -> GameTick records switch on tick 11
		when(client.getTickCount()).thenReturn(11);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MELEE);
		tracker.onGameTick(new GameTick());

		// Tick 13: player switches to MAGIC right as p1 lands (BEFORE tick 13 GameTick) -> must be 3t late, not 1t late
		when(client.getTickCount()).thenReturn(13);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MAGIC);
		tracker.onHitsplatApplied(damage(local, 35));
		tracker.onGameTick(new GameTick());

		// Tick 14: player had MAGIC on tick 13 only, drops to null on tick 14 as MAGIC projectile launches -> earlyDrop!
		when(client.getTickCount()).thenReturn(14);
		when(client.getGameCycle()).thenReturn(220);
		when(local.getOverheadIcon()).thenReturn(null);
		Projectile p2 = mock(Projectile.class);
		when(p2.getTargetActor()).thenReturn(local);
		when(p2.getSourceActor()).thenReturn(hunllef);
		when(p2.getId()).thenReturn(SpotanimID.CRYSTAL_HUNLLEF_MAGIC_TRAVEL);
		when(p2.getStartCycle()).thenReturn(220);
		when(p2.getEndCycle()).thenReturn(250); // lands tick 15
		ProjectileMoved m2 = new ProjectileMoved();
		m2.setProjectile(p2);
		tracker.onProjectileMoved(m2);
		tracker.onGameTick(new GameTick());

		when(client.getTickCount()).thenReturn(15);
		tracker.onHitsplatApplied(damage(local, 32));

		CombatRecord.Snapshot snap = tracker.snapshot(startMs, ReplayCapture.now() + 500, false);
		List<CombatRecord.CombatEvent> dmg = snap.getEvents().stream()
			.filter(e -> e.getKind() == CombatRecord.EventKind.DAMAGE).collect(Collectors.toList());
		assertEquals(2, dmg.size());
		assertEquals(3, dmg.get(0).getLateByTicks());
		assertTrue(dmg.get(0).getDetail().contains("3t late"));
		assertTrue(dmg.get(1).getDetail().contains("dropped pray"));
	}

	@Test
	public void inventoryIsFollowedUntilDeathAndKeptAfterIt()
	{
		Player local = mock(Player.class);
		Client client = mockBaseClient(local, Collections.emptyList());
		ItemContainer inv = mock(ItemContainer.class);
		when(inv.getItems()).thenReturn(new Item[0]);
		when(inv.getItem(0)).thenReturn(new Item(385, 1));
		when(inv.getItem(27)).thenReturn(new Item(560, 50));
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inv);
		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now();

		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(30);
		tracker.onGameTick(new GameTick());
		when(inv.getItem(0)).thenReturn(null);
		tracker.onGameTick(new GameTick());
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(0);
		when(inv.getItem(27)).thenReturn(null);
		tracker.onGameTick(new GameTick());

		List<CombatRecord.TickSample> ticks = tracker.snapshot(startMs, ReplayCapture.now(), false).getTicks();
		assertEquals(56, ticks.get(0).getItems().length);
		assertEquals(385, ticks.get(0).getItems()[0]);
		assertEquals("eaten", -1, ticks.get(1).getItems()[0]);
		assertEquals("still carried at death", 560, ticks.get(2).getItems()[54]);
		assertEquals(50, ticks.get(2).getItems()[55]);
	}

	private static BufferedImage overlay(boolean bar, boolean graph, boolean prayer, boolean log, int time)
	{
		CombatRecord.Snapshot combat = new CombatRecord.Snapshot(
			Collections.singletonList(new CombatRecord.TickSample(8000, HeadIcon.MAGIC, "Rigour", null)),
			Arrays.asList(
				new CombatRecord.CombatEvent(8000, CombatRecord.EventKind.PRAYER_SWITCH, 0, "Range -> Mage",
					CombatRecord.AttackStyle.UNKNOWN, CombatRecord.PrayerVerdict.UNKNOWN, 0, false, ""),
				new CombatRecord.CombatEvent(10000, CombatRecord.EventKind.DAMAGE, 44, "Corrupted Hunllef",
					CombatRecord.AttackStyle.MAGIC, CombatRecord.PrayerVerdict.OFF_PRAY, 1, true, "Magic, 1t late")));
		BufferedImage image = new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		new ReplayOverlay(new OverlayOptions(bar, graph, prayer, log, false), combat, null, null)
			.draw(g, 960, 540, t -> t < 10000 ? 44 : 0, 99, 42, 77, 0, 10000, 13000, time);
		g.dispose();
		return image;
	}

	private static boolean drawn(BufferedImage image, int x, int y, int w, int h)
	{
		return Arrays.stream(image.getRGB(x, y, w, h, null, 0, w)).anyMatch(rgb -> (rgb & 0xFFFFFF) != 0);
	}

	@Test
	public void overlaysDrawOnlyWhatIsTurnedOn()
	{
		BufferedImage all = overlay(true, true, true, true, 10200);
		assertTrue("log", drawn(all, 0, 0, 480, 100));
		assertTrue("tally", drawn(all, 700, 0, 260, 40));
		assertTrue("status bar", drawn(all, 0, 500, 960, 40));
		assertFalse("the scene stays clear", drawn(all, 0, 100, 960, 400));

		assertFalse("all off", drawn(overlay(false, false, false, false, 10200), 0, 0, 960, 540));
		assertFalse("no tally without prayer labels", drawn(overlay(true, true, false, true, 10200), 700, 0, 260, 40));
		assertFalse("no switches without prayer labels", drawn(overlay(false, false, false, true, 8200), 0, 0, 960, 540));
		assertFalse("no tally before a hit", drawn(overlay(false, false, true, true, 8200), 700, 0, 260, 40));
		assertFalse("log lines expire", drawn(overlay(false, false, false, true, 13900), 0, 0, 960, 540));
	}

	@Test
	public void statusBarIsReadableForLowHpAndLowPrayerLevels()
	{
		BufferedImage image = new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		// 17 of 99 hitpoints, and a full 43 Prayer
		new ReplayOverlay(new OverlayOptions(true, true, false, false, false),
			new CombatRecord.Snapshot(Collections.emptyList(), Collections.emptyList()), null, null)
			.draw(g, 960, 540, t -> t < 10000 ? 17 : 0, 99, 43, 43, 0, 10000, 13000, 9000);
		g.dispose();
		assertEquals("the graph fills its height", 0x00DF00, image.getRGB(300, 509) & 0xFFFFFF);
		assertEquals("the prayer bar is full", 0x52D4E8, image.getRGB(190, 528) & 0xFFFFFF);
	}

	@Test
	public void telemetryIsRecordedOnlyForOverlaysThatShowIt()
	{
		assertTrue(new OverlayOptions(true, false, true, false, false).anyTelemetryNeeded());
		assertTrue(new OverlayOptions(false, false, false, true, false).anyTelemetryNeeded());
		assertFalse(new OverlayOptions(true, false, false, false, false).anyTelemetryNeeded());
		assertFalse(new OverlayOptions(false, true, true, false, false).anyTelemetryNeeded());
	}
}
