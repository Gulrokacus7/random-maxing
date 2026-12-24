package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;

/** History record of a finished Collection Log objective. */
public final class CompletedLogObjective
{
	@Getter
	private LogObjectiveType type;
	@Getter
	private String title;
	@Getter
	private String mode;
	@Getter
	private long assignedAt;
	@Getter
	private long completedAt;
	@Getter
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

	public List<String> getItems()
	{
		return items == null ? new ArrayList<>() : items;
	}
}
