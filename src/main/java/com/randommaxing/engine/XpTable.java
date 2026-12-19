package com.randommaxing.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Experience;

/**
 * XP per objective by skill level: the built-in one ({@link XpScaling}'s numbers) or the player's own.
 * Levels 99-126 are virtual levels, for skills already at 99. Kept and shared as plain text, one line
 * per level range: {@code 10-19: 500-3000}.
 */
public final class XpTable
{
	public static final int LAST_LEVEL = 126;

	private static final String AMOUNT = "(\\d[\\d,]*(?:\\.\\d+)?\\s*[kKmM]?)(?:\\s*[xX][pP])?";
	private static final Pattern AMOUNT_ONLY = Pattern.compile("\\s*" + AMOUNT + "\\s*");
	private static final Pattern LINE = Pattern.compile(
		"\\D*?(\\d{1,3})(?:\\s*(?:-|\u2013|to)\\s*(\\d{1,3})|\\s*(\\+))?\\s*[:\\s]\\s*" + AMOUNT
			+ "(?:\\s*(?:-|\u2013|to)\\s*|\\s+)" + AMOUNT + "\\s*");

	/** One level range and its XP range. */
	public static final class Row
	{
		public final int from;
		public final int to;
		public final int min;
		public final int max;

		Row(int from, int to, int min, int max)
		{
			this.from = from;
			this.to = to;
			this.min = min;
			this.max = max;
		}
	}

	public static final XpTable DEFAULT = builtIn();

	private final List<Row> rows;

	private XpTable(List<Row> rows)
	{
		this.rows = rows;
	}

	private static XpTable builtIn()
	{
		List<Row> rows = new ArrayList<>();
		add(rows, XpScaling.START, XpScaling.MIN, XpScaling.MAX, Skills.MAX_LEVEL - 1);
		add(rows, XpScaling.POST_START, XpScaling.POST_MIN, XpScaling.POST_MAX, LAST_LEVEL);
		return new XpTable(rows);
	}

	private static void add(List<Row> rows, int[] start, int[] min, int[] max, int last)
	{
		for (int i = 0; i < start.length; i++)
		{
			rows.add(new Row(start[i], i + 1 < start.length ? start[i + 1] - 1 : last, min[i], max[i]));
		}
	}

	public List<Row> getRows()
	{
		return new ArrayList<>(rows);
	}

	/** The range for a skill with {@code xp}: by real level below 99, by virtual level from 99 on. */
	XpScaling.Range rangeFor(int xp)
	{
		int level = xp >= Skills.MAX_XP ? Experience.getLevelForXp(Math.min(xp, Skills.XP_CAP)) : Skills.level(xp);
		Row r = rows.get(0);
		for (Row next : rows)
		{
			if (level >= next.from)
			{
				r = next;
			}
		}
		return new XpScaling.Range(r.min, r.max);
	}

	/** The saved table; the built-in one when nothing (or something unreadable) is saved. */
	public static XpTable saved(String text)
	{
		if (text == null || text.trim().isEmpty())
		{
			return DEFAULT;
		}
		try
		{
			return parse(text);
		}
		catch (IllegalArgumentException e)
		{
			return DEFAULT;
		}
	}

	/**
	 * Reads a table from text (also rows copied from a spreadsheet).
	 *
	 * @throws IllegalArgumentException with a message for the player
	 */
	public static XpTable parse(String text)
	{
		List<Row> rows = new ArrayList<>();
		int next = 1;
		for (String line : (text == null ? "" : text).split("[\\r\\n]+"))
		{
			if (!line.matches(".*\\d.*"))
			{
				continue; // blank or a heading
			}
			Matcher m = LINE.matcher(line);
			if (!m.matches())
			{
				throw new IllegalArgumentException("Can't read this line: " + shorten(line));
			}
			int from = Integer.parseInt(m.group(1));
			int to = m.group(2) != null ? Integer.parseInt(m.group(2)) : m.group(3) != null ? LAST_LEVEL : from;
			String levels = from == to ? "Level " + from : "Levels " + from + "-" + to;
			if (to < from || to > LAST_LEVEL)
			{
				throw new IllegalArgumentException(levels + ": levels go from 1 to " + LAST_LEVEL + ".");
			}
			if (from != next)
			{
				throw new IllegalArgumentException(from > next
					? "Nothing set for level " + next + (from - 1 > next ? " to " + (from - 1) : "") + "."
					: "Level " + from + " is in there twice, or out of order.");
			}
			int min = amount(m.group(4));
			int max = amount(m.group(5));
			if (min < 1 || max > Skills.XP_CAP)
			{
				throw new IllegalArgumentException(levels + ": XP must be between 1 and 200M.");
			}
			if (min > max)
			{
				throw new IllegalArgumentException(levels + ": the minimum is above the maximum.");
			}
			rows.add(new Row(from, to, min, max));
			next = to + 1;
		}
		if (rows.isEmpty())
		{
			throw new IllegalArgumentException("No XP table found in that text.");
		}
		if (next <= LAST_LEVEL)
		{
			throw new IllegalArgumentException("Nothing set for level " + next + (next < LAST_LEVEL ? " to " + LAST_LEVEL : "") + ".");
		}
		return new XpTable(rows);
	}

	private static String shorten(String line)
	{
		String s = line.trim();
		return s.length() > 40 ? s.substring(0, 40) + "..." : s;
	}

	/** "1500", "1,500", "1.5k" or "2m" as a number; -1 when it isn't one. */
	public static int amount(String text)
	{
		Matcher m = AMOUNT_ONLY.matcher(text == null ? "" : text);
		if (!m.matches())
		{
			return -1;
		}
		String s = m.group(1).replace(",", "").trim().toLowerCase();
		double unit = s.endsWith("k") ? 1_000 : s.endsWith("m") ? 1_000_000 : 1;
		double v = Double.parseDouble(unit > 1 ? s.substring(0, s.length() - 1).trim() : s) * unit;
		return (int) Math.min(Integer.MAX_VALUE, Math.round(v));
	}

	/** The table as text: saved, copied and read back by {@link #parse}. */
	public String format()
	{
		StringBuilder sb = new StringBuilder();
		for (Row r : rows)
		{
			sb.append(sb.length() > 0 ? "\n" : "").append(r.from).append('-').append(r.to).append(": ")
				.append(r.min).append('-').append(r.max);
		}
		return sb.toString();
	}
}
