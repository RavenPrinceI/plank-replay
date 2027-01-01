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
import com.plankreplay.combat.CombatSummary;
import com.plankreplay.combat.CombatTracker;
import com.plankreplay.combat.OverlayOptions;
import com.plankreplay.replay.ReplayCapture;
import com.plankreplay.replay.ReplayOverlay;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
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
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public class CombatAnalysisTest
{
	@Test
	public void classifiesStylesAndProtectionOverheads()
	{
		assertEquals(CombatRecord.AttackStyle.MAGIC, CombatStyles.fromPlayerAnimation(9493));
		assertEquals(CombatRecord.AttackStyle.MELEE, CombatStyles.fromPlayerAnimation(7514));
		assertEquals(CombatRecord.AttackStyle.RANGED, CombatStyles.fromPlayerAnimation(7552));

		assertEquals(CombatRecord.AttackStyle.MAGIC, CombatStyles.fromNpcProjectile(1707));
		assertEquals(CombatRecord.AttackStyle.RANGED, CombatStyles.fromNpcProjectile(1711));
		assertEquals(CombatRecord.AttackStyle.HAZARD, CombatStyles.fromNpcProjectile(1481));

		assertEquals("Venom", CombatStyles.dotLabel(HitsplatID.VENOM));
		assertEquals("Burn", CombatStyles.dotLabel(HitsplatID.BURN));

		assertTrue(CombatStyles.protectsAgainst(HeadIcon.MAGIC, CombatRecord.AttackStyle.MAGIC));
		assertTrue(CombatStyles.protectsAgainst(HeadIcon.RANGED, CombatRecord.AttackStyle.RANGED));
		assertTrue(CombatStyles.protectsAgainst(HeadIcon.MELEE, CombatRecord.AttackStyle.MELEE));
		assertFalse(CombatStyles.protectsAgainst(HeadIcon.RANGED, CombatRecord.AttackStyle.MAGIC));
		assertFalse(CombatStyles.protectsAgainst(null, CombatRecord.AttackStyle.MELEE));
	}

	@Test
	public void analyzesPrayerAccuracyBurstFoodAndPlaceholders()
	{
		List<CombatRecord.TickSample> ticks = Arrays.asList(
			new CombatRecord.TickSample(2000, 100, 88, 99, 60, HeadIcon.RANGED, "Rigour", false, false),
			new CombatRecord.TickSample(4400, 104, 76, 99, 58, HeadIcon.RANGED, "Rigour", false, false),
			new CombatRecord.TickSample(6800, 108, 64, 99, 55, HeadIcon.MAGIC, "Rigour", true, true),
			new CombatRecord.TickSample(8600, 111, 44, 99, 52, HeadIcon.RANGED, "Rigour", true, false),
			new CombatRecord.TickSample(9800, 113, 0, 99, 50, HeadIcon.MAGIC, "Rigour", true, false)
		);

		List<CombatRecord.CombatEvent> events = Arrays.asList(
			new CombatRecord.CombatEvent(2400, 101, CombatRecord.EventKind.DAMAGE, 12, "Corrupted Hunllef",
				CombatRecord.AttackStyle.RANGED, CombatRecord.PrayerVerdict.ON_PRAY,
				HeadIcon.RANGED, HeadIcon.RANGED, false, false, false, "Ranged · ON-PRAY"),
			new CombatRecord.CombatEvent(4800, 105, CombatRecord.EventKind.DAMAGE, 0, "Corrupted Hunllef",
				CombatRecord.AttackStyle.RANGED, CombatRecord.PrayerVerdict.ON_PRAY,
				HeadIcon.RANGED, HeadIcon.RANGED, false, false, false, "Ranged · ON-PRAY"),
			new CombatRecord.CombatEvent(5400, 106, CombatRecord.EventKind.HEAL, 20, "Ate food",
				CombatRecord.AttackStyle.UNKNOWN, CombatRecord.PrayerVerdict.UNKNOWN,
				HeadIcon.RANGED, HeadIcon.RANGED, false, false, false, "+20 HP"),
			new CombatRecord.CombatEvent(8600, 111, CombatRecord.EventKind.DAMAGE, 24, "Corrupted Tornado",
				CombatRecord.AttackStyle.HAZARD, CombatRecord.PrayerVerdict.HAZARD,
				HeadIcon.RANGED, HeadIcon.RANGED, false, false, false, "HAZARD"),
			new CombatRecord.CombatEvent(9800, 113, CombatRecord.EventKind.DAMAGE, 44, "Corrupted Hunllef",
				CombatRecord.AttackStyle.MAGIC, CombatRecord.PrayerVerdict.OFF_PRAY,
				HeadIcon.MAGIC, HeadIcon.RANGED, true, false, true, "Magic · 1T LATE")
		);

		CombatRecord.Snapshot snap = new CombatRecord.Snapshot(ticks, events, 5, "Corrupted Hunllef", false, false);
		CombatSummary summary = CombatSummary.analyze(snap);

		assertEquals(80, summary.getTotalDamage());
		assertEquals(20, summary.getTotalHealed());
		assertEquals(1, summary.getEatCount());
		assertEquals(5, summary.getFoodLeftAtDeath());
		assertEquals(4400, summary.getMsSinceLastEat());
		assertEquals(2, summary.getOnPrayHits());
		assertEquals(1, summary.getOffPrayHits());
		assertEquals(67, summary.onPrayPercent());
		assertEquals(1, summary.getLateSwitches());
		assertEquals(68, summary.getBurstDamage());
		assertEquals(1200, summary.getBurstWindowMs());
		assertEquals(2, summary.getBurstHitCount());
		assertEquals(24, summary.getHazardDamage());
		assertNotNull(summary.getKillingBlow());
		assertEquals(44, summary.getKillingBlow().getAmount());
		assertEquals("Corrupted Hunllef", summary.getBySource().get(0).getSource());
		assertEquals(56, summary.getBySource().get(0).getTotalDamage());
		assertEquals("Corrupted Tornado", summary.getBySource().get(1).getSource());
		assertEquals(24, summary.getBySource().get(1).getTotalDamage());
		assertTrue(summary.getCallouts().stream().anyMatch(c -> c.contains("1t late")));
		assertTrue(summary.getCallouts().stream().anyMatch(c -> c.contains("5 food left")));

		String formatted = PlankReplayPlugin.formatMessage(
			"%USERNAME% died to %KILLER% | %ONPRAY% | %BURST% | %FOOD% | %SUMMARY%",
			"RavenPrinceI", "Corrupted Hunllef", 302, summary);
		assertTrue(formatted.contains("67% (2/3)"));
		assertTrue(formatted.contains("68 dmg in 1.2s"));
		assertTrue(formatted.contains("5 food left"));
		assertTrue(formatted.contains("Fatal: 44 (1t late)"));
	}

	@Test
	@SuppressWarnings("unchecked")
	public void trackerDetectsLatePrayerSwitchBetweenLaunchAndImpact()
	{
		Client client = mock(Client.class);
		Player local = mock(Player.class);
		NPC hunllef = mock(NPC.class);
		WorldView view = mock(WorldView.class);
		IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
		when(npcs.iterator()).thenAnswer(inv -> Collections.<NPC>emptyList().iterator());
		when(npcs.stream()).thenAnswer(inv -> Collections.<NPC>emptyList().stream());
		doReturn(npcs).when(view).npcs();

		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getLocalPlayer()).thenReturn(local);
		when(client.getTopLevelWorldView()).thenReturn(view);
		when(client.getWorldType()).thenReturn(EnumSet.noneOf(WorldType.class));
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(0);
		when(client.getBoostedSkillLevel(Skill.PRAYER)).thenReturn(55);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(0);
		when(hunllef.getName()).thenReturn("Corrupted Hunllef");

		CombatTracker tracker = new CombatTracker(client, () -> true, () -> true);
		long startMs = ReplayCapture.now() - 500;

		// Tick 10: Hunllef launches a MAGIC projectile (1707) while player is still praying RANGED
		when(client.getTickCount()).thenReturn(10);
		when(client.getGameCycle()).thenReturn(100);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.RANGED);

		Projectile proj = mock(Projectile.class);
		when(proj.getTargetActor()).thenReturn(local);
		when(proj.getSourceActor()).thenReturn(hunllef);
		when(proj.getId()).thenReturn(1707);
		when(proj.getStartCycle()).thenReturn(100);
		when(proj.getEndCycle()).thenReturn(160); // ~2 ticks flight -> impact tick 12

		ProjectileMoved moved = new ProjectileMoved();
		moved.setProjectile(proj);
		tracker.onProjectileMoved(moved);

		// Tick 12: Player switched to MAGIC right as the projectile lands (1t late!)
		when(client.getTickCount()).thenReturn(12);
		when(local.getOverheadIcon()).thenReturn(HeadIcon.MAGIC);

		Hitsplat splat = mock(Hitsplat.class);
		when(splat.getHitsplatType()).thenReturn(HitsplatID.DAMAGE_ME);
		when(splat.getAmount()).thenReturn(41);

		HitsplatApplied applied = new HitsplatApplied();
		applied.setActor(local);
		applied.setHitsplat(splat);
		tracker.onHitsplatApplied(applied);

		CombatRecord.Snapshot snap = tracker.snapshot(startMs, ReplayCapture.now() + 500, 3, "Corrupted Hunllef", false, false);
		assertEquals(1, snap.getEvents().size());
		CombatRecord.CombatEvent ev = snap.getEvents().get(0);
		assertEquals(CombatRecord.AttackStyle.MAGIC, ev.getStyle());
		assertEquals(CombatRecord.PrayerVerdict.OFF_PRAY, ev.getVerdict());
		assertTrue(ev.isLateSwitch());
		assertTrue(ev.isFatal());
		assertEquals(HeadIcon.RANGED, ev.getOverheadAtLaunch());
		assertEquals(HeadIcon.MAGIC, ev.getOverheadAtImpact());
	}

	@Test
	public void countsEdibleFoodAndBrewsExcludingRockCake()
	{
		Client client = mock(Client.class);
		ItemContainer inv = mock(ItemContainer.class);
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inv);
		when(inv.getItems()).thenReturn(new Item[]
		{
			new Item(385, 1),  // Shark
			new Item(6685, 1), // Saradomin brew(4)
			new Item(7510, 1), // Dwarven rock cake
			new Item(995, 100) // Coins
		});

		ItemComposition shark = mock(ItemComposition.class);
		when(shark.getName()).thenReturn("Shark");
		when(shark.getInventoryActions()).thenReturn(new String[] {"Eat", null, null, null, "Drop"});

		ItemComposition brew = mock(ItemComposition.class);
		when(brew.getName()).thenReturn("Saradomin brew(4)");
		when(brew.getInventoryActions()).thenReturn(new String[] {"Drink", null, null, null, "Drop"});

		ItemComposition cake = mock(ItemComposition.class);
		when(cake.getName()).thenReturn("Dwarven rock cake");
		when(cake.getInventoryActions()).thenReturn(new String[] {"Eat", "Guzzle", null, null, "Drop"});

		ItemComposition coins = mock(ItemComposition.class);
		when(coins.getName()).thenReturn("Coins");
		when(coins.getInventoryActions()).thenReturn(new String[] {null, null, null, null, "Drop"});

		when(client.getItemDefinition(385)).thenReturn(shark);
		when(client.getItemDefinition(6685)).thenReturn(brew);
		when(client.getItemDefinition(7510)).thenReturn(cake);
		when(client.getItemDefinition(995)).thenReturn(coins);

		assertEquals(2, CombatTracker.countFood(client));
	}

	@Test
	public void overlayRendersLiveHudAndRecapCardAndRespectsAllTogglesOff()
	{
		List<ReplayOverlay.HpPoint> series = Arrays.asList(
			new ReplayOverlay.HpPoint(0, 99, 99),
			new ReplayOverlay.HpPoint(5000, 72, 99),
			new ReplayOverlay.HpPoint(8000, 44, 99),
			new ReplayOverlay.HpPoint(10000, 0, 99),
			new ReplayOverlay.HpPoint(12500, 0, 99)
		);
		CombatRecord.Snapshot snap = new CombatRecord.Snapshot(
			Collections.singletonList(new CombatRecord.TickSample(8000, 110, 44, 99, 42, HeadIcon.MAGIC, "Rigour", true, true)),
			Collections.singletonList(new CombatRecord.CombatEvent(8000, 110, CombatRecord.EventKind.DAMAGE, 44,
				"Corrupted Hunllef", CombatRecord.AttackStyle.MAGIC, CombatRecord.PrayerVerdict.OFF_PRAY,
				HeadIcon.MAGIC, HeadIcon.RANGED, true, false, true, "Magic · 1T LATE")),
			4, "Corrupted Hunllef", false, false
		);
		CombatSummary summary = CombatSummary.analyze(snap);

		// All ON: live playback frame + recap card frame
		OverlayOptions allOn = new OverlayOptions(true, true, true, true, true, 3);
		BufferedImage live = new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
		Graphics2D g1 = live.createGraphics();
		ReplayOverlay.drawCanvas(g1, 960, 540, 44, 99, 42, series, 0, 10000, 12500, snap, summary, allOn, 8200);
		g1.dispose();

		BufferedImage recap = new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
		Graphics2D g2 = recap.createGraphics();
		ReplayOverlay.drawCanvas(g2, 960, 540, 0, 99, 40, series, 0, 10000, 12500, snap, summary, allOn, 13500);
		g2.dispose();

		// Verify pixels were actually drawn onto both frames
		assertTrue(live.getRGB(50, 520) != 0);
		assertTrue(recap.getRGB(480, 270) != 0);

		// All OFF: canvas stays completely untouched
		OverlayOptions allOff = new OverlayOptions(false, false, false, false, false, 3);
		BufferedImage clean = new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
		Graphics2D g3 = clean.createGraphics();
		g3.setColor(new Color(0x123456));
		g3.fillRect(0, 0, 960, 540);
		ReplayOverlay.drawCanvas(g3, 960, 540, 44, 99, 42, series, 0, 10000, 12500, snap, summary, allOff, 8200);
		g3.dispose();
		assertEquals(0x123456, clean.getRGB(50, 520) & 0xFFFFFF);
		assertEquals(0x123456, clean.getRGB(40, 30) & 0xFFFFFF);
	}
}
