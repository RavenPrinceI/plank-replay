package com.plankreplay;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(PlankReplayConfig.GROUP)
public interface PlankReplayConfig extends Config
{
	String GROUP = "plankreplay";
	String INTERNAL_NAME = "plank-replay";

	@ConfigItem(keyName = "followCamera", name = "Use my camera angle", position = 0,
		description = "Turns the replay camera the way yours was facing. Off gives a steady view facing north.")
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
}
