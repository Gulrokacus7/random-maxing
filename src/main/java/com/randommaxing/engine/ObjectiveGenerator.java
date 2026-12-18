package com.randommaxing.engine;

import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Skill;

/**
 * Builds new objectives from a settings snapshot and the player's current XP. Pure logic with no
 * RuneLite services or UI, so it is unit tested directly.
 *
 * <p>Invariant: no task ever targets more than {@link Skills#MAX_XP} (level 99). An XP objective
 * that would overshoot 99 becomes "reach level 99".
 */
public class ObjectiveGenerator
{
	/** Level milestones used by milestone objectives. */
	public static final int[] MILESTONES = {10, 20, 30, 40, 50, 60, 70, 80, 90, 99};

	private final Random rng;

	public ObjectiveGenerator(Random rng)
	{
		this.rng = rng;
	}

	/**
	 * @return a new objective, or null when no enabled skill is below 99
	 */
	public Objective generate(GeneratorSettings s, Map<Skill, Integer> xp, List<String> recent, long now)
	{
		List<Skill> eligible = SkillSelector.eligible(s, xp);
		if (eligible.isEmpty())
		{
			return null;
		}

		ObjectiveType type = pickType(s);
		Objective o = null;
		if (type == ObjectiveType.CHALLENGE)
		{
			o = challenge(s, xp, recent, eligible, now);
		}
		if (o == null)
		{
			if (type == ObjectiveType.CHALLENGE)
			{
				// Not enough skills for any challenge: fall back to a normal XP objective.
				type = ObjectiveType.XP_RANGE;
			}
			Skill skill = SkillSelector.pick(eligible, 1, s, recent, xp, rng).get(0);
			o = single(type, skill, s, xp, now);
		}
		return o;
	}

	ObjectiveType pickType(GeneratorSettings s)
	{
		switch (s.mode)
		{
			case MIXED:
				return mixedType(s);
			case FIXED_XP:
				return maybeChallenge(s, ObjectiveType.FIXED_XP);
			case LEVELS:
				return maybeChallenge(s, ObjectiveType.LEVELS);
			case MILESTONE:
				return maybeChallenge(s, ObjectiveType.MILESTONE);
			case XP_RANGE:
			default:
				return maybeChallenge(s, ObjectiveType.XP_RANGE);
		}
	}

	private ObjectiveType maybeChallenge(GeneratorSettings s, ObjectiveType base)
	{
		if (s.challengesEnabled && s.challengeChance > 0 && rng.nextInt(100) < s.challengeChance)
		{
			return ObjectiveType.CHALLENGE;
		}
		return base;
	}

	private ObjectiveType mixedType(GeneratorSettings s)
	{
		int xpW = Math.max(0, s.xpWeight);
		int lvW = Math.max(0, s.levelWeight);
		int msW = Math.max(0, s.milestoneWeight);
		int chW = s.challengesEnabled ? Math.max(0, s.challengeWeight) : 0;
		int total = xpW + lvW + msW + chW;
		if (total <= 0)
		{
			return ObjectiveType.XP_RANGE;
		}
		int r = rng.nextInt(total);
		if ((r -= xpW) < 0)
		{
			return ObjectiveType.XP_RANGE;
		}
		if ((r -= lvW) < 0)
		{
			return ObjectiveType.LEVELS;
		}
		if (r - msW < 0)
		{
			return ObjectiveType.MILESTONE;
		}
		return ObjectiveType.CHALLENGE;
	}

	/** Random XP amount for the range modes, inclusive of both ends. */
	int randomXp(GeneratorSettings s)
	{
		int min = s.effectiveMinXp();
		int max = s.effectiveMaxXp();
		if (min == max)
		{
			return min;
		}
		if (s.logScaleXp())
		{
			double lo = Math.log(min);
			double hi = Math.log(max);
			int v = (int) Math.round(Math.exp(lo + rng.nextDouble() * (hi - lo)));
			return Math.max(min, Math.min(max, v));
		}
		return min + (int) (rng.nextDouble() * ((long) max - min + 1));
	}

	private Objective single(ObjectiveType type, Skill skill, GeneratorSettings s, Map<Skill, Integer> xp, long now)
	{
		int start = Skills.xp(xp, skill);
		int level = Skills.level(start);
		ObjectiveTask task;
		String title;
		if (Skills.isMaxed(start) && type != ObjectiveType.FIXED_XP && type != ObjectiveType.XP_RANGE)
		{
			// Past 99 there are no levels: level and milestone objectives become XP ones.
			type = ObjectiveType.XP_RANGE;
		}
		switch (type)
		{
			case FIXED_XP:
			case XP_RANGE:
			{
				int amount = type == ObjectiveType.FIXED_XP ? s.effectiveFixedXp() : randomXp(s);
				if (s.levelScaling && !Skills.isMaxed(start))
				{
					amount = LevelScaling.scale(amount, level);
				}
				task = xpTask(skill, start, amount);
				title = task.getTargetLevel() == Skills.MAX_LEVEL
					? "Reach level 99"
					: String.format("Gain %,d XP", task.getRequiredXp());
				break;
			}
			case LEVELS:
			{
				int n = s.effectiveMinLevels() + rng.nextInt(s.effectiveMaxLevels() - s.effectiveMinLevels() + 1);
				int target = Math.min(Skills.MAX_LEVEL, level + n);
				task = levelTask(skill, start, target);
				int gained = target - level;
				title = String.format("Gain %d level%s (%d → %d)", gained, gained == 1 ? "" : "s", level, target);
				break;
			}
			case MILESTONE:
			default:
			{
				int target = nextMilestone(level, 0);
				task = levelTask(skill, start, target);
				title = "Reach level " + target;
				type = ObjectiveType.MILESTONE;
				break;
			}
		}
		return new Objective(type, title, Collections.singletonList(task), 1, false, now);
	}

