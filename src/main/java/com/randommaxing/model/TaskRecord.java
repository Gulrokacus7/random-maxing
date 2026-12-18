package com.randommaxing.model;

/** Per-skill detail stored in history: where the task started, its target, and where it ended. */
public class TaskRecord
{
	private String skill;
	private int startXp;
	private int targetXp;
	private int endXp;
	private boolean completed;

	public TaskRecord()
	{
	}

	public TaskRecord(String skill, int startXp, int targetXp, int endXp, boolean completed)
	{
		this.skill = skill;
		this.startXp = startXp;
		this.targetXp = targetXp;
		this.endXp = endXp;
		this.completed = completed;
	}

	public String getSkill()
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

	public int getEndXp()
	{
		return endXp;
	}

	public boolean isCompleted()
	{
		return completed;
	}
}
