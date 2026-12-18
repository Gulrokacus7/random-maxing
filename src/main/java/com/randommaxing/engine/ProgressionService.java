package com.randommaxing.engine;

import com.randommaxing.model.CompletedObjective;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ProgressionState;
import com.randommaxing.model.TaskRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;

/** Updates a {@link ProgressionState} as objectives are assigned, completed or rerolled. */
public final class ProgressionService
{
	private ProgressionService()
	{
	}

	/** Makes {@code o} the active objective and remembers its skills for the repetition rules. */
	public static void assign(ProgressionState st, Objective o)
	{
		st.setCurrent(o);
		st.setAwaitingManual(false);
		if (o != null && !o.isAnyOf())
		{
			List<String> recent = st.getRecentSkills();
			for (ObjectiveTask t : o.getTasks())
			{
				recent.add(t.getSkill().name());
			}
			while (recent.size() > ProgressionState.RECENT_LIMIT)
			{
				recent.remove(0);
			}
		}
	}

	/**
	 * Records the active objective as completed and clears it. Only tasks that were actually
	 * finished count toward per-skill totals and earned XP.
	 *
	 * @return the history entry that was added
	 */
	public static CompletedObjective complete(ProgressionState st, Map<Skill, Integer> xp, long now)
	{
		Objective o = st.getCurrent();
		if (o == null)
		{
			return null;
		}
		List<String> skills = new ArrayList<>();
		List<TaskRecord> records = new ArrayList<>();
		long gained = 0;
		for (ObjectiveTask t : o.getTasks())
		{
			int cur = Skills.xp(xp, t.getSkill());
			// Any-of objectives list every skill; only record the ones that finished.
			if (!o.isAnyOf() || t.isComplete(cur))
			{
				records.add(new TaskRecord(t.getSkill().name(), t.getStartXp(), t.getTargetXp(), cur, t.isComplete(cur)));
			}
			if (t.isComplete(cur))
			{
				skills.add(t.getSkill().name());
				gained += t.getRequiredXp();
				st.getSkillObjectiveCounts().merge(t.getSkill().name(), 1, Integer::sum);
			}
		}
		CompletedObjective entry = new CompletedObjective(o.getType(), o.getTitle(), skills, gained,
			o.getAssignedAt(), now, o.getActiveMillis());
		entry.setDetails(o.getPathway(), o.getDifficulty(), records);
		String system = systemKey(o.getPathway());
		st.getPathwayCompleted().merge(system, 1, Integer::sum);
		st.getPathwayXp().merge(system, gained, Long::sum);

		List<CompletedObjective> history = st.getHistory();
		history.add(entry);
		while (history.size() > ProgressionState.HISTORY_LIMIT)
		{
			history.remove(0);
		}
		st.setTotalCompleted(st.getTotalCompleted() + 1);
		st.setTotalObjectiveXp(st.getTotalObjectiveXp() + gained);
		st.setTotalActiveMillis(st.getTotalActiveMillis() + o.getActiveMillis());
		st.setCurrentStreak(st.getCurrentStreak() + 1);
		st.setLongestStreak(Math.max(st.getLongestStreak(), st.getCurrentStreak()));
		st.setCurrent(null);
		return entry;
	}

	/** Throws away the active objective. Breaks the streak. */
	public static void reroll(ProgressionState st)
	{
		if (st.getCurrent() != null)
		{
			st.setRerolls(st.getRerolls() + 1);
			st.setCurrentStreak(0);
			st.setCurrent(null);
		}
	}

	/** A paid skip: counts as a reroll but keeps the streak (like a Slayer points skip). */
	public static void paidSkip(ProgressionState st)
	{
		if (st.getCurrent() != null)
		{
			st.setRerolls(st.getRerolls() + 1);
			st.setCurrent(null);
		}
	}

	/** Stats key for an objective's system: its pathway id, or RANDOM_ROLL. */
	public static String systemKey(String pathway)
	{
		return pathway == null ? RANDOM_ROLL : pathway;
	}

	public static final String RANDOM_ROLL = "RANDOM_ROLL";

	/**
	 * Swaps out the active objective without a streak penalty, used when switching pathways
	 * with "replace now".
	 */
	public static void replace(ProgressionState st)
	{
		if (st.getCurrent() != null)
		{
			st.setReplaced(st.getReplaced() + 1);
			st.setCurrent(null);
		}
	}

	/** Records each skill's current XP as its journey starting point, for skills not yet recorded. */
	public static void ensureBaseline(ProgressionState st, Map<Skill, Integer> xp)
	{
		for (Skill s : Skills.TRAINABLE)
		{
			st.getBaselineXp().putIfAbsent(s.name(), Skills.xp(xp, s));
		}
	}

	/** True when every trainable skill is at 99, whatever is enabled. */
	public static boolean isFullyMaxed(Map<Skill, Integer> xp)
	{
		for (Skill s : Skills.TRAINABLE)
		{
			if (!Skills.isMaxed(Skills.xp(xp, s)))
			{
				return false;
			}
		}
		return true;
	}

	/** XP still needed to reach 99 in every trainable skill. */
	public static long xpToMaxTotal(Map<Skill, Integer> xp)
	{
		long sum = 0;
		for (Skill s : Skills.TRAINABLE)
		{
			sum += Skills.xpToMax(Skills.xp(xp, s));
		}
		return sum;
	}

	/** Fraction (0..1) of the XP needed for 99 in every skill that the player already has. */
	public static double maxProgress(Map<Skill, Integer> xp)
	{
		long have = 0;
		for (Skill s : Skills.TRAINABLE)
		{
			have += Math.min(Skills.MAX_XP, Skills.xp(xp, s));
		}
		return have / ((double) Skills.MAX_XP * Skills.TRAINABLE.size());
	}

	public static int maxedCount(Map<Skill, Integer> xp)
	{
		int n = 0;
		for (Skill s : Skills.TRAINABLE)
		{
			if (Skills.isMaxed(Skills.xp(xp, s)))
			{
				n++;
			}
		}
		return n;
	}
}
