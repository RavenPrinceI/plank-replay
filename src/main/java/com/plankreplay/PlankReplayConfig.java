package com.plankreplay;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup(PlankReplayConfig.GROUP)
public interface PlankReplayConfig extends Config
{
	String GROUP = "plankreplay";
	String INTERNAL_NAME = "plank-replay";

	@ConfigItem(keyName = "saveLocally", name = "Save clips locally", position = 0,
		description = "Saves each death clip in this plugin's RuneLite data folder."
			+ "<br>Clips that fail to upload to Discord are always saved locally.")
	default boolean saveLocally()
	{
		return true;
	}

	@ConfigItem(keyName = "followCamera", name = "Use my camera angle", position = 1,
		description = "Follows your camera angle and zoom. Off gives a steady view facing north, at the zoom you were using.")
	default boolean followCamera()
	{
		return true;
	}

	@Range(min = 10, max = 50)
	@ConfigItem(keyName = "fps", name = "Frame rate", position = 2,
		description = "Higher is smoother but takes longer to encode. Does not affect the game while you play.")
	default int fps()
	{
		return 25;
	}

	@Range(min = 1, max = 500)
	@ConfigItem(keyName = "maxMegabytes", name = "Max file size (MB)", position = 3,
		description = "Encoding quality is lowered until the MP4 fits within this size limit."
			+ "<br>Discord allows up to 20 MB on unboosted servers (19 MB recommended for webhooks).")
	default int maxMegabytes()
	{
		return 19;
	}

	@ConfigSection(
		name = "Combat overlay & recap",
		description = "Configure post-death prayer telemetry, combat feed, HP graph, and Death Recap card",
		position = 4
	)
	String COMBAT = "combat";

	@ConfigItem(keyName = "showHudBar", name = "Bottom HUD bar", position = 0, section = COMBAT,
		description = "Draws the bottom status bar with HP, Prayer, and replay clock during playback.")
	default boolean showHudBar()
	{
		return true;
	}

	@ConfigItem(keyName = "showHpGraph", name = "HP timeline graph", position = 1, section = COMBAT,
		description = "Draws a rolling 10-second HP sparkline with hit and heal markers inside the HUD bar and recap card.")
	default boolean showHpGraph()
	{
		return true;
	}

	@ConfigItem(keyName = "showPrayerTelemetry", name = "Prayer & flick telemetry", position = 2, section = COMBAT,
		description = "Tracks active overheads, offensive prayers, flick/switch pulses, ON-PRAY vs OFF-PRAY / 1T LATE verdicts, and live accuracy %.")
	default boolean showPrayerTelemetry()
	{
		return true;
	}

	@ConfigItem(keyName = "showCombatFeed", name = "Scrolling combat feed", position = 3, section = COMBAT,
		description = "Shows a top-left feed of incoming damage, prayer verdicts, hazards, prayer switches, and heals.")
	default boolean showCombatFeed()
	{
		return true;
	}

	@ConfigItem(keyName = "showRecapCard", name = "End-of-clip Death Recap card", position = 4, section = COMBAT,
		description = "Appends a post-death summary card with prayer accuracy, peak 1.8s burst, supplies left, damage by source, and key findings.")
	default boolean showRecapCard()
	{
		return true;
	}

	@Range(min = 1, max = 6)
	@ConfigItem(keyName = "recapCardSeconds", name = "Recap card duration (s)", position = 5, section = COMBAT,
		description = "How many seconds to hold the Death Recap card at the end of the video.")
	default int recapCardSeconds()
	{
		return 3;
	}

	@ConfigItem(keyName = "trackBossStyles", name = "Track PvM boss styles", position = 6, section = COMBAT,
		description = "Classifies attack styles for major PvM bosses (Hunllef, Jad, Zulrah, Vorkath, GWD, Raids, DT2, Hydra, Cerberus, Muspah, Scurrius) in addition to PvP.")
	default boolean trackBossStyles()
	{
		return true;
	}

	@ConfigSection(name = "Discord webhook (optional)", description = "Optionally upload death clips to your own Discord channel", position = 5)
	String DISCORD = "discord";

	@ConfigItem(keyName = "webhookUrl", name = "Discord webhook URL", position = 0, section = DISCORD, secret = true,
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
		description = "Channel settings > Integrations > Webhooks > Copy URL. Separate multiple Discord URLs with spaces."
			+ "<br>Leave empty to stay completely offline.")
	default String webhookUrl()
	{
		return "";
	}

	@ConfigItem(keyName = "webhookMessage", name = "Message", position = 1, section = DISCORD,
		description = "Text posted with the clip. Placeholders: %USERNAME%, %KILLER%, %WORLD%, %ONPRAY%, %BURST%, %FOOD%, %SUMMARY%.")
	default String webhookMessage()
	{
		return "%USERNAME% was killed by %KILLER%";
	}
}
