package com.plankreplay.combat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Value;

/**
 * Post-death combat analyzer. Runs strictly after death on a background thread
 * to compute prayer accuracy, peak damage bursts, source breakdowns, and callouts.
 */
@Value
public class CombatSummary
{
	private static final int BURST_WINDOW_MS = 1_800;

	@Value
	public static class SourceBreakdown
	{
		String source;
		int totalDamage;
		int hits;
		int maxHit;
		int onPrayHits;
		int offPrayHits;
		CombatRecord.AttackStyle primaryStyle;
	}

	String killerName;
	boolean pvp;
	boolean test;
	int totalDamage;
	int totalHealed;
	int eatCount;
	int foodLeftAtDeath;
	int msSinceLastEat;
	int burstDamage;
	int burstWindowMs;
	int burstHitCount;
	CombatRecord.CombatEvent biggestHit;
	CombatRecord.CombatEvent killingBlow;
	int hpBeforeKillingBlow;
	int onPrayHits;
	int offPrayHits;
	int unprotectedHits;
	int knownStyleHits;
	int onPrayDamage;
	int offPrayDamage;
	int hazardDamage;
	int dotDamage;
	int prayerSwitches;
	int prayerFlicks;
	int lateSwitches;
	int earlyDrops;
	int ticksWithoutOverhead;
	int totalAliveTicks;
	boolean ranOutOfPrayer;
	List<SourceBreakdown> bySource;
	List<String> callouts;

	private static final class SourceAcc
	{
		final String source;
		int totalDamage;
		int hits;
		int maxHit;
		int onPrayHits;
		int offPrayHits;
		final Map<CombatRecord.AttackStyle, Integer> styleCounts = new LinkedHashMap<>();

		SourceAcc(String source)
		{
			this.source = source;
		}
	}

