package com.plankreplay.combat;

import java.util.List;
import lombok.Value;
import net.runelite.api.HeadIcon;

/** Immutable combat telemetry data captured around a death for post-death replay overlays and recaps. */
public final class CombatRecord
{
	private CombatRecord()
	{
	}

	public enum AttackStyle
	{
		MELEE("Melee"),
		RANGED("Ranged"),
		MAGIC("Magic"),
		HAZARD("Hazard"),
		DOT("DoT"),
		UNKNOWN("");

		private final String label;

		AttackStyle(String label)
		{
			this.label = label;
		}

		public String label()
		{
			return label;
		}

		public boolean isTribrid()
		{
			return this == MELEE || this == RANGED || this == MAGIC;
		}
	}

	public enum PrayerVerdict
	{
		ON_PRAY,
		OFF_PRAY,
		UNPROTECTED,
		HAZARD,
		DOT,
		UNKNOWN
	}

	public enum EventKind
	{
		DAMAGE,
		HEAL,
		PRAYER_SWITCH,
		PRAYER_DROP
	}

	@Value
	public static class TickSample
	{
		int timeMs;
		int tick;
		int hp;
		int maxHp;
		int prayer;
		HeadIcon overhead;
		String offensivePrayer;
		boolean switched;
		boolean flicked;
	}

	@Value
	public static class CombatEvent
	{
		int timeMs;
		int tick;
		EventKind kind;
		int amount;
		String source;
		AttackStyle style;
		PrayerVerdict verdict;
		HeadIcon overheadAtImpact;
		HeadIcon overheadAtLaunch;
		boolean lateSwitch;
		boolean earlyDrop;
		boolean fatal;
		String detail;
	}

	@Value
	public static class Snapshot
	{
		List<TickSample> ticks;
		List<CombatEvent> events;
		int foodLeftAtDeath;
		String killerName;
		boolean pvp;
		boolean test;
	}
}
