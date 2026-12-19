package com.randommaxing.bonus;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Farming runs a bonus objective can ask for, and how long their crops take. */
public enum RunType
{
	HERB("Herb run", "herb patch", 80, 20),
	TREE("Tree run", "tree patch", 320, 40),
	FRUIT_TREE("Fruit tree run", "fruit tree patch", 960, 160),
	/** Fossil Island birdhouses: timed from the moment a birdhouse is filled with seeds. */
	BIRDHOUSE("Birdhouse run", "birdhouse", 50, 0),
	/** The Farming Guild's Hespori patch: one seed, 32 hours (OSRS Wiki). */
	HESPORI("Hespori", "hespori patch", 1920, 640);

	private final String displayName;
	private final String patch;
	/** Growth time when the planted item isn't known (minutes). */
	private final int defaultMinutes;
	/** Length of this crop's farming tick (minutes); 0 = timed from planting instead. */
	private final int tickMinutes;

	private static final Map<String, RunType> ITEMS = new HashMap<>();
	private static final Map<String, Integer> MINUTES = new HashMap<>();
	private static final Pattern PLANT = Pattern.compile(
		"^You plant (?:an? |the |some |\\d+ )?(.+?) in the (fruit tree patch|tree patch|herb patch|hespori patch)", Pattern.CASE_INSENSITIVE);

	static
	{
		for (String herb : new String[]{"guam", "marrentill", "tarromin", "harralander", "ranarr", "toadflax", "irit", "avantoe",
			"kwuarm", "huasca", "snapdragon", "cadantine", "lantadyme", "dwarf weed", "torstol"})
		{
			item(herb + " seed", HERB, 80);
		}
		// Growth times in minutes: growth ticks x tick length, as RuneLite's Time Tracking counts them.
		item("hespori seed", HESPORI, 1920);
		item("oak sapling", TREE, 160);
		item("willow sapling", TREE, 240);
		item("maple sapling", TREE, 320);
		item("yew sapling", TREE, 400);
		item("magic sapling", TREE, 480);
		for (String fruit : new String[]{"apple", "banana", "orange", "curry", "pineapple", "papaya", "palm", "dragonfruit"})
		{
			item(fruit + " sapling", FRUIT_TREE, 960);
		}
	}

	RunType(String displayName, String patch, int defaultMinutes, int tickMinutes)
	{
		this.displayName = displayName;
		this.patch = patch;
		this.defaultMinutes = defaultMinutes;
		this.tickMinutes = tickMinutes;
	}

	private static void item(String name, RunType type, int minutes)
	{
		ITEMS.put(name, type);
		MINUTES.put(name, minutes);
	}

	public String getDisplayName()
	{
		return displayName;
	}

	public int getDefaultMinutes()
	{
		return defaultMinutes;
	}

	public int getTickMinutes()
	{
		return tickMinutes;
	}

	/** The run an item is planted on (by item name), or null if it isn't one we track. */
	public static RunType forItem(String itemName)
	{
		return itemName == null ? null : ITEMS.get(itemName.toLowerCase(Locale.ROOT));
	}

	/** Minutes until a planted item is fully grown. */
	public static int minutesFor(String itemName, RunType type)
	{
		Integer m = itemName == null ? null : MINUTES.get(itemName.toLowerCase(Locale.ROOT));
		return m != null ? m : type.defaultMinutes;
	}

	/** A planting chat message ("You plant a ranarr seed in the herb patch."), or null. */
	public static Planting fromChat(String message)
	{
		if (message == null)
		{
			return null;
		}
		Matcher m = PLANT.matcher(message.trim());
		if (!m.find())
		{
			return null;
		}
		String patch = m.group(2).toLowerCase(Locale.ROOT);
		for (RunType t : values())
		{
			if (t.patch.equals(patch))
			{
				return new Planting(t, m.group(1));
			}
		}
		return null;
	}

	/** One planting: which run and what was planted. */
	public static final class Planting
	{
		public final RunType type;
		public final String item;

		public Planting(RunType type, String item)
		{
			this.type = type;
			this.item = item;
		}
	}
}
