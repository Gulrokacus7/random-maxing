package com.randommaxing.pathway;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The progression pathways, with the text the Pathways tab shows for each. */
public enum PathwayId
{
	PURE_CHAOS("Pure Chaos", "?!", new Color(200, 60, 60),
		"Anything can come next.",
		"Any skill, completely at random. Repeats allowed."),
	HARMONIZED("Harmonized", "≡", new Color(70, 150, 200),
		"Keeps every skill moving together.",
		"Picks from the skills furthest behind on the way to 99, so they all move together."),
	NEXT_LEVEL("Next Level", "+1", new Color(120, 200, 110),
		"Always the quickest level up.",
		"The skill with the least XP left to its next level. Low skills come up a lot, as their levels are short."),
	ROTATION("Skill Rotation", "↻", new Color(90, 170, 90),
		"Every skill gets a turn before any repeats.",
		"Every skill gets one objective before any skill gets a second."),
	MARATHON("Skill Marathon", "∞", new Color(220, 140, 40),
		"One skill, all the way to 99.",
		"One random skill until it reaches 99, then the next."),
	DEPENDENCY("Dependency", "→", new Color(150, 110, 70),
		"Related skills follow each other.",
		"After a skill, the next is often a related one (Mining, then Smithing, then Crafting)."),
	MILESTONE("Milestones", "⚑", new Color(200, 180, 60),
		"Level milestones, one at a time.",
		"A random skill's next milestone level (10, 20, 30...)."),
	ROGUE("Rogue", "☠", new Color(150, 60, 170),
		"A randomized challenge run.",
		"1-3 skills at a time. Objectives grow with your streak, with random twists."),
	WEIGHTED("Weighted Random", "⚖", new Color(100, 140, 220),
		"Random, but lagging skills are likelier.",
		"Any skill can come up, but the ones furthest from 99 come up more."),
	REVERSE("Reverse Maxing", "⇧", new Color(60, 180, 160),
		"Finish what's closest first.",
		"The skills closest to 99 come up most, so they get finished first."),
	CATCH_UP("Catch-Up", "⇡", new Color(230, 110, 90),
		"Close the gaps.",
		"Only skills below your average, the furthest behind most often."),
	BRACKETS("Level Brackets", "☰", new Color(120, 120, 200),
		"Everyone to 50, then 60, then 70...",
		"Every skill to 50, then 60, then 70, and so on. Objectives stop at the bracket."),
	DUOS("Random Duos", "Ⅱ", new Color(80, 160, 210),
		"Two skills at once.",
		"Two skills per objective, both to finish."),
	TRIOS("Random Trios", "Ⅲ", new Color(80, 120, 210),
		"Three skills at once.",
		"Three skills per objective, all to finish."),
	COMPLETIONIST("Completionist", "✔", new Color(110, 180, 70),
		"Nobody advances until everybody does.",
		"Your lowest skills go first, and no skill passes the next milestone until all reach it."),
	BOSS("Boss Mode", "⚔", new Color(190, 40, 40),
		"Long, demanding objectives.",
		"Big objectives. Finish enough in a row to beat a boss; a skip breaks the chain."),
	SKILLING_CLOGS("CLog Based Skilling", "\u2756", new Color(150, 110, 200),
		"Get 1 missing skilling clog at a time; no XP needed.",
		"Each objective is one missing Collection Log item from a skill, not XP. Skills with more missing come up more."),
	SKILLING_CLOGS_XP("CLog Skilling + XP backup", "\u2756", new Color(170, 130, 220),
		"Get 1 missing skilling clog, or gain the backup XP if you go dry.",
		"Like CLog Based Skilling, plus a backup XP target in the same skill: whichever you reach first completes it."),
	MIX_ALL("Mix of All", "\u2731", new Color(120, 200, 200),
		"Every objective comes from a different mode.",
		"Each objective comes from a random mode, Random Roll included."),
	SEASONAL("Seasonal Journey", "★", new Color(240, 190, 70),
		"Five chapters from foundation to max.",
		"Five chapters: all skills to 40, then 60, 80, 92 and 99, each played a different way.");

	private final String displayName;
	private final String badge;
	private final Color color;
	private final String summary;
	private final String howItWorks;

	PathwayId(String displayName, String badge, Color color, String summary, String howItWorks)
	{
		this.displayName = displayName;
		this.badge = badge;
		this.color = color;
		this.summary = summary;
		this.howItWorks = howItWorks;
	}

	public String getDisplayName()
	{
		return displayName;
	}

	public String getBadge()
	{
		return badge;
	}

	public Color getColor()
	{
		return color;
	}

	public String getSummary()
	{
		return summary;
	}

	public String getHowItWorks()
	{
		return howItWorks;
	}

	/**
	 * Merged into another mode (2026-12-17). Retired pathways stay so old saves, history and Seasonal
	 * Journey's chapters still work, but they aren't listed, picked or used by Mix of All.
	 */
	public boolean isRetired()
	{
		switch (this)
		{
			case PURE_CHAOS:
			case MILESTONE:
			case DUOS:
			case TRIOS:
			case CATCH_UP:
			case COMPLETIONIST:
				return true;
			default:
				return false;
		}
	}

	/** Where a retired pathway's followers go; null = Random Roll. */
	public PathwayId replacement()
	{
		switch (this)
		{
			case CATCH_UP:
				return HARMONIZED;
			case COMPLETIONIST:
				return BRACKETS;
			case PURE_CHAOS:
			case MILESTONE:
			case DUOS:
			case TRIOS:
				return null;
			default:
				return this;
		}
	}

	/** The pathways shown and selectable, in display order. */
	/** Shown first, under "Recommended" (after Random Roll). */
	public static List<PathwayId> recommended()
	{
		return Arrays.asList(SKILLING_CLOGS, SKILLING_CLOGS_XP, HARMONIZED);
	}

	/** CLog Based Skilling, with or without the XP backup. */
	public boolean isClogPath()
	{
		return this == SKILLING_CLOGS || this == SKILLING_CLOGS_XP;
	}

	public static boolean isClogPath(String id)
	{
		PathwayId p = fromId(id);
		return p != null && p.isClogPath();
	}

	/** Every selectable pathway that isn't recommended, under "Other modes". */
	public static List<PathwayId> others()
	{
		List<PathwayId> out = selectable();
		out.removeAll(recommended());
		return out;
	}

	public static List<PathwayId> selectable()
	{
		List<PathwayId> out = new ArrayList<>();
		for (PathwayId p : values())
		{
			if (!p.isRetired())
			{
				out.add(p);
			}
		}
		return out;
	}

	/** Parses a stored id; null or unknown means Random Roll. */
	public static PathwayId fromId(String id)
	{
		if (id == null)
		{
			return null;
		}
		for (PathwayId p : values())
		{
			if (p.name().equals(id))
			{
				return p;
			}
		}
		return null;
	}

	@Override
	public String toString()
	{
		return displayName;
	}
}
