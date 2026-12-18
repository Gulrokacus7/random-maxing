package com.randommaxing.clog;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * The skilling clogs, one row per clog (a clog shared by several skills or pages is listed once, with
 * all of them), plus mouseover text bundled as the resource {@code clog-hints.csv} (columns "Item ID"
 * and "Mouseover text") and shown when hovering that clog in the panel.
 */
public final class ClogSheet
{
	public static final String HINTS_RESOURCE = "/com/randommaxing/clog-hints.csv";

	private static final Map<Integer, String> HINTS = loadBundled();

	private ClogSheet()
	{
	}

	/** One clog and everywhere it counts. */
	public static final class Row
	{
		public final int id;
		public final String name;
		public final Set<String> skills = new LinkedHashSet<>();
		public final Set<String> collections = new LinkedHashSet<>();
		public final Set<String> pages = new LinkedHashSet<>();

		Row(int id, String name)
		{
			this.id = id;
			this.name = name;
		}
	}

	/** Every skilling clog, once each, in skill order. */
	public static List<Row> rows(LogStructure structure)
	{
		Map<Integer, Row> rows = new LinkedHashMap<>();
		LogState empty = new LogState();
		for (Skill s : Skill.values())
		{
			for (SkillCollections.Group g : SkillCollections.forSkill(s.name(), structure, empty))
			{
				for (int id : g.items)
				{
					Row r = rows.computeIfAbsent(id, k -> new Row(k, structure.name(k)));
					r.skills.add(s.getName());
					r.collections.add(g.title);
				}
			}
		}
		for (Row r : rows.values())
		{
			for (LogPage p : structure.pagesOf(r.id))
			{
				if (!r.collections.contains(p.getName()))
				{
					r.pages.add(p.getName());
				}
			}
		}
		return new ArrayList<>(rows.values());
	}

	public static String wikiUrl(int itemId)
	{
		return "https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + itemId;
	}

	/** Mouseover text by item id from the bundled CSV. Rows without text are skipped. */
	public static Map<Integer, String> parseHints(String csv)
	{
		Map<Integer, String> out = new HashMap<>();
		List<List<String>> table = parseCsv(csv.startsWith("﻿") ? csv.substring(1) : csv);
		if (table.isEmpty())
		{
			return out;
		}
		List<String> head = table.get(0);
		int idCol = -1;
		int textCol = -1;
		for (int i = 0; i < head.size(); i++)
		{
			String h = head.get(i).trim().toLowerCase(Locale.ROOT);
			if (h.equals("item id"))
			{
				idCol = i;
			}
			else if (h.contains("mouseover"))
			{
				textCol = i;
			}
		}
		if (idCol < 0 || textCol < 0)
		{
			return out;
		}
		for (List<String> row : table.subList(1, table.size()))
		{
			if (row.size() <= Math.max(idCol, textCol))
			{
				continue;
			}
			String text = row.get(textCol).trim();
			try
			{
				int id = Integer.parseInt(row.get(idCol).trim());
				if (!text.isEmpty())
				{
					out.put(id, text);
				}
			}
			catch (NumberFormatException e)
			{
				// Not a data row.
			}
		}
		return out;
	}

	static List<List<String>> parseCsv(String s)
	{
		List<List<String>> rows = new ArrayList<>();
		List<String> row = new ArrayList<>();
		StringBuilder cell = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < s.length(); i++)
		{
			char c = s.charAt(i);
			if (quoted)
			{
				if (c == '"' && i + 1 < s.length() && s.charAt(i + 1) == '"')
				{
					cell.append('"');
					i++;
				}
				else if (c == '"')
				{
					quoted = false;
				}
				else
				{
					cell.append(c);
				}
			}
			else if (c == '"')
			{
				quoted = true;
			}
			else if (c == ',')
			{
				row.add(cell.toString());
				cell.setLength(0);
			}
			else if (c == '\n' || c == '\r')
			{
				if (c == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n')
				{
					i++;
				}
				row.add(cell.toString());
				cell.setLength(0);
				rows.add(row);
				row = new ArrayList<>();
			}
			else
			{
				cell.append(c);
			}
		}
		if (cell.length() > 0 || !row.isEmpty())
		{
			row.add(cell.toString());
			rows.add(row);
		}
		return rows;
	}

	/** Your mouseover text for a clog, or null. */
	public static String hint(int itemId)
	{
		return HINTS.get(itemId);
	}

	public static Map<Integer, String> hints()
	{
		return Collections.unmodifiableMap(HINTS);
	}

	private static Map<Integer, String> loadBundled()
	{
		try (InputStream in = ClogSheet.class.getResourceAsStream(HINTS_RESOURCE))
		{
			if (in == null)
			{
				return new HashMap<>();
			}
			StringBuilder sb = new StringBuilder();
			try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
			{
				char[] buf = new char[8192];
				int n;
				while ((n = r.read(buf)) > 0)
				{
					sb.append(buf, 0, n);
				}
			}
			return parseHints(sb.toString());
		}
		catch (IOException e)
		{
			return new HashMap<>();
		}
	}
}