	public static CombatSummary analyze(CombatRecord.Snapshot snapshot)
	{
		if (snapshot == null)
		{
			return new CombatSummary(
				"Unknown", false, false,
				0, 0, 0, 0, -1,
				0, 0, 0,
				null, null, 0,
				0, 0, 0, 0,
				0, 0, 0, 0,
				0, 0, 0, 0,
				0, 0, false,
				Collections.emptyList(), Collections.emptyList()
			);
		}

		List<CombatRecord.TickSample> ticks = snapshot.getTicks();
		List<CombatRecord.CombatEvent> events = snapshot.getEvents();

		int totalDamage = 0;
		int totalHealed = 0;
		int eatCount = 0;
		int lastHealTime = -1;
		CombatRecord.CombatEvent biggestHit = null;
		CombatRecord.CombatEvent killingBlow = null;
		int onPrayHits = 0;
		int offPrayHits = 0;
		int unprotectedHits = 0;
		int onPrayDamage = 0;
		int offPrayDamage = 0;
		int hazardDamage = 0;
		int dotDamage = 0;
		int prayerSwitches = 0;
		int lateSwitches = 0;
		int earlyDrops = 0;
		boolean ranOutOfPrayer = false;

		List<CombatRecord.CombatEvent> positiveHits = new ArrayList<>();
		Map<String, SourceAcc> sourceMap = new LinkedHashMap<>();

		for (CombatRecord.CombatEvent e : events)
		{
			switch (e.getKind())
			{
				case DAMAGE:
					int dmg = e.getAmount();
					totalDamage += dmg;
					if (dmg > 0)
					{
						positiveHits.add(e);
						if (biggestHit == null || dmg > biggestHit.getAmount())
						{
							biggestHit = e;
						}
					}
					if (e.isFatal())
					{
						killingBlow = e;
					}
					switch (e.getVerdict())
					{
						case ON_PRAY:
							onPrayHits++;
							onPrayDamage += dmg;
							break;
						case OFF_PRAY:
							offPrayHits++;
							offPrayDamage += dmg;
							break;
						case UNPROTECTED:
							unprotectedHits++;
							offPrayDamage += dmg;
							break;
						case HAZARD:
							hazardDamage += dmg;
							break;
						case DOT:
							dotDamage += dmg;
							break;
						default:
							break;
					}
					if (e.isLateSwitch())
					{
						lateSwitches++;
					}
					if (e.isEarlyDrop())
					{
						earlyDrops++;
					}
					if (dmg > 0 || e.getVerdict() == CombatRecord.PrayerVerdict.ON_PRAY)
					{
						String src = e.getSource() == null || e.getSource().isEmpty() ? "Unknown" : e.getSource();
						SourceAcc acc = sourceMap.computeIfAbsent(src, SourceAcc::new);
						acc.totalDamage += dmg;
						if (dmg > 0)
						{
							acc.hits++;
							acc.maxHit = Math.max(acc.maxHit, dmg);
						}
						if (e.getVerdict() == CombatRecord.PrayerVerdict.ON_PRAY)
						{
							acc.onPrayHits++;
						}
						else if (e.getVerdict() == CombatRecord.PrayerVerdict.OFF_PRAY
							|| e.getVerdict() == CombatRecord.PrayerVerdict.UNPROTECTED)
						{
							acc.offPrayHits++;
						}
						if (e.getStyle() != null && e.getStyle() != CombatRecord.AttackStyle.UNKNOWN)
						{
							acc.styleCounts.merge(e.getStyle(), 1, Integer::sum);
						}
					}
					break;
				case HEAL:
					totalHealed += e.getAmount();
					if ("Ate food".equals(e.getSource()) || e.getAmount() >= 8)
					{
						eatCount++;
					}
					lastHealTime = Math.max(lastHealTime, e.getTimeMs());
					break;
				case PRAYER_SWITCH:
					prayerSwitches++;
					break;
				case PRAYER_DROP:
					ranOutOfPrayer = true;
					break;
				default:
					break;
			}
		}

		if (killingBlow == null && !positiveHits.isEmpty() && !snapshot.isTest())
		{
			killingBlow = positiveHits.get(positiveHits.size() - 1);
		}

		int prayerFlicks = 0;
		int ticksWithoutOverhead = 0;
		int totalAliveTicks = 0;
		boolean hadPrayer = false;
		int hpBeforeKillingBlow = 0;
		int deathTimeMs = killingBlow != null ? killingBlow.getTimeMs() : 10_000;

		for (CombatRecord.TickSample t : ticks)
		{
			if (t.isFlicked())
			{
				prayerFlicks++;
			}
			if (t.getPrayer() > 0)
			{
				hadPrayer = true;
			}
			if (t.getHp() > 0)
			{
				totalAliveTicks++;
				if (!CombatStyles.isProtectionOverhead(t.getOverhead()))
				{
					ticksWithoutOverhead++;
				}
				if (hadPrayer && t.getPrayer() == 0)
				{
					ranOutOfPrayer = true;
				}
			}
			if (killingBlow != null && t.getTimeMs() <= killingBlow.getTimeMs() && t.getHp() > 0)
			{
				hpBeforeKillingBlow = t.getHp();
			}
		}

		// Sliding window peak burst (1.8s = 3 game ticks)
		int burstDamage = 0;
		int burstWindowMs = 0;
		int burstHitCount = 0;
		for (int i = 0; i < positiveHits.size(); i++)
		{
			int start = positiveHits.get(i).getTimeMs();
			int sum = 0;
			int count = 0;
			int span = 0;
			for (int j = i; j < positiveHits.size(); j++)
			{
				int dt = positiveHits.get(j).getTimeMs() - start;
				if (dt > BURST_WINDOW_MS)
				{
					break;
				}
				sum += positiveHits.get(j).getAmount();
				count++;
				span = dt;
			}
			if (sum > burstDamage || (sum == burstDamage && span < burstWindowMs))
			{
				burstDamage = sum;
				burstWindowMs = span;
				burstHitCount = count;
			}
		}

		int msSinceLastEat = lastHealTime >= 0 ? Math.max(0, deathTimeMs - lastHealTime) : -1;

		List<SourceBreakdown> bySource = new ArrayList<>();
		for (SourceAcc acc : sourceMap.values())
		{
			if (acc.totalDamage == 0 && acc.onPrayHits == 0)
			{
				continue;
			}
			CombatRecord.AttackStyle primary = acc.styleCounts.entrySet().stream()
				.max(Map.Entry.comparingByValue())
				.map(Map.Entry::getKey)
				.orElse(CombatRecord.AttackStyle.UNKNOWN);
			bySource.add(new SourceBreakdown(acc.source, acc.totalDamage, acc.hits, acc.maxHit,
				acc.onPrayHits, acc.offPrayHits, primary));
		}
		bySource.sort(Comparator.comparingInt(SourceBreakdown::getTotalDamage).reversed()
			.thenComparing(Comparator.comparingInt(SourceBreakdown::getHits).reversed()));

		String killer = resolveKiller(snapshot.getKillerName(), killingBlow, bySource);
		int knownStyleHits = onPrayHits + offPrayHits;
		List<String> callouts = buildCallouts(snapshot.isTest(), killingBlow, ranOutOfPrayer,
			lateSwitches, earlyDrops, burstDamage, burstWindowMs, burstHitCount,
			snapshot.getFoodLeftAtDeath(), msSinceLastEat, hazardDamage, dotDamage,
			onPrayHits, knownStyleHits);

		return new CombatSummary(
			killer,
			snapshot.isPvp(),
			snapshot.isTest(),
			totalDamage,
			totalHealed,
			eatCount,
			snapshot.getFoodLeftAtDeath(),
			msSinceLastEat,
			burstDamage,
			burstWindowMs,
			burstHitCount,
			biggestHit,
			killingBlow,
			hpBeforeKillingBlow,
			onPrayHits,
			offPrayHits,
			unprotectedHits,
			knownStyleHits,
			onPrayDamage,
			offPrayDamage,
			hazardDamage,
			dotDamage,
			prayerSwitches,
			prayerFlicks,
			lateSwitches,
			earlyDrops,
			ticksWithoutOverhead,
			totalAliveTicks,
			ranOutOfPrayer,
			Collections.unmodifiableList(bySource),
			Collections.unmodifiableList(callouts)
		);
	}

