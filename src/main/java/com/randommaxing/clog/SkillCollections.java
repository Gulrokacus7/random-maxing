package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Collection Log pages and pets you fill by training each skill, following the OSRS Wiki's
 * "Collection Log Based Skilling" guide. Every page name was checked against the game cache.
 * Shown for information only: it never affects objectives.
 */
public final class SkillCollections
{
	private static final Map<String, List<String>> PAGES = new HashMap<>();
	private static final Map<String, List<String>> PETS = new HashMap<>();

	static
	{
		pages("AGILITY", "Brimhaven Agility Arena", "Colossal Wyrm Agility", "Hallowed Sepulchre", "Monkey Backpacks", "Prison of R",
			"Rooftop Agility");
		pages("CONSTRUCTION", "Mahogany Homes");
		pages("COOKING", "Gnome Restaurant");
		pages("FARMING", "Tithe Farm");
		pages("FIREMAKING", "Wintertodt", "Shades of Mort'ton");
		pages("FISHING", "Tempoross", "Aerial Fishing", "Fishing Trawler");
		pages("FLETCHING", "Vale Totems");
		pages("HERBLORE", "Mastering Mixology");
		pages("HUNTER", "Hunter Guild", "Aerial Fishing", "Chompy Bird Hunting");
		pages("MAGIC", "Magic Training Arena");
		pages("MINING", "Motherlode Mine", "Volcanic Mine", "Shooting Stars", "Zalcano", "Camdozaal");
		pages("PRAYER", "Shades of Mort'ton");
		pages("RUNECRAFT", "Guardians of the Rift");
		pages("SAILING", "Barracuda Trials", "Sailing Miscellaneous", "Sea Treasures", "Ocean Encounters", "Boat Paints");
		pages("SMITHING", "Giants' Foundry");
		pages("THIEVING", "Rogues' Den");
		pages("WOODCUTTING", "Forestry", "Temple Trekking");

		// Single items on shared pages (Skilling Pets, Miscellaneous...), names exactly as in the game.
		items("AGILITY", "Giant Squirrel");
		items("CRAFTING", "Jeweller's chisel");
		items("FARMING", "Tangleroot");
		items("FISHING", "Heron", "Big swordfish", "Big shark", "Big bass", "Giant blue krill", "Golden haddock", "Orangefin",
			"Huge halibut", "Purplefin", "Swift marlin");
		items("HUNTER", "Baby chinchompa", "Herbi");
		items("MINING", "Rock golem", "Mining gloves", "Superior mining gloves", "Expert mining gloves");
		items("RUNECRAFT", "Rift guardian");
		items("SAILING", "Soup", "Giant blue krill", "Golden haddock", "Orangefin", "Huge halibut", "Purplefin", "Swift marlin");
		items("THIEVING", "Rocky", "Pharaoh's sceptre (uncharged)", "Enhanced crystal teleport seed");
		items("WOODCUTTING", "Beaver", "Evil chicken head", "Evil chicken wings", "Evil chicken legs", "Evil chicken feet");
	}

	private static void pages(String skill, String... names)
	{
		PAGES.put(skill, Arrays.asList(names));
	}

	private static void items(String skill, String... names)
	{
		PETS.put(skill, Arrays.asList(names));
	}

	private SkillCollections()
	{
	}

	/** One collection for a skill: a log page, or the skill's pets. */
	public static final class Group
	{
		public final String title;
		public final List<Integer> items;
		/** Whether its confirmed/missing state is known (the page has been synced). */
		public final boolean synced;

		Group(String title, List<Integer> items, boolean synced)
		{
			this.title = title;
			this.items = Collections.unmodifiableList(items);
			this.synced = synced;
		}

		public List<Integer> missing(LogState state)
		{
			return missing(state, Collections.emptySet());
		}

		/** Missing items, leaving out {@code skip} (e.g. pets). */
		public List<Integer> missing(LogState state, java.util.Set<Integer> skip)
		{
			List<Integer> out = new ArrayList<>();
			for (int id : items)
			{
				if (!state.has(id) && !skip.contains(id))
				{
					out.add(id);
				}
			}
			return out;
		}
	}

	/**
	 * Extremely rare skilling clogs, optional like pets unless "Rare items required" is on. Names exactly
	 * as in the game.
	 */
	static final List<String> RARE = Arrays.asList(
		"Evil chicken head", "Evil chicken wings", "Evil chicken legs", "Evil chicken feet", // bird nests
		"Golden tench"); // Aerial Fishing, about 1 in 20,000

