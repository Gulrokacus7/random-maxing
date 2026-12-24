package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** An active Collection Log objective. */
public final class LogObjective
{
	private LogObjectiveType type;
	private String title;
	/** LogCategory name, for category objectives. */
	private String category;
	/** Page name, for page objectives. */
	private String page;
	private int required;
	/** The game's count (overall or the category's) when assigned, for count-based objectives. */
	private int startCount;
	private long assignedAt;
	/** Challenge mode: assignedAt of the skill objective this is paired with (0 = not paired). */
	private long linkedTo;
	/** Skilling clogs: the items that count (null = the whole page), and the skill it came from. */
	private List<Integer> items;
	private String skill;
	/** CLog Based Skilling (XP backup): reaching this XP in {@link #skill} also completes the goal. 0 = no backup. */
	private int backupStartXp;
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

	public List<Integer> getItems()
	{
		return items;
	}

	public void setItems(List<Integer> items)
	{
		this.items = items;
	}

	public String getSkill()
	{
		return skill;
	}

	public void setSkill(String skill)
	{
		this.skill = skill;
	}

	public LogObjectiveType getType()
	{
		return type;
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

	public String getCategory()
	{
		return category;
	}

	public String getPage()
	{
		return page;
	}

	public int getRequired()
	{
		return required;
	}

	public int getStartCount()
	{
		return startCount;
	}

	public long getAssignedAt()
	{
		return assignedAt;
	}

	public long getLinkedTo()
	{
		return linkedTo;
	}

	public void setLinkedTo(long linkedTo)
	{
		this.linkedTo = linkedTo;
	}

	public int getBackupStartXp()
	{
		return backupStartXp;
	}

	public int getBackupTargetXp()
	{
		return backupTargetXp;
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
