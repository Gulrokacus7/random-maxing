package com.randommaxing.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;

/**
 * An assigned objective. Most objectives have one task. Challenges may have several tasks and may
 * only require some of them ("gain a level in any 2 skills" has one task per skill and
 * requiredCount = 2).
 */
public class Objective
{
	private ObjectiveType type;
	/** Short headline, e.g. "Gain 87,432 XP" or "Gain 1 level in any 2 skills". */
	private String title;
	private List<ObjectiveTask> tasks = new ArrayList<>();
	private int requiredCount;
	/** True when the player picks which tasks to finish (the "any N skills" challenges). */
	private boolean anyOf;
	private long assignedAt;
	/** Logged-in time spent on this objective, flushed at logout, completion and shutdown. */
	private long activeMillis;
	/** For XP/hr: XP gained and time spent while counting, and the progress XP when the current stretch began. */
	private long rateXp;
	private long rateMillis;
	private long rateMark;
	/** Pathway id that generated this objective; null = Random Roll. */
	private String pathway;
	/** Difficulty label in effect when generated (pathways only). */
	private String difficulty;
	/** Optional flavor tag shown above the title, e.g. "ELITE" or "Chapter 2". */
	private String tag;

	public Objective()
	{
	}

	public Objective(ObjectiveType type, String title, List<ObjectiveTask> tasks, int requiredCount, boolean anyOf, long assignedAt)
	{
		this.type = type;
		this.title = title;
		this.tasks = new ArrayList<>(tasks);
		this.requiredCount = requiredCount;
		this.anyOf = anyOf;
		this.assignedAt = assignedAt;
	}

	public ObjectiveType getType()
	{
		return type;
	}

	public String getTitle()
	{
		return title;
	}

	public List<ObjectiveTask> getTasks()
	{
		return tasks;
	}

	public int getRequiredCount()
	{
		return requiredCount;
	}

	public boolean isAnyOf()
	{
		return anyOf;
	}

	public long getAssignedAt()
	{
		return assignedAt;
	}

	public long getActiveMillis()
	{
		return activeMillis;
	}

	/** Counting starts (again) at this progress: XP gained before it, like on another client, isn't in XP/hr. */
	public void startStretch(long progressXp)
	{
		rateMark = progressXp;
	}

	/** Adds a stretch of logged-in time that ended at this progress. */
	public void addStretch(long millis, long progressXp)
	{
		if (millis > 0)
		{
			activeMillis += millis;
			rateMillis += millis;
			rateXp += Math.max(0, progressXp - rateMark);
		}
		rateMark = progressXp;
	}

	/** XP per hour, with {@code liveMillis} of time not added yet; 0 in the first minute. */
	public long xpPerHour(long progressXp, long liveMillis)
	{
		long millis = rateMillis + liveMillis;
		long gained = rateXp + Math.max(0, progressXp - rateMark);
		return millis < 60_000 ? 0 : Math.round(gained * 3_600_000.0 / millis);
	}

	public String getPathway()
	{
		return pathway;
	}

	public void setPathway(String pathway)
	{
		this.pathway = pathway;
	}

	public String getDifficulty()
	{
		return difficulty;
	}

	public void setDifficulty(String difficulty)
	{
		this.difficulty = difficulty;
	}

	public String getTag()
	{
		return tag;
	}

	public void setTag(String tag)
	{
		this.tag = tag;
	}

	public boolean isMultiTask()
	{
		return tasks.size() > 1;
	}

	private static int xpOf(Map<Skill, Integer> xp, Skill skill)
	{
		Integer v = xp.get(skill);
		return v == null ? 0 : v;
	}

	public int countCompletedTasks(Map<Skill, Integer> xp)
	{
		int n = 0;
		for (ObjectiveTask t : tasks)
		{
			if (t.isComplete(xpOf(xp, t.getSkill())))
			{
				n++;
			}
		}
		return n;
	}

	public boolean isComplete(Map<Skill, Integer> xp)
	{
		return !tasks.isEmpty() && countCompletedTasks(xp) >= requiredCount;
	}

	/**
	 * Overall progress in XP terms. For "all of" objectives this is the sum over tasks. For
	 * "any of" objectives it is the sum of the best {@code requiredCount} tasks, measured as
	 * fractions, scaled to a 0..1 fraction via {@link #getProgressFraction}.
	 */
	public long getProgressXp(Map<Skill, Integer> xp)
	{
		if (anyOf)
		{
			return bestTasks(xp).stream().mapToLong(t -> t.getProgress(xpOf(xp, t.getSkill()))).sum();
		}
		long sum = 0;
		for (ObjectiveTask t : tasks)
		{
			sum += t.getProgress(xpOf(xp, t.getSkill()));
		}
		return sum;
	}

	public long getRequiredXp(Map<Skill, Integer> xp)
	{
		if (anyOf)
		{
			return bestTasks(xp).stream().mapToLong(ObjectiveTask::getRequiredXp).sum();
		}
		long sum = 0;
		for (ObjectiveTask t : tasks)
		{
			sum += t.getRequiredXp();
		}
		return sum;
	}

	public double getProgressFraction(Map<Skill, Integer> xp)
	{
		long req = getRequiredXp(xp);
		if (req <= 0)
		{
			return isComplete(xp) ? 1.0 : 0.0;
		}
		return Math.min(1.0, getProgressXp(xp) / (double) req);
	}

	/** The {@code requiredCount} tasks closest to completion (by fraction done). */
	public List<ObjectiveTask> bestTasks(Map<Skill, Integer> xp)
	{
		List<ObjectiveTask> sorted = new ArrayList<>(tasks);
		sorted.sort((a, b) -> Double.compare(fraction(b, xp), fraction(a, xp)));
		return sorted.subList(0, Math.min(requiredCount, sorted.size()));
	}

	private static double fraction(ObjectiveTask t, Map<Skill, Integer> xp)
	{
		int req = t.getRequiredXp();
		return req <= 0 ? 1.0 : t.getProgress(xpOf(xp, t.getSkill())) / (double) req;
	}
}
