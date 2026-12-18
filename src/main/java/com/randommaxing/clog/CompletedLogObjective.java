package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.List;

/** History record of a finished Collection Log objective. */
public final class CompletedLogObjective
{
	private LogObjectiveType type;
	private String title;
	private String mode;
	private long assignedAt;
	private long completedAt;
	private int entries;
	private List<String> items;

	public CompletedLogObjective()
	{
	}

	public CompletedLogObjective(LogObjective o, String mode, long completedAt, int entries, List<String> items)
	{
		this.type = o.getType();
		this.title = o.getTitle();
		this.mode = mode;
		this.assignedAt = o.getAssignedAt();
		this.completedAt = completedAt;
		this.entries = entries;
		this.items = new ArrayList<>(items);
	}

	public LogObjectiveType getType()
	{
		return type;
	}

	public String getTitle()
	{
		return title;
	}

	public String getMode()
	{
		return mode;
	}

	public long getAssignedAt()
	{
		return assignedAt;
	}

	public long getCompletedAt()
	{
		return completedAt;
	}

	public int getEntries()
	{
		return entries;
	}

	public List<String> getItems()
	{
		return items == null ? new ArrayList<>() : items;
	}
}
