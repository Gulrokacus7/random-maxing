package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** An active Collection Log objective. */
public final class LogObjective
{
	@Getter
	private LogObjectiveType type;
	private String title;
	/** LogCategory name, for category objectives. */
	@Getter
	private String category;
	/** Page name, for page objectives. */
	@Getter
	private String page;
	@Getter
	private int required;
	/** The game's count (overall or the category's) when assigned, for count-based objectives. */
	@Getter
	private int startCount;
	@Getter
	private long assignedAt;
	/** Challenge mode: assignedAt of the skill objective this is paired with (0 = not paired). */
	@Getter
	@Setter
	private long linkedTo;
	/** Skilling clogs: the items that count (null = the whole page), and the skill it came from. */
	@Getter
	@Setter
	private List<Integer> items;
	@Getter
	@Setter
	private String skill;
	/** CLog Based Skilling (XP backup): reaching this XP in {@link #skill} also completes the goal. 0 = no backup. */
	@Getter
	private int backupStartXp;
	@Getter
	private int backupTargetXp;
	/** Skilling clogs: items you picked to hunt. When set, only these count. Null or empty = the normal goal. */
	private List<Integer> hunting;
	/** The title while hunting (the normal title is kept for when you stop). */
	private String huntTitle;

	public LogObjective()
	{
	}

	public LogObjective(LogObjectiveType type, String title, String category, String page, int required, int startCount, long assignedAt)
	{
		this.type = type;
		this.title = title;
		this.category = category;
		this.page = page;
		this.required = required;
		this.startCount = startCount;
		this.assignedAt = assignedAt;
	}

	public String getTitle()
	{
		return isHunting() && huntTitle != null ? huntTitle : title;
	}

	public boolean isHunting()
	{
		return hunting != null && !hunting.isEmpty();
	}

	public List<Integer> getHunting()
	{
		return hunting == null ? Collections.emptyList() : hunting;
	}

	public void setHunting(List<Integer> hunting, String huntTitle)
	{
		this.hunting = hunting == null || hunting.isEmpty() ? null : new ArrayList<>(hunting);
		this.huntTitle = this.hunting == null ? null : huntTitle;
	}

	public void setBackupXp(int start, int target)
	{
		backupStartXp = start;
		backupTargetXp = target;
	}

	public boolean hasXpBackup()
	{
		return backupTargetXp > 0 && skill != null;
	}
}
