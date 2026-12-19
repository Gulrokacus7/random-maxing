package com.randommaxing.engine;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * A plain snapshot of everything the generator needs. Built from the RuneLite config by the
 * plugin, or directly by tests, so the engine never touches RuneLite services or the UI.
 */
public class GeneratorSettings
{
	public RandomizationMode mode = RandomizationMode.XP_RANGE;
	public Difficulty difficulty = Difficulty.CUSTOM;

	public int fixedXp = 50_000;
	public int minXp = 50_000;
	public int maxXp = 250_000;
	/**
	 * Smaller XP objectives for low-level skills (see {@link LevelScaling}). Off here so code that builds
	 * settings directly (tests, the Random Roll golden test) keeps the original sizes; the plugin turns
	 * it on from the "Smaller objectives at low levels" setting.
	 */
	public boolean levelScaling = false;
	/** Set for "By level" sizes: XP amounts come from this table ({@link RandomRollSizes}); null otherwise. */
	public XpTable xpTable;
	public int minLevels = 1;
	public int maxLevels = 3;

	/** Mixed mode weights (relative, not required to sum to 100). */
	public int xpWeight = 40;
	public int levelWeight = 30;
	public int milestoneWeight = 20;
	public int challengeWeight = 10;

	public boolean challengesEnabled = true;
	/** Percent chance of a challenge in the non-mixed modes. */
	public int challengeChance = 10;

	public Set<Skill> enabledSkills = EnumSet.noneOf(Skill.class);
	/** Skills that stay assignable after 99 (their objectives count XP towards 200M). Empty = none. */
	public Set<Skill> maxedAllowed = EnumSet.noneOf(Skill.class);
	public boolean avoidConsecutive = true;
	/** A skill can't be assigned again until this many other assignments have passed (0 = off). */
	public int recentExclusion = 0;
	/** Relative per-skill weights; missing skills weigh 1.0, 0 means never. */
	public Map<Skill, Double> skillWeights = new EnumMap<>(Skill.class);
	/** Skills further from 99 become more likely. */
	public boolean favorLowSkills = false;

	/** Enabled, and either below 99 or allowed past it (and below 200M). */
	public boolean canAssign(Skill skill, int xp)
	{
		if (!enabledSkills.contains(skill))
		{
			return false;
		}
		return !Skills.isMaxed(xp) || (maxedAllowed != null && maxedAllowed.contains(skill) && xp < Skills.XP_CAP);
	}

	public static GeneratorSettings allSkills()
	{
		GeneratorSettings s = new GeneratorSettings();
		s.enabledSkills.addAll(Skills.TRAINABLE);
		return s;
	}

	public int effectiveFixedXp()
	{
		return difficulty == Difficulty.CUSTOM ? Math.max(1, fixedXp) : difficulty.fixedXp;
	}

	public int effectiveMinXp()
	{
		int min = difficulty == Difficulty.CUSTOM ? minXp : difficulty.minXp;
		int max = difficulty == Difficulty.CUSTOM ? maxXp : difficulty.maxXp;
		return Math.max(1, Math.min(min, max));
	}

	public int effectiveMaxXp()
	{
		int min = difficulty == Difficulty.CUSTOM ? minXp : difficulty.minXp;
		int max = difficulty == Difficulty.CUSTOM ? maxXp : difficulty.maxXp;
		return Math.max(1, Math.max(min, max));
	}

	public int effectiveMinLevels()
	{
		int min = difficulty == Difficulty.CUSTOM ? minLevels : difficulty.minLevels;
		int max = difficulty == Difficulty.CUSTOM ? maxLevels : difficulty.maxLevels;
		return Math.max(1, Math.min(min, max));
	}

	public int effectiveMaxLevels()
	{
		int min = difficulty == Difficulty.CUSTOM ? minLevels : difficulty.minLevels;
		int max = difficulty == Difficulty.CUSTOM ? maxLevels : difficulty.maxLevels;
		return Math.max(1, Math.max(min, max));
	}

	public boolean logScaleXp()
	{
		return difficulty.logScale;
	}

	public double weightOf(Skill skill)
	{
		Double w = skillWeights.get(skill);
		return w == null ? 1.0 : Math.max(0, w);
	}

	/**
	 * Parses "Agility:2, Runecraft:0.5, Construction:0" into a weight map. Unknown skills and bad
	 * numbers are ignored so a typo never breaks generation.
	 */
	public static Map<Skill, Double> parseWeights(String text)
	{
		Map<Skill, Double> map = new EnumMap<>(Skill.class);
		if (text == null)
		{
			return map;
		}
		for (String part : text.split("[,;\\n]"))
		{
			String[] kv = part.split("[:=]");
			if (kv.length != 2)
			{
				continue;
			}
			Skill skill = findSkill(kv[0].trim());
			if (skill == null)
			{
				continue;
			}
			try
			{
				double w = Double.parseDouble(kv[1].trim());
				if (w >= 0 && !Double.isInfinite(w) && !Double.isNaN(w))
				{
					map.put(skill, w);
				}
			}
			catch (NumberFormatException ignored)
			{
				// skip malformed entry
			}
		}
		return map;
	}

	static Skill findSkill(String name)
	{
		for (Skill s : Skills.TRAINABLE)
		{
			if (s.getName().equalsIgnoreCase(name) || s.name().equalsIgnoreCase(name))
			{
				return s;
			}
		}
		if (name.equalsIgnoreCase("rc") || name.equalsIgnoreCase("runecrafting"))
		{
			return findSkill("Runecraft");
		}
		return null;
	}
}