	private static String resolveKiller(String snapshotKiller, CombatRecord.CombatEvent killingBlow,
		List<SourceBreakdown> bySource)
	{
		if (snapshotKiller != null && !snapshotKiller.isEmpty() && !"unknown causes".equalsIgnoreCase(snapshotKiller))
		{
			return snapshotKiller;
		}
		if (killingBlow != null && killingBlow.getSource() != null && !"Unknown".equalsIgnoreCase(killingBlow.getSource()))
		{
			return killingBlow.getSource();
		}
		if (!bySource.isEmpty() && !"Unknown".equalsIgnoreCase(bySource.get(0).getSource()))
		{
			return bySource.get(0).getSource();
		}
		return "Unknown";
	}

	private static List<String> buildCallouts(boolean test, CombatRecord.CombatEvent killingBlow,
		boolean ranOutOfPrayer, int lateSwitches, int earlyDrops,
		int burstDamage, int burstWindowMs, int burstHitCount,
		int foodLeft, int msSinceLastEat, int hazardDamage, int dotDamage,
		int onPrayHits, int knownStyleHits)
	{
		List<String> out = new ArrayList<>();

		if (!test && killingBlow != null)
		{
			String style = killingBlow.getStyle() != null && !killingBlow.getStyle().label().isEmpty()
				? " (" + killingBlow.getStyle().label() + ")" : "";
			if (killingBlow.getVerdict() == CombatRecord.PrayerVerdict.OFF_PRAY)
			{
				if (killingBlow.isLateSwitch())
				{
					out.add("Fatal " + killingBlow.getAmount() + style + " — switched prayer 1t late");
				}
				else if (killingBlow.isEarlyDrop())
				{
					out.add("Fatal " + killingBlow.getAmount() + style + " — dropped prayer early");
				}
				else
				{
					out.add("Fatal " + killingBlow.getAmount() + style + " hit off-pray");
				}
			}
			else if (killingBlow.getVerdict() == CombatRecord.PrayerVerdict.UNPROTECTED)
			{
				out.add("Fatal " + killingBlow.getAmount() + " with no protection prayer active");
			}
			else if (killingBlow.getVerdict() == CombatRecord.PrayerVerdict.HAZARD)
			{
				out.add("Fatal " + killingBlow.getAmount() + " from " + killingBlow.getSource() + " hazard");
			}
			else if (killingBlow.getVerdict() == CombatRecord.PrayerVerdict.DOT)
			{
				out.add("Fatal " + killingBlow.getAmount() + " from " + killingBlow.getSource());
			}
		}

		if (ranOutOfPrayer)
		{
			out.add("Ran out of prayer points before death");
		}
		else if (lateSwitches >= 2)
		{
			out.add(lateSwitches + " hits landed 1 tick before prayer switch");
		}
		else if (earlyDrops >= 1 && (killingBlow == null || !killingBlow.isEarlyDrop()))
		{
			out.add("Dropped overhead prayer early on " + earlyDrops + (earlyDrops == 1 ? " hit" : " hits"));
		}

		if (burstDamage >= 45 && burstHitCount >= 2)
		{
			double sec = Math.max(0.6, burstWindowMs / 1000.0);
			out.add(String.format(Locale.ROOT, "Stacked for %d dmg in %.1fs (%d hits)", burstDamage, sec, burstHitCount));
		}

		if (!test && foodLeft > 0 && (msSinceLastEat < 0 || msSinceLastEat >= 3_000))
		{
			if (msSinceLastEat >= 3_000)
			{
				out.add(String.format(Locale.ROOT, "Died with %d food left (last eat %.1fs before death)",
					foodLeft, msSinceLastEat / 1000.0));
			}
			else
			{
				out.add("Died with " + foodLeft + " food left (no eats in last 10s)");
			}
		}

		if (hazardDamage >= 20 && out.size() < 3)
		{
			out.add(hazardDamage + " total damage from room hazards");
		}
		if (dotDamage >= 16 && out.size() < 3)
		{
			out.add(dotDamage + " total damage from poison/DoT");
		}
		if (out.isEmpty() && knownStyleHits >= 2)
		{
			int pct = Math.round(onPrayHits * 100f / knownStyleHits);
			out.add(pct + "% on-pray (" + onPrayHits + "/" + knownStyleHits + " tracked hits)");
		}

		return out.size() > 3 ? out.subList(0, 3) : out;
	}

