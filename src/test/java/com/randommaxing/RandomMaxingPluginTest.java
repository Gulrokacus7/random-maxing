package com.randommaxing;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Launches a RuneLite developer client with Random Maxing loaded ({@code ./gradlew run}). */
public class RandomMaxingPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(RandomMaxingPlugin.class);
		RuneLite.main(args);
	}
}
