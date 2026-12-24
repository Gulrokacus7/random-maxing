package com.randommaxing.model;

import lombok.Getter;

/** Per-skill detail stored in history: where the task started, its target, and where it ended. */
@Getter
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
}