	/** On-pray percentage for tracked tribrid attacks, or -1 if no tracked styles landed. */
	public int onPrayPercent()
	{
		return knownStyleHits == 0 ? -1 : Math.round(onPrayHits * 100f / knownStyleHits);
	}

	public String onPrayPlaceholder()
	{
		return knownStyleHits == 0
			? "N/A"
			: onPrayPercent() + "% (" + onPrayHits + "/" + knownStyleHits + ")";
	}

	public String burstPlaceholder()
	{
		if (burstDamage <= 0)
		{
			return "0 dmg";
		}
		if (burstHitCount <= 1)
		{
			return burstDamage + " dmg";
		}
		return String.format(Locale.ROOT, "%d dmg in %.1fs", burstDamage, Math.max(0.6, burstWindowMs / 1000.0));
	}

	public String foodPlaceholder()
	{
		return foodLeftAtDeath + " food left";
	}

	public String summaryPlaceholder()
	{
		List<String> parts = new ArrayList<>();
		if (knownStyleHits > 0)
		{
			parts.add("On-pray: " + onPrayPlaceholder());
		}
		if (burstDamage > 0)
		{
			parts.add("Burst: " + burstPlaceholder());
		}
		if (foodLeftAtDeath > 0)
		{
			parts.add(foodPlaceholder());
		}
		if (killingBlow != null && killingBlow.getAmount() > 0)
		{
			String tag = killingBlow.isLateSwitch() ? " (1t late)"
				: killingBlow.getVerdict() == CombatRecord.PrayerVerdict.OFF_PRAY ? " (off-pray)"
				: killingBlow.getVerdict() == CombatRecord.PrayerVerdict.UNPROTECTED ? " (no pray)"
				: "";
			parts.add("Fatal: " + killingBlow.getAmount() + tag);
		}
		return String.join(" | ", parts);
	}
}
