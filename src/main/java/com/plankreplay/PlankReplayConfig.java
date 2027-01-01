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

	@ConfigItem(keyName = "followCamera", name = "Use my camera angle", position = 0,
		description = "Follows your camera angle and zoom. Off gives a steady view facing north, at the zoom you were using.")
	default boolean followCamera()
	{
		return true;
	}

	@Range(min = 10, max = 50)
	@ConfigItem(keyName = "fps", name = "Frame rate", position = 1,
		description = "Higher is smoother but takes longer to encode. Does not affect the game while you play.")
	default int fps()
	{
		return 25;
	}

	@Range(min = 1, max = 500)
	@ConfigItem(keyName = "maxMegabytes", name = "Max file size (MB)", position = 2,
		description = "Encoding quality is lowered until the MP4 fits within this size limit.")
	default int maxMegabytes()
	{
		return 20;
	}

	@ConfigSection(name = "Video overlays", position = 3,
		description = "Drawn only in the saved MP4 after death. Nothing is shown during gameplay.")
	String OVERLAYS = "overlays";

	@ConfigItem(keyName = "showHudBar", name = "Status bar", position = 0, section = OVERLAYS,
		description = "Draws HP, Prayer and the clock along the bottom of the saved MP4 after death. Nothing is shown during gameplay.")
	default boolean showHudBar()
	{
		return true;
	}

	@ConfigItem(keyName = "showHpGraph", name = "HP graph", position = 1, section = OVERLAYS,
		description = "Adds an HP graph with hits and heals to the status bar in the saved MP4 after death. Nothing is shown during gameplay.")
	default boolean showHpGraph()
	{
		return true;
	}

	@ConfigItem(keyName = "showPrayerTelemetry", name = "Prayer labels", position = 2, section = OVERLAYS,
		description = "Adds your prayers and which recognised hits you prayed against to the status bar and combat log in the saved MP4 after death. Nothing is shown during gameplay.")
	default boolean showPrayerTelemetry()
	{
		return true;
	}

	@ConfigItem(keyName = "showCombatFeed", name = "Combat log", position = 3, section = OVERLAYS,
		description = "Lists recent damage, heals and prayer switches in the saved MP4 after death. Nothing is shown during gameplay.")
	default boolean showCombatFeed()
	{
		return true;
	}

	@ConfigItem(keyName = "showInventory", name = "Inventory", position = 4, section = OVERLAYS,
		description = "Shows your inventory in the saved MP4 after death. Nothing is shown during gameplay.")
	default boolean showInventory()
	{
		return true;
	}

	@ConfigItem(keyName = "trackBossStyles", name = "NPC attack styles", position = 5, section = OVERLAYS,
		description = "Labels recognised NPC attacks as Melee, Ranged or Magic in the saved MP4 after death. Nothing is shown during gameplay.")
	default boolean trackBossStyles()
	{
		return true;
	}
}
