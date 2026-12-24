package com.randommaxing.clog;

import java.util.*;
import lombok.Getter;
import lombok.Setter;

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
	@Setter
	private LogCounts counts;
	/** Overall count when tracking began (-1 = not yet known). */
	@Getter
	@Setter
	private int journeyStartCount = -1;
	@Getter
	@Setter
	private long startedAt;
	/** The game's completed-page flags have been read at least once. */
	@Getter
	@Setter
	private boolean flagsRead;
	/** A single log search listed at least the game's total: every unrecorded item is missing. */
	@Getter
	@Setter
	private boolean wholeLogSeen;

	@Getter
	@Setter
	private LogObjective current;
	/** Combined mode: the current main objective is the Collection Log one. */
	@Getter
	@Setter
	private boolean primary;
	/** Challenge mode: the skill objective (by assignedAt) whose log part is done. */
	@Getter
	@Setter
	private long linkedDoneFor;
	private List<CompletedLogObjective> history;
	@Getter
	@Setter
	private int completedObjectives;
	@Getter
	@Setter
	private int entriesViaObjectives;
	@Getter
	@Setter
	private int rerolls;
	/** Your own choices from the right-click menu: clogs you made optional, and ones you made required. */
	private Set<Integer> markedOptional;
	private Set<Integer> markedRequired;

	public Set<Integer> getMarkedOptional()
	{
		if (markedOptional == null)
		{
			markedOptional = new HashSet<>();
		}
		return markedOptional;
	}

	public Set<Integer> getMarkedRequired()
	{
		if (markedRequired == null)
		{
			markedRequired = new HashSet<>();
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

	/** Entries the game has counted since tracking began. */
	public int getNewThisJourney()
	{
		return journeyStartCount < 0 ? 0 : Math.max(0, getCounts().getTotal() - journeyStartCount);
	}

	public List<CompletedLogObjective> getHistory()
	{
		if (history == null)
		{
			history = new ArrayList<>();
		}
		return history;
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
