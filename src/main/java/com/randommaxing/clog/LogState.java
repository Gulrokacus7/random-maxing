package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Collection Log progress for one account, saved separately from skill progress so the two
 * never interfere. All getters are null-safe so partial or older saves load.
 */
public final class LogState
{
	public static final int RECENT_LIMIT = 50;
	public static final int SEEN_LIMIT = 20;
	public static final int HISTORY_LIMIT = 100;

	/** Confirmed items: item id -> when confirmed new (0 = already had it when first synced). */
	private Map<Integer, Long> obtained;
	/** Pages whose every item the game has reported at least once: page name -> when. */
	private Map<String, Long> syncedPages;
	private List<LogEntry> recent;
	/** Items picked up that are in the log but aren't confirmed as logged. */
	private List<LogEntry> seen;
	/** Last counts the game reported. */
	private LogCounts counts;
	/** Overall count when tracking began (-1 = not yet known). */
	private int journeyStartCount = -1;
	private long startedAt;
	/** The game's completed-page flags have been read at least once. */
	private boolean flagsRead;
	/** A single log search listed at least the game's total: every unrecorded item is missing. */
	private boolean wholeLogSeen;

	private LogObjective current;
	/** Combined mode: the current main objective is the Collection Log one. */
	private boolean primary;
	/** Challenge mode: the skill objective (by assignedAt) whose log part is done. */
	private long linkedDoneFor;
	private List<CompletedLogObjective> history;
	private int completedObjectives;
	private int entriesViaObjectives;
	private int rerolls;
	/** Your own choices from the right-click menu: clogs you made optional, and ones you made required. */
	private java.util.Set<Integer> markedOptional;
	private java.util.Set<Integer> markedRequired;

	public java.util.Set<Integer> getMarkedOptional()
	{
		if (markedOptional == null)
		{
			markedOptional = new java.util.HashSet<>();
		}
		return markedOptional;
	}

	public java.util.Set<Integer> getMarkedRequired()
	{
		if (markedRequired == null)
		{
			markedRequired = new java.util.HashSet<>();
		}
		return markedRequired;
	}

	public Map<Integer, Long> getObtained()
	{
		if (obtained == null)
		{
			obtained = new HashMap<>();
		}
		return obtained;
	}

	public boolean has(int itemId)
	{
		return getObtained().containsKey(itemId);
	}

	public Map<String, Long> getSyncedPages()
	{
		if (syncedPages == null)
		{
			syncedPages = new HashMap<>();
		}
		return syncedPages;
	}

	public List<LogEntry> getRecent()
	{
		if (recent == null)
		{
			recent = new ArrayList<>();
		}
		return recent;
	}

	public List<LogEntry> getSeen()
	{
		if (seen == null)
		{
			seen = new ArrayList<>();
		}
		return seen;
	}

	public LogCounts getCounts()
	{
		if (counts == null)
		{
			counts = new LogCounts();
		}
		return counts;
	}

	public void setCounts(LogCounts counts)
	{
		this.counts = counts;
	}

	public int getJourneyStartCount()
	{
		return journeyStartCount;
	}

	public void setJourneyStartCount(int journeyStartCount)
	{
		this.journeyStartCount = journeyStartCount;
	}

	/** Entries the game has counted since tracking began. */
	public int getNewThisJourney()
	{
		return journeyStartCount < 0 ? 0 : Math.max(0, getCounts().getTotal() - journeyStartCount);
	}

	public boolean isFlagsRead()
	{
		return flagsRead;
	}

	public boolean isWholeLogSeen()
	{
		return wholeLogSeen;
	}

	public void setWholeLogSeen(boolean wholeLogSeen)
	{
		this.wholeLogSeen = wholeLogSeen;
	}

	public void setFlagsRead(boolean flagsRead)
	{
		this.flagsRead = flagsRead;
	}

	public long getStartedAt()
	{
		return startedAt;
	}

	public void setStartedAt(long startedAt)
	{
		this.startedAt = startedAt;
	}

	public LogObjective getCurrent()
	{
		return current;
	}

	public void setCurrent(LogObjective current)
	{
		this.current = current;
	}

	public boolean isPrimary()
	{
		return primary;
	}

	public void setPrimary(boolean primary)
	{
		this.primary = primary;
	}

	public long getLinkedDoneFor()
	{
		return linkedDoneFor;
	}

	public void setLinkedDoneFor(long linkedDoneFor)
	{
		this.linkedDoneFor = linkedDoneFor;
	}

	public List<CompletedLogObjective> getHistory()
	{
		if (history == null)
		{
			history = new ArrayList<>();
		}
		return history;
	}

	public int getCompletedObjectives()
	{
		return completedObjectives;
	}

	public void setCompletedObjectives(int completedObjectives)
	{
		this.completedObjectives = completedObjectives;
	}

	public int getEntriesViaObjectives()
	{
		return entriesViaObjectives;
	}

	public void setEntriesViaObjectives(int entriesViaObjectives)
	{
		this.entriesViaObjectives = entriesViaObjectives;
	}

	public int getRerolls()
	{
		return rerolls;
	}

	public void setRerolls(int rerolls)
	{
		this.rerolls = rerolls;
	}

	static <T> void addCapped(List<T> list, T item, int limit)
	{
		list.add(item);
		while (list.size() > limit)
		{
			list.remove(0);
		}
	}
}
