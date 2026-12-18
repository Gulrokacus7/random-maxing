package com.randommaxing.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * Picks skills for new objectives, applying the repetition rules and weights. If the rules leave
 * too few skills, they are relaxed step by step (recent-skill rule first, then the
 * no-consecutive rule) rather than failing.
 */
public final class SkillSelector
{
	private SkillSelector()
	{
	}

	/** Enabled skills that are still below 99 (or allowed past it). */
	public static List<Skill> eligible(GeneratorSettings s, Map<Skill, Integer> xp)
	{
		List<Skill> out = new ArrayList<>();
		for (Skill skill : Skills.TRAINABLE)
		{
			if (s.canAssign(skill, Skills.xp(xp, skill)))
			{
				out.add(skill);
			}
		}
		return out;
	}

	/**
	 * Picks {@code count} distinct skills from {@code eligible}.
	 *
	 * @param recent recently assigned skill names, newest last
	 * @return the picked skills; fewer than {@code count} only if {@code eligible} is smaller
	 */
	public static List<Skill> pick(List<Skill> eligible, int count, GeneratorSettings s,
		List<String> recent, Map<Skill, Integer> xp, Random rng)
	{
		List<Skill> candidates = filter(eligible, s, recent, s.recentExclusion, s.avoidConsecutive);
		if (candidates.size() < count)
		{
			candidates = filter(eligible, s, recent, 0, s.avoidConsecutive);
		}
		if (candidates.size() < count)
		{
			candidates = new ArrayList<>(eligible);
		}

		List<Skill> picked = new ArrayList<>();
		List<Skill> pool = new ArrayList<>(candidates);
		while (picked.size() < count && !pool.isEmpty())
		{
			Skill s1 = weightedPick(pool, s, xp, rng);
			picked.add(s1);
			pool.remove(s1);
		}
		return picked;
	}

	private static List<Skill> filter(List<Skill> eligible, GeneratorSettings s, List<String> recent,
		int recentExclusion, boolean avoidConsecutive)
	{
		Set<String> blocked = new HashSet<>();
		if (recent != null && !recent.isEmpty())
		{
			if (avoidConsecutive)
			{
				blocked.add(recent.get(recent.size() - 1));
			}
			for (int i = recent.size() - 1, n = 0; i >= 0 && n < recentExclusion; i--, n++)
			{
				blocked.add(recent.get(i));
			}
		}
		List<Skill> out = new ArrayList<>();
		for (Skill skill : eligible)
		{
			if (!blocked.contains(skill.name()))
			{
				out.add(skill);
			}
		}
		return out;
	}

	static double weight(Skill skill, GeneratorSettings s, Map<Skill, Integer> xp)
	{
		double w = s.weightOf(skill);
		if (s.favorLowSkills)
		{
			double remaining = Skills.xpToMax(Skills.xp(xp, skill)) / (double) Skills.MAX_XP;
			w *= 0.1 + remaining;
		}
		return w;
	}

	private static Skill weightedPick(List<Skill> pool, GeneratorSettings s, Map<Skill, Integer> xp, Random rng)
	{
		double total = 0;
		double[] weights = new double[pool.size()];
		for (int i = 0; i < pool.size(); i++)
		{
			weights[i] = weight(pool.get(i), s, xp);
			total += weights[i];
		}
		if (total <= 0)
		{
			// Every candidate weighs 0: fall back to an equal pick instead of stalling.
			return pool.get(rng.nextInt(pool.size()));
		}
		double r = rng.nextDouble() * total;
		for (int i = 0; i < pool.size(); i++)
		{
			r -= weights[i];
			if (r < 0)
			{
				return pool.get(i);
			}
		}
		return pool.get(pool.size() - 1);
	}
}
