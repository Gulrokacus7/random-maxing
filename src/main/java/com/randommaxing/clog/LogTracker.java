package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns game events into Collection Log records. Pure logic (no RuneLite calls) so every rule is
 * unit-tested.
 *
 * <p>Rules:
 * <ul>
 * <li>An item is <b>confirmed</b> only by the game: its new-entry message/popup, or the log
 *     interface showing it as obtained. Picking an item up never confirms it.</li>
 * <li>An item found while syncing a page is <b>new</b> only if that page was already synced
 *     (so its earlier state was known). Otherwise it's an existing entry with no date.</li>
 * <li>Entries are never removed: OSRS log entries can't be lost.</li>
 * </ul>
 */
public final class LogTracker
{
	/** Most that recorded items may exceed the game's total (2% of it, items listed twice in the log). */
	static final int OVER_TOTAL_SLACK = 12;

	public static final String CHAT_PREFIX = "New item added to your collection log:";
	public static final String POPUP_TITLE = "Collection log";
	public static final String POPUP_PREFIX = "New item:";

	private LogTracker()
	{
	}

	/** Extracts the item name from the game's chat message, or null if it isn't one. Tags already removed. */
	public static String nameFromChat(String plainMessage)
	{
		if (plainMessage == null || !plainMessage.startsWith(CHAT_PREFIX))
		{
			return null;
		}
		String n = plainMessage.substring(CHAT_PREFIX.length()).trim();
		return n.isEmpty() ? null : n;
	}

	/** Extracts the item name from the popup's title and body (tags already removed), or null. */
	public static String nameFromPopup(String title, String plainBody)
	{
		if (title == null || plainBody == null || !POPUP_TITLE.equalsIgnoreCase(title.trim()))
		{
			return null;
		}
		String body = plainBody.trim();
		if (!body.startsWith(POPUP_PREFIX))
		{
			return null;
		}
		String n = body.substring(POPUP_PREFIX.length()).trim();
		return n.isEmpty() ? null : n;
	}

	/**
	 * Records a new entry the game announced by name. Returns the confirmed entry, or null if the
	 * name isn't a log item or it was already confirmed (the chat message and popup both fire).
	 */
	public static LogEntry confirmNew(LogState state, LogStructure structure, String itemName, long now)
	{
		List<Integer> ids = structure.idsNamed(itemName);
		for (int id : ids)
		{
			if (!state.has(id))
			{
				return record(state, structure, id, now, LogEntry.NEW);
			}
		}
		return null;
	}

	private static LogEntry record(LogState state, LogStructure structure, int id, long now, String source)
	{
		state.getObtained().put(id, now);
		state.getSeen().removeIf(e -> e.getItemId() == id);
		List<LogPage> pages = structure.pagesOf(id);
		LogPage page = pages.isEmpty() ? null : pages.get(0);
		LogEntry entry = new LogEntry(id, structure.name(id), page == null ? null : page.getName(),
			page == null ? null : page.getCategory().name(), now, source);
		LogState.addCapped(state.getRecent(), entry, LogState.RECENT_LIMIT);
		return entry;
	}

	/** Result of applying one burst of log-interface item reports. */
	public static final class SyncResult
	{
		public final List<LogEntry> newEntries;
		public final int existingAdded;
		public final int pagesSynced;
		public final boolean rejected;

		SyncResult(List<LogEntry> newEntries, int existingAdded, int pagesSynced, boolean rejected)
		{
			this.newEntries = newEntries;
			this.existingAdded = existingAdded;
			this.pagesSynced = pagesSynced;
			this.rejected = rejected;
		}
	}

