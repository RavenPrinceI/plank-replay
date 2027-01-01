package com.plankreplay.combat;

import lombok.Value;

/** Immutable per-clip snapshot of the user's video overlay and recap settings. */
@Value
public class OverlayOptions
{
	boolean showHudBar;
	boolean showHpGraph;
	boolean showPrayerTelemetry;
	boolean showCombatFeed;
	boolean showRecapCard;
	int recapCardSeconds;

	public int clampedRecapSeconds()
	{
		return Math.max(1, Math.min(6, recapCardSeconds));
	}

	public boolean anyTelemetryNeeded()
	{
		return showHpGraph || showPrayerTelemetry || showCombatFeed || showRecapCard;
	}
}
