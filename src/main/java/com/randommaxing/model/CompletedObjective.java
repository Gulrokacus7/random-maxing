package com.randommaxing.model;

import java.util.ArrayList;
import java.util.List;

/** A history entry for a finished objective. Skills are stored by name for stable JSON. */
public class CompletedObjective
{
	private ObjectiveType type;
	private String title;
	private List<String> skills = new ArrayList<>();
	private long xpGained;
	private long assignedAt;
	private long completedAt;
	private long activeMillis;
	/** Added with pathways; null in entries recorded before. null pathway = Random Roll. */
	private String pathway;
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

	public ObjectiveType getType()
	{
		return type;
	}

	public String getTitle()
	{
		return title;
	}

	public List<String> getSkills()
	{
		return skills;
	}

	public long getXpGained()
	{
		return xpGained;
	}

	public long getAssignedAt()
	{
		return assignedAt;
	}

	public long getCompletedAt()
	{
		return completedAt;
	}

	public long getActiveMillis()
	{
		return activeMillis;
	}

	public String getPathway()
	{
		return pathway;
	}

	public String getDifficulty()
	{
		return difficulty;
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