	/**
	 * Applies the items the Collection Log interface drew (item id -> quantity; quantity above 0 means
	 * obtained). Rejected as a whole if it would leave more confirmed items than the game's own total,
	 * which means it wasn't this account's log.
	 */
	public static SyncResult applySync(LogState state, LogStructure structure, Map<Integer, Integer> reported, LogCounts counts, long now)
	{
		Set<Integer> toAdd = new HashSet<>();
		int owned = 0;
		for (Map.Entry<Integer, Integer> e : reported.entrySet())
		{
			int id = e.getKey();
			owned += e.getValue() != null && e.getValue() > 0 ? 1 : 0;
			if (e.getValue() != null && e.getValue() > 0 && structure.contains(id) && !state.has(id))
			{
				toAdd.add(id);
			}
		}
		// Far more than this account owns means it isn't this account's log. A few over is normal:
		// the log has a handful of items listed under two ids (e.g. bags) that the game counts once.
		if (counts != null && counts.isReady() && state.getObtained().size() + toAdd.size() > counts.getTotal() + Math.min(OVER_TOTAL_SLACK, counts.getTotal() / 50))
		{
			return new SyncResult(Collections.emptyList(), 0, 0, true);
		}

		// One draw that lists everything you own (the log's search) covers the whole log, even if a
		// few of its item ids don't match ours.
		if (counts != null && counts.isReady() && counts.getTotal() > 0 && owned >= counts.getTotal())
		{
			state.setWholeLogSeen(true);
		}
		List<LogEntry> fresh = new ArrayList<>();
		int existing = 0;
		for (int id : toAdd)
		{
			boolean pageKnown = false;
			for (LogPage p : structure.pagesOf(id))
			{
				pageKnown |= state.getSyncedPages().containsKey(p.getName());
			}
			if (pageKnown)
			{
				fresh.add(record(state, structure, id, now, LogEntry.SYNC_NEW));
			}
			else
			{
				state.getObtained().put(id, 0L);
				state.getSeen().removeIf(s -> s.getItemId() == id);
				existing++;
			}
		}

		int synced = 0;
		for (LogPage p : structure.getPages())
		{
			if (!p.getItems().isEmpty() && reported.keySet().containsAll(p.getItems()))
			{
				if (state.getSyncedPages().put(p.getName(), now) == null)
				{
					synced++;
				}
			}
		}
		return new SyncResult(fresh, existing, synced, false);
	}

	/**
	 * Notes log items that appeared in the inventory but aren't confirmed. They stay unverified
	 * until the game confirms them; plenty of log items are obtained many times.
	 */
	public static List<LogEntry> noteSeen(LogState state, LogStructure structure, Collection<Integer> gained, long now)
	{
		List<LogEntry> out = new ArrayList<>();
		for (int id : gained)
		{
			if (!structure.contains(id) || state.has(id))
			{
				continue;
			}
			boolean already = state.getSeen().stream().anyMatch(e -> e.getItemId() == id);
			if (already)
			{
				continue;
			}
			List<LogPage> pages = structure.pagesOf(id);
			LogEntry e = new LogEntry(id, structure.name(id), pages.get(0).getName(), pages.get(0).getCategory().name(), now, LogEntry.SEEN);
			LogState.addCapped(state.getSeen(), e, LogState.SEEN_LIMIT);
			out.add(e);
		}
		return out;
	}

	/** Stores the game's counts; the first real counts become the journey's starting point. */
	public static void updateCounts(LogState state, LogCounts counts)
	{
		if (counts == null || !counts.isReady())
		{
			return;
		}
		state.setCounts(counts.copy());
		if (state.getJourneyStartCount() < 0)
		{
			state.setJourneyStartCount(counts.getTotal());
		}
	}

	/**
	 * Applies the game's completed-page flags: every item on a completed page is obtained, so it's
	 * recorded (as an existing entry if it wasn't known) and the page counts as known. Returns how many
	 * items were added. Page names starting with the flag's name also match (special characters).
	 */
	public static int applyCompletedPages(LogState state, LogStructure structure, java.util.Set<String> completed, long now)
	{
		int added = 0;
		state.setFlagsRead(true);
		for (LogPage p : structure.getPages())
		{
			boolean done = completed.contains(p.getName());
			if (!done)
			{
				for (String c : completed)
				{
					done |= p.getName().startsWith(c) && c.length() >= 8;
				}
			}
			if (!done)
			{
				continue;
			}
			for (int id : p.getItems())
			{
				if (!state.has(id))
				{
					state.getObtained().put(id, 0L);
					state.getSeen().removeIf(s -> s.getItemId() == id);
					added++;
				}
			}
			state.getSyncedPages().putIfAbsent(p.getName(), now);
		}
		return added;
	}

	/** Confirmed items on a page. */
	public static int knownOnPage(LogState state, LogPage page)
	{
		int n = 0;
		for (int id : page.getItems())
		{
			n += state.has(id) ? 1 : 0;
		}
		return n;
	}

	public static boolean isSynced(LogState state, LogPage page)
	{
		return state.getSyncedPages().containsKey(page.getName()) || knowsWholeLog(state);
	}

	/**
	 * True once the recorded items cover the game's own total (e.g. after the log's search listed
	 * everything you own): then any item not recorded is missing, on every page.
	 */
	public static boolean knowsWholeLog(LogState state)
	{
		LogCounts c = state.getCounts();
		return state.isWholeLogSeen()
			|| c != null && c.isReady() && c.getTotal() > 0 && state.getObtained().size() >= c.getTotal();
	}
}
