package com.plankreplay;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Starts RuneLite with the plugin loaded: ./gradlew run */
public class DevClient
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(PlankReplayPlugin.class);
		RuneLite.main(args);
	}
}
