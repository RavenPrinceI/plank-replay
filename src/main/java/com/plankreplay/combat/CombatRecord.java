package com.plankreplay.combat;

import java.util.List;
import lombok.Value;
import lombok.With;
import net.runelite.api.HeadIcon;

/** Immutable combat telemetry around a death, drawn into the saved video afterwards. */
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
		DOT(""),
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

		/** Whether a protection prayer can block this style. */
		public boolean isPrayable()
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
		@With
		long timeMs;
		HeadIcon overhead;
		String offensivePrayer;
		/** An item ID and amount for each inventory slot, with an ID of -1 for an empty one. Null if unknown. */
		int[] items;
	}

	@Value
	public static class CombatEvent
	{
		@With
		long timeMs;
		EventKind kind;
		int amount;
		String source;
		AttackStyle style;
		PrayerVerdict verdict;
		int lateByTicks;
		@With
		boolean fatal;
		String detail;
	}

	/** Times are milliseconds from the start of the clip. */
	@Value
	public static class Snapshot
	{
		List<TickSample> ticks;
		List<CombatEvent> events;
	}
}
