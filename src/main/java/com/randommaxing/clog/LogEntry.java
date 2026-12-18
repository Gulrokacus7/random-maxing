package com.randommaxing.clog;

/** A collection log item event: a confirmed new entry, or an item seen but not yet confirmed. */
public final class LogEntry
{
	/** Confirmed by the game's "New item added to your collection log" message or popup. */
	public static final String NEW = "NEW";
	/** Confirmed new when a page that was already synced showed it as obtained. */
	public static final String SYNC_NEW = "SYNC_NEW";
	/** Picked up an item that's in the log but isn't confirmed as logged (unverified). */
	public static final String SEEN = "SEEN";

	private int itemId;
	private String name;
	private String page;
	private String category;
	private long at;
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

	public int getItemId()
	{
		return itemId;
	}

	public String getName()
	{
		return name;
	}

	public String getPage()
	{
		return page;
	}

	public String getCategory()
	{
		return category;
	}

	public long getAt()
	{
		return at;
	}

	public String getSource()
	{
		return source;
	}
}
