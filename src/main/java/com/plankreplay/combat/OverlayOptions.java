package com.plankreplay.combat;

import lombok.Value;

/** The user's video overlay settings, read once per clip. */
@Value
public class OverlayOptions
{
	boolean showHudBar;
	boolean showHpGraph;
	boolean showPrayerTelemetry;
	boolean showCombatFeed;
	boolean showInventory;

	/** Whether any enabled overlay draws something the replay clip does not already hold. */
	public boolean anyTelemetryNeeded()
	{
		return showCombatFeed || showInventory || showHudBar && (showHpGraph || showPrayerTelemetry);
	}
}
