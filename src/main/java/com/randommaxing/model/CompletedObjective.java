package com.randommaxing.model;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;

/** A history entry for a finished objective. Skills are stored by name for stable JSON. */
public class CompletedObjective
{
	@Getter
	private ObjectiveType type;
	@Getter
	private String title;
	@Getter
	private List<String> skills = new ArrayList<>();
	@Getter
	private long xpGained;
	@Getter
	private long assignedAt;
	@Getter
	private long completedAt;
	@Getter
	private long activeMillis;
	/** Added with pathways; null in entries recorded before. null pathway = Random Roll. */
	@Getter
	private String pathway;
	@Getter
	private String difficulty;
	private List<TaskRecord> tasks;

	public CompletedObjective()
	{
	}

	public CompletedObjective(ObjectiveType type, String title, List<String> skills, long xpGained,
		long assignedAt, long completedAt, long activeMillis)
	{
		this.type = type;
		this.title = title;
		this.skills = new ArrayList<>(skills);
		this.xpGained = xpGained;
		this.assignedAt = assignedAt;
		this.completedAt = completedAt;
		this.activeMillis = activeMillis;
	}

	public List<TaskRecord> getTasks()
	{
		return tasks == null ? new ArrayList<>() : tasks;
	}

	public void setDetails(String pathway, String difficulty, List<TaskRecord> tasks)
	{
		this.pathway = pathway;
		this.difficulty = difficulty;
		this.tasks = new ArrayList<>(tasks);
	}
}
