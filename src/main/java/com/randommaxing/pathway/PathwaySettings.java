package com.randommaxing.pathway;

import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.Skills;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import net.runelite.api.Skill;

/** Plain snapshot of every pathway-related setting. Built from config by the plugin, or by tests. */
public class PathwaySettings
{
	/** Shared skill rules: enabled skills, repeat rules and per-skill weights. */
	public GeneratorSettings rules = GeneratorSettings.allSkills();

	// ---- objective generation ----
	public ObjectiveKind kind = ObjectiveKind.RANDOM_XP;
	public PathwayDifficulty difficulty = PathwayDifficulty.CUSTOM;
	public int fixedXp = 50_000;
	public int minXp = 50_000;
	/** Smaller XP objectives for low-level skills (the shared table in XpScaling); the plugin sets it from config. */
	public boolean levelScaling = false;
	/** XP amounts by level, used while levelScaling is on. */
	public com.randommaxing.engine.XpTable xpTable = com.randommaxing.engine.XpTable.DEFAULT;
	public int maxXp = 250_000;
	public int fixedLevels = 1;
	public int minLevels = 1;
	public int maxLevels = 3;
	public List<Integer> milestones = new ArrayList<>(Arrays.asList(10, 20, 30, 40, 50, 60, 70, 80, 90, 99));
	/** Skills per assignment for pathways that pick freely (Duos/Trios/Marathon fix their own). */
	public int skillsPerAssignment = 1;
	/** Skills in a Multi-skill XP objective. */
	public int multiSkillCount = 3;

	// ---- pathway rules ----
	public BaselineMode baseline = BaselineMode.JOURNEY_START;
	public int harmonizedThreshold = 5;
	public int harmonizedRandomness = 20;
	public int weightedStrength = 3;
	public List<List<Skill>> dependencyGroups = parseGroups(DEFAULT_GROUPS);
	public int dependencyFollowChance = 70;
	public List<Integer> brackets = new ArrayList<>(Arrays.asList(50, 60, 70, 80, 90, 99));
	public int completionistChallengeChance = 20;
	public boolean rogueSkipPenalty = true;
	public int rogueSkipPenaltyPercent = 25;
	public boolean rogueModifiers = true;
	public int rogueEliteChance = 15;
	public int bossMultiplier = 3;
	public int bossChainLength = 5;

	// ---- Mix of All ----
	/** Pathways Mix of All draws from; empty = all of them. */
	public java.util.Set<PathwayId> mixPathways = java.util.EnumSet.noneOf(PathwayId.class);
	public boolean mixRandomRoll = true;
	/** Random Roll's own settings, for Mix of All; null leaves Random Roll out. */
	public GeneratorSettings randomRoll;

	// ---- CLog Based Skilling ----
	/** Missing skilling collection log items per skill; empty when Collection Log tracking is off. */
	public java.util.Map<Skill, Integer> missingClogs = new java.util.EnumMap<>(Skill.class);
	public boolean clogsAvailable;
	/** Collection Log tracking is on but its data hasn't loaded yet (just after login). */
	public boolean clogsLoading;
	/** 99s that CLog Based Skilling may still pick (empty: none). */
	public java.util.Set<Skill> clogMaxed = java.util.EnumSet.noneOf(Skill.class);

	public static final String DEFAULT_GROUPS =
		"Mining > Smithing > Crafting; Fishing > Cooking; Woodcutting > Firemaking > Fletching; "
			+ "Farming > Herblore; Hunter > Cooking; Attack > Strength > Defence; Ranged > Fletching; "
			+ "Magic > Runecraft; Prayer > Construction; Thieving > Agility; Slayer > Hitpoints; Sailing > Construction";

	public static PathwaySettings defaults()
	{
		PathwaySettings s = new PathwaySettings();
		s.rules.avoidConsecutive = true;
		return s;
	}

	/** "50, 60, 99" -> sorted unique levels within 2..99; 99 is always included. */
	public static List<Integer> parseLevels(String text, List<Integer> fallback)
	{
		TreeSet<Integer> set = new TreeSet<>();
		if (text != null)
		{
			for (String part : text.split("[,;\\s]+"))
			{
				try
				{
					int v = Integer.parseInt(part.trim());
					if (v >= 2 && v <= Skills.MAX_LEVEL)
					{
						set.add(v);
					}
				}
				catch (NumberFormatException ignored)
				{
					// skip
				}
			}
		}
		if (set.isEmpty())
		{
			return new ArrayList<>(fallback);
		}
		set.add(Skills.MAX_LEVEL);
		return new ArrayList<>(set);
	}

	/** "Mining > Smithing > Crafting; Fishing > Cooking" -> ordered groups of known skills. */
	public static List<List<Skill>> parseGroups(String text)
	{
		List<List<Skill>> groups = new ArrayList<>();
		if (text == null)
		{
			return groups;
		}
		for (String g : text.split("[;\\n]"))
		{
			List<Skill> group = new ArrayList<>();
			for (String name : g.split("[>,\\-]+"))
			{
				Skill s = findSkill(name.trim());
				if (s != null && !group.contains(s))
				{
					group.add(s);
				}
			}
			if (group.size() >= 2)
			{
				groups.add(group);
			}
		}
		return groups;
	}

	private static Skill findSkill(String name)
	{
		if (name.isEmpty())
		{
			return null;
		}
		for (Skill s : Skills.TRAINABLE)
		{
			if (s.getName().equalsIgnoreCase(name) || s.name().equalsIgnoreCase(name))
			{
				return s;
			}
		}
		return name.equalsIgnoreCase("runecrafting") ? Skill.RUNECRAFT : null;
	}
}
