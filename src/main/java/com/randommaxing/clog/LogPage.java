package com.randommaxing.clog;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One page of the Collection Log (a boss, raid, clue tier, minigame or activity). */
public final class LogPage
{
	/**
	 * Pages this plugin treats as skilling collections. The game has no skilling tab: these are
	 * skilling bosses, skilling minigames and the skilling pages of the Other tab. A page added by a
	 * future update that isn't listed here is treated as non-skilling.
	 */
	public static final Set<String> SKILLING_PAGES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		"Tempoross", "Wintertodt", "Zalcano",
		"Barracuda Trials", "Brimhaven Agility Arena", "Fishing Trawler", "Giants' Foundry", "Guardians of the Rift",
		"Hallowed Sepulchre", "Mahogany Homes", "Mastering Mixology", "Tithe Farm", "Vale Totems", "Volcanic Mine",
		"Aerial Fishing", "Camdozaal", "Colossal Wyrm Agility", "Forestry", "Hunter Guild", "Monkey Backpacks",
		"Motherlode Mine", "Rooftop Agility", "Shooting Stars", "Skilling Pets")));

	private final String name;
	private final LogCategory category;
	private final List<Integer> items;
	private final boolean skilling;

	public LogPage(String name, LogCategory category, List<Integer> items)
	{
		this.name = name;
		this.category = category;
		this.items = Collections.unmodifiableList(items);
		this.skilling = SKILLING_PAGES.contains(name);
	}

	public String getName()
	{
		return name;
	}

	public LogCategory getCategory()
	{
		return category;
	}

	public List<Integer> getItems()
	{
		return items;
	}

	public boolean isSkilling()
	{
		return skilling;
	}

	public int size()
	{
		return items.size();
	}
}
