package com.randommaxing.pathway;

import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Skill;

/**
 * Turns a {@link Selection} into an {@link Objective}: decides HOW MUCH, never which skills.
 * Works the same for every pathway. No target ever exceeds level 99 or the selection's cap.
 */
public class ObjectiveFactory
{
	private final Random rng;
	private final com.randommaxing.engine.XpScaling scaling;

	public ObjectiveFactory(Random rng)
	{
		this.rng = rng;
		this.scaling = new com.randommaxing.engine.XpScaling(rng);
	}

	public Objective build(Selection sel, PathwaySettings s, Map<Skill, Integer> xp, long now)
	{
		scaling.setTable(s.xpTable);
		ObjectiveKind kind = sel.forcedKind != null ? sel.forcedKind : s.kind;
		double size = sel.sizeMultiplier * s.difficulty.roll(rng);
		int capXp = sel.levelCap >= Skills.MAX_LEVEL ? Skills.MAX_XP : Skills.xpForLevel(sel.levelCap);

		List<ObjectiveTask> tasks = new ArrayList<>();
		for (Skill skill : sel.skills)
		{
			tasks.add(task(kind, skill, Skills.xp(xp, skill), size, capXp, sel, s));
		}
		String title = title(kind, tasks, xp);
		return new Objective(kind.getType(), title, tasks, tasks.size(), false, now);
	}

	ObjectiveTask task(ObjectiveKind kind, Skill skill, int start, double size, int capXp, Selection sel, PathwaySettings s)
	{
		int level = Skills.level(start);
		if (Skills.isMaxed(start))
		{
			// Past 99: XP towards 200M (level and milestone kinds become XP ones). With level scaling on,
			// the post-99 table sizes it by virtual level.
			long amount = kind == ObjectiveKind.FIXED_XP ? scaleXp(s.fixedXp, size)
				: s.levelScaling ? scaling.target(start, size) : scaleXp(randomBetween(s.minXp, s.maxXp), size);
			amount = com.randommaxing.engine.XpScaling.capped(start, (int) Math.min(Integer.MAX_VALUE, amount));
			return new ObjectiveTask(skill, start, (int) Math.min(Skills.XP_CAP, start + amount), 0);
		}
		if (sel.oneLevel)
		{
			return new ObjectiveTask(skill, start, Skills.xpForLevel(level + 1), level + 1);
		}
		long target;
		switch (kind)
		{
			case FIXED_XP:
				target = start + scaleXp(s.fixedXp, size);
				break;
			case RANDOM_XP:
			case MULTI_SKILL_XP:
				// Level scaling on (the default): the shared level table. Off: your Minimum/Maximum XP.
				target = start + (s.levelScaling ? scaling.target(start, size) : scaleXp(randomBetween(s.minXp, s.maxXp), size));
				break;
			case FIXED_LEVELS:
				target = Skills.xpForLevel(Math.min(Skills.MAX_LEVEL, level + scaleLevels(s.fixedLevels, size)));
				break;
			case RANDOM_LEVELS:
				target = Skills.xpForLevel(Math.min(Skills.MAX_LEVEL, level + scaleLevels(randomBetween(s.minLevels, s.maxLevels), size)));
				break;
			case RANDOM_MILESTONE:
				target = Skills.xpForLevel(randomMilestone(level, s.milestones, sel.levelCap));
				break;
			case NEXT_MILESTONE:
			default:
				target = Skills.xpForLevel(nextMilestone(level, s.milestones, sel.milestoneSkip));
				break;
		}
		target = Math.min(target, Math.min(capXp, Skills.MAX_XP));
		if (target <= start)
		{
			// Only possible if a cap sits at the current level; nudge to the next level instead of a no-op.
			target = Math.min(Skills.MAX_XP, Skills.xpForLevel(level + 1));
		}
		int t = (int) target;
		boolean levelBased = !kind.isXp() || t == capXp || t == Skills.MAX_XP;
		return new ObjectiveTask(skill, start, t, levelBased ? Skills.level(t) : 0);
	}

	private static long scaleXp(int base, double size)
	{
		return Math.max(1, Math.round(base * size));
	}

	private static int scaleLevels(int base, double size)
	{
		return Math.max(1, (int) Math.round(base * size));
	}

	int randomBetween(int a, int b)
	{
		int lo = Math.max(1, Math.min(a, b));
		int hi = Math.max(1, Math.max(a, b));
		return lo + (int) (rng.nextDouble() * ((long) hi - lo + 1));
	}

	/** Next milestone strictly above {@code level}; {@code skip} jumps further ahead. 99 if none. */
	static int nextMilestone(int level, List<Integer> milestones, int skip)
	{
		List<Integer> above = new ArrayList<>();
		for (int m : milestones)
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
		return above.get(Math.min(Math.max(0, skip), above.size() - 1));
	}

	/** Any milestone above {@code level} and at most {@code cap}; never below the current level. */
	int randomMilestone(int level, List<Integer> milestones, int cap)
	{
		List<Integer> options = new ArrayList<>();
		for (int m : milestones)
		{
			if (m > level && m <= cap)
			{
				options.add(m);
			}
		}
		if (options.isEmpty())
		{
			return Math.min(cap, Skills.MAX_LEVEL);
		}
		return options.get(rng.nextInt(options.size()));
	}

	private static String title(ObjectiveKind kind, List<ObjectiveTask> tasks, Map<Skill, Integer> xp)
	{
		if (tasks.size() == 1)
		{
			ObjectiveTask t = tasks.get(0);
			int level = Skills.level(t.getStartXp());
			if (kind.isXp() || t.getTargetLevel() == 0)
			{
				return t.getTargetLevel() > 0 ? "Reach level " + t.getTargetLevel() : String.format("Gain %,d XP", t.getRequiredXp());
			}
			if (kind.isLevels())
			{
				int n = t.getTargetLevel() - level;
				return String.format("Gain %d level%s (%d \u2192 %d)", n, n == 1 ? "" : "s", level, t.getTargetLevel());
			}
			return "Reach level " + t.getTargetLevel();
		}
		int n = tasks.size();
		boolean pastMax = tasks.stream().anyMatch(t -> t.getTargetLevel() == 0);
		if (kind.isXp() || pastMax)
		{
			return "Gain XP in " + n + " skills";
		}
		if (kind.isLevels())
		{
			return "Gain levels in " + n + " skills";
		}
		return "Reach milestones in " + n + " skills";
	}
}
