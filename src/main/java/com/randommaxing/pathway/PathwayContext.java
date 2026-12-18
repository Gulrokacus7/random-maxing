package com.randommaxing.pathway;

import com.randommaxing.engine.SkillSelector;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.PathwayData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import net.runelite.api.Skill;

/** Everything a pathway may look at when choosing skills, plus shared selection helpers. */
public class PathwayContext
{
	public final PathwaySettings settings;
	public final Map<Skill, Integer> xp;
	public final Map<String, Integer> baseline;
	public final List<String> recent;
	public final PathwayData data;
	public final Random rng;
	public final int streak;
	public final long now;
	/** Enabled skills below 99 (and below {@link #levelCap} for a restricted context). */
	public final List<Skill> eligible;
	public final int levelCap;

	public PathwayContext(PathwaySettings settings, Map<Skill, Integer> xp, Map<String, Integer> baseline,
		List<String> recent, PathwayData data, Random rng, int streak, long now)
	{
		this(settings, xp, baseline, recent, data, rng, streak, now, computeEligible(settings, xp), Skills.MAX_LEVEL);
	}

	private PathwayContext(PathwaySettings settings, Map<Skill, Integer> xp, Map<String, Integer> baseline,
		List<String> recent, PathwayData data, Random rng, int streak, long now, List<Skill> eligible, int levelCap)
	{
		this.settings = settings;
		this.xp = xp;
		this.baseline = baseline;
		this.recent = recent;
		this.data = data;
		this.rng = rng;
		this.streak = streak;
		this.now = now;
		this.eligible = Collections.unmodifiableList(eligible);
		this.levelCap = levelCap;
	}

	private static List<Skill> computeEligible(PathwaySettings s, Map<Skill, Integer> xp)
	{
		List<Skill> out = new ArrayList<>();
		for (Skill skill : Skills.TRAINABLE)
		{
			if (s.rules.canAssign(skill, Skills.xp(xp, skill)))
			{
				out.add(skill);
			}
		}
		return out;
	}

	/** A context limited to skills below {@code cap}; used by bracket-style pathways. */
	public PathwayContext restrictBelow(int cap)
	{
		List<Skill> list = new ArrayList<>();
		for (Skill s : eligible)
		{
			if (level(s) < cap)
			{
				list.add(s);
			}
		}
		return new PathwayContext(settings, xp, baseline, recent, data, rng, streak, now, list, Math.min(cap, levelCap));
	}

	public int xpOf(Skill s)
	{
		return Skills.xp(xp, s);
	}

	public int level(Skill s)
	{
		return Skills.level(xpOf(s));
	}

	/**
	 * Normalized progress toward 99 in 0..1:
	 * (current XP - starting XP) / (XP for 99 - starting XP).
	 */
	public double progress(Skill s)
	{
		return normalized(xpOf(s), startXp(s));
	}

	public int startXp(Skill s)
	{
		if (settings.baseline == BaselineMode.LEVEL_ONE)
		{
			return 0;
		}
		Integer b = baseline == null ? null : baseline.get(s.name());
		return b == null ? xpOf(s) : b;
	}

	public static double normalized(int current, int start)
	{
		int denom = Skills.MAX_XP - start;
		if (denom <= 0)
		{
			return 1.0;
		}
		return Math.max(0, Math.min(1, (current - start) / (double) denom));
	}

	/** How many skills a free-choice pathway should pick. */
	public int requestedCount()
	{
		int n = settings.kind == ObjectiveKind.MULTI_SKILL_XP
			? Math.max(2, settings.multiSkillCount)
			: Math.max(1, settings.skillsPerAssignment);
		return Math.max(1, Math.min(n, eligible.size()));
	}

	/** Random pick using the player's repeat rules and skill weights. */
	public List<Skill> pickWithRules(List<Skill> candidates, int count)
	{
		if (candidates.isEmpty())
		{
			return new ArrayList<>();
		}
		return SkillSelector.pick(candidates, Math.min(count, candidates.size()), settings.rules, recent, xp, rng);
	}

	/** Uniform random pick, ignoring repeat rules and weights. */
	public List<Skill> pickUniform(List<Skill> candidates, int count)
	{
		List<Skill> pool = new ArrayList<>(candidates);
		Collections.shuffle(pool, rng);
		return new ArrayList<>(pool.subList(0, Math.min(count, pool.size())));
	}

	/** Candidates minus skills blocked by the repeat rules; falls back gracefully if that empties it. */
	public List<Skill> applyRepeatRules(List<Skill> candidates)
	{
		Set<String> blocked = new HashSet<>();
		if (!recent.isEmpty())
		{
			if (settings.rules.avoidConsecutive)
			{
				blocked.add(recent.get(recent.size() - 1));
			}
			for (int i = recent.size() - 1, n = 0; i >= 0 && n < settings.rules.recentExclusion; i--, n++)
			{
				blocked.add(recent.get(i));
			}
		}
		List<Skill> out = new ArrayList<>();
		for (Skill s : candidates)
		{
			if (!blocked.contains(s.name()))
			{
				out.add(s);
			}
		}
		return out.isEmpty() ? new ArrayList<>(candidates) : out;
	}

	/** Weighted pick of {@code count} distinct skills (weights also multiplied by per-skill weights). */
	public List<Skill> pickWeighted(List<Skill> candidates, int count, ToDoubleFunction<Skill> weight)
	{
		List<Skill> pool = new ArrayList<>(candidates);
		List<Skill> picked = new ArrayList<>();
		while (picked.size() < count && !pool.isEmpty())
		{
			double total = 0;
			double[] w = new double[pool.size()];
			for (int i = 0; i < pool.size(); i++)
			{
				w[i] = Math.max(0, weight.applyAsDouble(pool.get(i))) * settings.rules.weightOf(pool.get(i));
				total += w[i];
			}
			Skill chosen = pool.get(pool.size() - 1);
			if (total <= 0)
			{
				chosen = pool.get(rng.nextInt(pool.size()));
			}
			else
			{
				double r = rng.nextDouble() * total;
				for (int i = 0; i < pool.size(); i++)
				{
					r -= w[i];
					if (r < 0)
					{
						chosen = pool.get(i);
						break;
					}
				}
			}
			picked.add(chosen);
			pool.remove(chosen);
		}
		return picked;
	}

	/** Eligible skills sorted by normalized progress, lowest first. */
	public List<Skill> byProgress()
	{
		List<Skill> sorted = new ArrayList<>(eligible);
		sorted.sort(Comparator.comparingDouble(this::progress));
		return sorted;
	}

	public double averageProgress()
	{
		return eligible.stream().mapToDouble(this::progress).average().orElse(1.0);
	}
}
