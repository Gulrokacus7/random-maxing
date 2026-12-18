package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Which Collection Log objectives may be generated, and from where. */
public final class LogSettings
{
	public Set<LogObjectiveType> types = EnumSet.of(LogObjectiveType.NEW_ANY, LogObjectiveType.NEW_MULTI,
		LogObjectiveType.NEW_IN_CATEGORY, LogObjectiveType.NEW_SKILLING, LogObjectiveType.NEW_FROM_PAGE, LogObjectiveType.COMPLETE_PAGE);
	public Set<LogCategory> categories = EnumSet.allOf(LogCategory.class);
	/** Skilling pages follow this toggle instead of their tab's. */
	public boolean skilling = true;
	/** Lower-case page names never used for objectives. */
	public Set<String> excludedPages = new HashSet<>();
	public List<Integer> multiCounts = new ArrayList<>(java.util.Arrays.asList(3, 5));
	/** "Complete a collection" only for synced pages missing at most this many items. */
	public int completePageMaxMissing = 3;

	public static LogSettings defaults()
	{
		return new LogSettings();
	}

	public boolean eligible(LogPage page)
	{
		if (excludedPages.contains(LogStructure.key(page.getName())))
		{
			return false;
		}
		return page.isSkilling() ? skilling : categories.contains(page.getCategory());
	}

	/** Parses "Corporeal Beast, The Inferno" into lower-case names. */
	public static Set<String> parsePages(String text)
	{
		Set<String> out = new HashSet<>();
		if (text == null)
		{
			return out;
		}
		for (String part : text.split("[,;\\n]"))
		{
			if (!part.trim().isEmpty())
			{
				out.add(LogStructure.key(part));
			}
		}
		return out;
	}

	/** Parses "3, 5" into counts of at least 2; falls back to 3 and 5. */
	public static List<Integer> parseCounts(String text)
	{
		List<Integer> out = new ArrayList<>();
		if (text != null)
		{
			for (String part : text.split("[,;\\s]+"))
			{
				try
				{
					int v = Integer.parseInt(part.trim());
					if (v >= 2 && v <= 100 && !out.contains(v))
					{
						out.add(v);
					}
				}
				catch (NumberFormatException ignored)
				{
					// skip junk
				}
			}
		}
		if (out.isEmpty())
		{
			out.add(3);
			out.add(5);
		}
		Collections.sort(out);
		return out;
	}
}
