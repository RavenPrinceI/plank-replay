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

	@ConfigSection(name = "Discord webhook (optional)", description = "Optionally upload death clips to your own Discord channel", position = 4)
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
		description = "Text posted with the clip. %USERNAME%, %KILLER%, and %WORLD% are filled in.")
	default String webhookMessage()
	{
		return "%USERNAME% was killed by %KILLER%";
	}
}
