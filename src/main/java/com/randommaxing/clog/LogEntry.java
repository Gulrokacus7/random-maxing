package com.randommaxing.clog;

import lombok.Getter;

/** A collection log item event: a confirmed new entry, or an item seen but not yet confirmed. */
public final class LogEntry
{
	/** Confirmed by the game's "New item added to your collection log" message or popup. */
	public static final String NEW = "NEW";
	/** Confirmed new when a page that was already synced showed it as obtained. */
	public static final String SYNC_NEW = "SYNC_NEW";
	/** Picked up an item that's in the log but isn't confirmed as logged (unverified). */
	public static final String SEEN = "SEEN";

	@Getter
	private int itemId;
	@Getter
	private String name;
	@Getter
	private String page;
	@Getter
	private String category;
	@Getter
	private long at;
	@Getter
	private String source;

	public LogEntry()
	{
	}

	public LogEntry(int itemId, String name, String page, String category, long at, String source)
	{
		this.itemId = itemId;
		this.name = name;
		this.page = page;
		this.category = category;
		this.at = at;
		this.source = source;
	}
}
