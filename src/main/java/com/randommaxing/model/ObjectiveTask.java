package com.randommaxing.model;

import net.runelite.api.Skill;

/**
 * One skill target inside an objective. Progress is always measured from {@link #startXp},
 * the skill's XP at the moment the objective was assigned, never from total XP.
 */
public class ObjectiveTask
{
	private Skill skill;
	private int startXp;
	private int targetXp;
	/** Level this task is aiming for, or 0 when it is a plain XP amount. */
	private int targetLevel;

	public ObjectiveTask()
	{
	}

	public ObjectiveTask(Skill skill, int startXp, int targetXp, int targetLevel)
	{
		this.skill = skill;
		this.startXp = startXp;
		this.targetXp = targetXp;
		this.targetLevel = targetLevel;
	}

	public Skill getSkill()
	{
		return skill;
	}

	public int getStartXp()
	{
		return startXp;
	}

	public int getTargetXp()
	{
		return targetXp;
	}

	public int getTargetLevel()
	{
		return targetLevel;
	}

	/** XP that has to be gained for this task. */
	public int getRequiredXp()
	{
		return Math.max(0, targetXp - startXp);
	}

	/** XP gained toward this task, clamped to [0, required]. */
	public int getProgress(int currentXp)
	{
		int gained = currentXp - startXp;
		return Math.max(0, Math.min(gained, getRequiredXp()));
	}

	public int getRemaining(int currentXp)
	{
		return getRequiredXp() - getProgress(currentXp);
	}

	public boolean isComplete(int currentXp)
	{
		return currentXp >= targetXp;
	}
}