	public static java.util.Set<Integer> rare(LogStructure structure)
	{
		java.util.Set<Integer> out = new java.util.HashSet<>();
		for (String n : RARE)
		{
			out.addAll(structure.idsNamed(n));
		}
		return out;
	}

	/** Items a skill's log doesn't require: pets and rare items, unless each is turned on. */
	public static java.util.Set<Integer> optional(LogStructure structure, boolean petsRequired, boolean rareRequired)
	{
		java.util.Set<Integer> out = new java.util.HashSet<>();
		if (!petsRequired)
		{
			out.addAll(pets(structure));
		}
		if (!rareRequired)
		{
			out.addAll(rare(structure));
		}
		return out;
	}

	/**
	 * Optional items with your right-click choices applied on top: ones you made optional are added and
	 * ones you made required are taken out.
	 */
	public static java.util.Set<Integer> optional(LogStructure structure, LogState state, boolean petsRequired, boolean rareRequired)
	{
		java.util.Set<Integer> out = optional(structure, petsRequired, rareRequired);
		out.addAll(state.getMarkedOptional());
		out.removeAll(state.getMarkedRequired());
		return out;
	}

	/**
	 * Right-click "Make optional" / "Make required". Clears your own choice when it goes back to what
	 * the settings would give anyway, so changing the pet or rare setting later still applies.
	 */
	public static void setOptional(LogStructure structure, LogState state, int itemId, boolean makeOptional,
		boolean petsRequired, boolean rareRequired)
	{
		boolean byDefault = optional(structure, petsRequired, rareRequired).contains(itemId);
		state.getMarkedOptional().remove(itemId);
		state.getMarkedRequired().remove(itemId);
		if (makeOptional && !byDefault)
		{
			state.getMarkedOptional().add(itemId);
		}
		else if (!makeOptional && byDefault)
		{
			state.getMarkedRequired().add(itemId);
		}
	}

	/** Every pet item (the "All Pets" page); empty if the page isn't known. */
	public static java.util.Set<Integer> pets(LogStructure structure)
	{
		LogPage p = structure.page("All Pets");
		return p == null ? Collections.emptySet() : new java.util.HashSet<>(p.getItems());
	}

	/** Collections for a skill (by Skill enum name); empty for skills with none (combat skills, Crafting, Slayer). */
	public static List<Group> forSkill(String skill, LogStructure structure, LogState state)
	{
		List<Group> out = new ArrayList<>();
		Set<Integer> covered = new LinkedHashSet<>();
		for (String name : PAGES.getOrDefault(skill, Collections.emptyList()))
		{
			LogPage page = find(structure, name);
			if (page != null)
			{
				out.add(new Group(page.getName(), page.getItems(), LogTracker.isSynced(state, page)));
				covered.addAll(page.getItems());
			}
		}
		// Single items, grouped under the page they're logged on (e.g. "Skilling Pets", "Miscellaneous").
		Map<String, List<Integer>> byPage = new java.util.LinkedHashMap<>();
		Map<String, Boolean> pageSynced = new HashMap<>();
		for (String name : PETS.getOrDefault(skill, Collections.emptyList()))
		{
			for (int id : structure.idsNamed(name))
			{
				if (!covered.add(id))
				{
					continue;
				}
				List<LogPage> pages = structure.pagesOf(id);
				LogPage home = pages.get(0);
				for (LogPage p : pages)
				{
					// Prefer the shared page that isn't "All Pets" (pets also appear there).
					if (!"All Pets".equals(p.getName()))
					{
						home = p;
						break;
					}
				}
				byPage.computeIfAbsent(home.getName(), k -> new ArrayList<>()).add(id);
				pageSynced.merge(home.getName(), LogTracker.isSynced(state, home), Boolean::logicalAnd);
			}
		}
		for (Map.Entry<String, List<Integer>> e : byPage.entrySet())
		{
			out.add(new Group(e.getKey(), e.getValue(), pageSynced.get(e.getKey())));
		}
		return out;
	}

	private static LogPage find(LogStructure structure, String name)
	{
		LogPage exact = structure.page(name);
		if (exact != null)
		{
			return exact;
		}
		for (LogPage p : structure.getPages())
		{
			if (p.getName().startsWith(name))
			{
				return p;
			}
		}
		return null;
	}
}
