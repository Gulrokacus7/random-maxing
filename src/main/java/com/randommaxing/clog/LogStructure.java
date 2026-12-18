package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The Collection Log's structure (tabs, pages, items), read from the game cache at login so new
 * pages and items from OSRS updates are picked up automatically. Immutable once built.
 */
public final class LogStructure
{
	private final List<LogPage> pages;
	private final Map<Integer, String> names;
	private final Map<Integer, List<LogPage>> pagesByItem = new HashMap<>();
	private final Map<String, List<Integer>> itemsByName = new HashMap<>();
	private final Map<String, LogPage> pageByName = new HashMap<>();
	private final Set<Integer> unique = new LinkedHashSet<>();

	public LogStructure(List<LogPage> pages, Map<Integer, String> names)
	{
		this.pages = Collections.unmodifiableList(new ArrayList<>(pages));
		this.names = Collections.unmodifiableMap(new HashMap<>(names));
		for (LogPage p : pages)
		{
			pageByName.put(key(p.getName()), p);
			for (int id : p.getItems())
			{
				unique.add(id);
				pagesByItem.computeIfAbsent(id, k -> new ArrayList<>()).add(p);
			}
		}
		for (int id : unique)
		{
			String n = names.get(id);
			if (n != null)
			{
				List<Integer> ids = itemsByName.computeIfAbsent(key(n), k -> new ArrayList<>());
				ids.add(id);
			}
		}
	}

	static String key(String s)
	{
		return s.trim().toLowerCase(Locale.ROOT);
	}

	public List<LogPage> getPages()
	{
		return pages;
	}

	public List<LogPage> pages(LogCategory c)
	{
		List<LogPage> out = new ArrayList<>();
		for (LogPage p : pages)
		{
			if (p.getCategory() == c)
			{
				out.add(p);
			}
		}
		return out;
	}

	public LogPage page(String name)
	{
		return name == null ? null : pageByName.get(key(name));
	}

	public List<LogPage> pagesOf(int itemId)
	{
		return pagesByItem.getOrDefault(itemId, Collections.emptyList());
	}

	public boolean contains(int itemId)
	{
		return pagesByItem.containsKey(itemId);
	}

	public String name(int itemId)
	{
		String n = names.get(itemId);
		return n == null ? "Item " + itemId : n;
	}

	/** Log item ids with this exact name (case-insensitive), in log order. */
	public List<Integer> idsNamed(String name)
	{
		return itemsByName.getOrDefault(key(name), Collections.emptyList());
	}

	/** Number of unique items (an item on two pages, such as a pet, counts once). */
	public int uniqueItems()
	{
		return unique.size();
	}

	/** Unique items across every skilling page. */
	public Set<Integer> skillingItems()
	{
		Set<Integer> out = new LinkedHashSet<>();
		for (LogPage p : pages)
		{
			if (p.isSkilling())
			{
				out.addAll(p.getItems());
			}
		}
		return out;
	}
}