	/** Milestone above {@code level}; {@code skip} = how many further milestones to jump. */
	static int nextMilestone(int level, int skip)
	{
		List<Integer> above = new ArrayList<>();
		for (int m : MILESTONES)
		{
			if (m > level)
			{
				above.add(m);
			}
		}
		if (above.isEmpty())
		{
			return Skills.MAX_LEVEL;
		}
		return above.get(Math.min(skip, above.size() - 1));
	}

	static ObjectiveTask xpTask(Skill skill, int start, int amount)
	{
		long target = (long) start + amount;
		if (Skills.isMaxed(start))
		{
			return new ObjectiveTask(skill, start, (int) Math.min(Skills.XP_CAP, target), 0);
		}
		if (target >= Skills.MAX_XP)
		{
			return new ObjectiveTask(skill, start, Skills.MAX_XP, Skills.MAX_LEVEL);
		}
		return new ObjectiveTask(skill, start, (int) target, 0);
	}

	static ObjectiveTask levelTask(Skill skill, int start, int targetLevel)
	{
		int level = Math.min(Skills.MAX_LEVEL, Math.max(targetLevel, Skills.level(start) + 1));
		return new ObjectiveTask(skill, start, Skills.xpForLevel(level), level);
	}

	private enum ChallengeKind
	{
		XP_TWO_SKILLS, XP_THREE_SKILLS, LEVEL_ANY_TWO, RANDOM_MILESTONE
	}

	private Objective challenge(GeneratorSettings s, Map<Skill, Integer> xp, List<String> recent, List<Skill> eligible, long now)
	{
		List<Skill> belowMax = new ArrayList<>();
		for (Skill skill : eligible)
		{
			if (!Skills.isMaxed(Skills.xp(xp, skill)))
			{
				belowMax.add(skill);
			}
		}
		List<ChallengeKind> kinds = new ArrayList<>();
		Collections.addAll(kinds, ChallengeKind.values());
		Collections.shuffle(kinds, rng);
		for (ChallengeKind kind : kinds)
		{
			switch (kind)
			{
				case XP_TWO_SKILLS:
					if (eligible.size() >= 2)
					{
						return multiXp(2, randomXp(s), s, xp, recent, eligible, now);
					}
					break;
				case XP_THREE_SKILLS:
					if (eligible.size() >= 3)
					{
						int each = Math.max(1_000, (int) Math.round(randomXp(s) / 2.0 / 1_000.0) * 1_000);
						return multiXp(3, each, s, xp, recent, eligible, now);
					}
					break;
				case LEVEL_ANY_TWO:
					if (belowMax.size() >= 2)
					{
						List<ObjectiveTask> tasks = new ArrayList<>();
						for (Skill skill : belowMax)
						{
							int start = Skills.xp(xp, skill);
							tasks.add(levelTask(skill, start, Skills.level(start) + 1));
						}
						return new Objective(ObjectiveType.CHALLENGE, "Gain 1 level in any 2 skills", tasks, 2, true, now);
					}
					break;
				case RANDOM_MILESTONE:
				default:
				{
					if (belowMax.isEmpty())
					{
						break;
					}
					Skill skill = SkillSelector.pick(belowMax, 1, s, recent, xp, rng).get(0);
					int start = Skills.xp(xp, skill);
					int target = nextMilestone(Skills.level(start), rng.nextInt(2));
					ObjectiveTask t = levelTask(skill, start, target);
					return new Objective(ObjectiveType.CHALLENGE, "Milestone challenge: reach level " + t.getTargetLevel(),
						Collections.singletonList(t), 1, false, now);
				}
			}
		}
		return null;
	}

	private Objective multiXp(int count, int each, GeneratorSettings s, Map<Skill, Integer> xp, List<String> recent,
		List<Skill> eligible, long now)
	{
		List<Skill> skills = SkillSelector.pick(eligible, count, s, recent, xp, rng);
		if (s.levelScaling)
		{
			// One amount for every skill (it's in the title): sized for the lowest of them.
			int lowest = Skills.MAX_LEVEL;
			for (Skill skill : skills)
			{
				int x = Skills.xp(xp, skill);
				lowest = Math.min(lowest, Skills.isMaxed(x) ? Skills.MAX_LEVEL : Skills.level(x));
			}
			each = LevelScaling.scale(each, lowest);
		}
		List<ObjectiveTask> tasks = new ArrayList<>();
		for (Skill skill : skills)
		{
			tasks.add(xpTask(skill, Skills.xp(xp, skill), each));
		}
		String title = String.format("Gain %,d XP in each of %d skills", each, skills.size());
		return new Objective(ObjectiveType.CHALLENGE, title, tasks, tasks.size(), false, now);
	}
}
