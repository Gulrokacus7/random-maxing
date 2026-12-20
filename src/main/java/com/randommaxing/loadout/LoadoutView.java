package com.randommaxing.loadout;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/** What the bank shows: the items for the objective, then for each bonus a line and its items. */
final class LoadoutView
{
	static final int PER_ROW = 8;

	final List<LoadoutItem> main;
	/** All the bonus items, also ones that are above the line too, so each part is complete. */
	final List<LoadoutItem> bonus;
	/** The same items by spot, null = empty. */
	private final List<LoadoutItem> mainCells = new ArrayList<>();
	private final List<Section> sections = new ArrayList<>();

	/** One bonus: the line above it and its items. */
	static final class Section
	{
		/** Its place in the list of bonuses the view was made from. */
		final int index;
		/** The row its line goes in. */
		final int line;
		private final List<LoadoutItem> cells = new ArrayList<>();

		boolean isEmpty()
		{
			return cells.isEmpty();
		}

		private Section(int index, int line)
		{
			this.index = index;
			this.line = line;
		}

		/** The first spot under its line. */
		int start()
		{
			return (line + 1) * PER_ROW;
		}
	}

	private final List<Part> parts = new ArrayList<>();

	/** Where one loadout's items are in the view. */
	private static final class Part
	{
		private Loadout loadout;
		private int start;
		/** Its items that show here, and not with an earlier loadout. */
		private final Set<Integer> items = new HashSet<>();
	}

	private LoadoutView(Collection<Loadout> main, List<? extends Collection<Loadout>> bonuses)
	{
		Map<Integer, LoadoutItem> had = new HashMap<>();
		main.forEach(l -> add(mainCells, 0, l, had));
		int row = rows(mainCells);
		for (int i = 0; i < bonuses.size(); i++)
		{
			if (bonuses.get(i) == null)
			{
				continue;
			}
			Section s = new Section(i, row);
			Map<Integer, LoadoutItem> hadBonus = new HashMap<>();
			bonuses.get(i).forEach(l -> add(s.cells, s.start(), l, hadBonus));
			sections.add(s);
			row += 1 + rows(s.cells);
		}
		this.main = items(mainCells);
		this.bonus = sections.stream().flatMap(s -> items(s.cells).stream()).collect(Collectors.toList());
	}

	static LoadoutView of(Collection<Loadout> main, Collection<Loadout> bonus)
	{
		return new LoadoutView(main, bonus.isEmpty() ? Collections.emptyList() : Collections.singletonList(bonus));
	}

	/** With several bonuses under each other. One without items still gets its line; a null one is left out. */
	static LoadoutView ofAll(Collection<Loadout> main, List<? extends Collection<Loadout>> bonuses)
	{
		return new LoadoutView(main, bonuses);
	}

	List<Section> sections()
	{
		return sections;
	}

	/** The items of the part of the view a spot is in. */
	List<LoadoutItem> itemsAt(int spot)
	{
		List<LoadoutItem> cells = mainCells;
		for (Section s : sections)
		{
			cells = spot >= s.start() ? s.cells : cells;
		}
		return items(cells);
	}

	private static List<LoadoutItem> items(List<LoadoutItem> cells)
	{
		return cells.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
	}

	/** Adds a loadout the way it's arranged, from a new row. An item in two loadouts on the same side of the line shows once, with the larger amount. */
	private void add(List<LoadoutItem> cells, int below, Loadout l, Map<Integer, LoadoutItem> had)
	{
		List<LoadoutItem> more = l.arrange(i ->
		{
			LoadoutItem same = had.get(i.getId());
			if (same != null)
			{
				same.setQuantity(Math.max(same.getQuantity(), i.getQuantity()));
				same.setExact(same.isExact() || i.isExact());
			}
			return same == null;
		});
		if (more.isEmpty())
		{
			return;
		}
		while (cells.size() % PER_ROW != 0)
		{
			cells.add(null);
		}
		Part part = new Part();
		part.loadout = l;
		part.start = below + cells.size();
		parts.add(part);
		for (LoadoutItem i : more)
		{
			// The same one again for an item in several spots.
			cells.add(i == null ? null : had.computeIfAbsent(i.getId(), id -> i.copy()));
			if (i != null)
			{
				part.items.add(i.getId());
			}
		}
	}

	/**
	 * Moves an item from one spot of the view to another, in the loadout it's from. Items stay with their own loadout: a spot
	 * among another one's items changes nothing. Returns whether it was a spot it can go in.
	 */
	boolean move(int itemId, int from, int spot, boolean insert)
	{
		for (int n = 0; n < parts.size(); n++)
		{
			Part p = parts.get(n);
			int end = n + 1 < parts.size() ? parts.get(n + 1).start : Integer.MAX_VALUE;
			if (p.items.contains(itemId) && (from < 0 || (from >= p.start && from < end)))
			{
				if (spot < p.start || spot >= end)
				{
					return false;
				}
				p.loadout.moveTo(itemId, from - p.start, spot - p.start, insert, i -> p.items.contains(i.getId()));
				return true;
			}
		}
		return false;
	}

	private static int rows(List<LoadoutItem> cells)
	{
		return (cells.size() + PER_ROW - 1) / PER_ROW;
	}

	boolean isEmpty()
	{
		return main.isEmpty() && bonus.isEmpty();
	}

	/** The row the first line goes in, or -1 when there are no bonus items. */
	int lineRow()
	{
		return bonus.isEmpty() ? -1 : rows(mainCells);
	}

	/** The first spot under the first line. */
	int bonusStart()
	{
		return bonus.isEmpty() ? Integer.MAX_VALUE : (lineRow() + 1) * PER_ROW;
	}

	/**
	 * The bank item for each spot, left to right and top to bottom; -1 = empty. A bank item that stands for two
	 * doses of the same potion is only placed for the first on each side of the line.
	 */
	List<Integer> spots(ToIntFunction<LoadoutItem> bankItem)
	{
		List<Integer> out = new ArrayList<>();
		Map<Integer, LoadoutItem> placed = new HashMap<>();
		mainCells.forEach(i -> place(out, placed, i, bankItem));
		for (Section s : sections)
		{
			while (out.size() < s.start())
			{
				out.add(-1);
			}
			Map<Integer, LoadoutItem> placedBonus = new HashMap<>();
			s.cells.forEach(i -> place(out, placedBonus, i, bankItem));
		}
		while (!out.isEmpty() && out.get(out.size() - 1) == -1)
		{
			out.remove(out.size() - 1);
		}
		return out;
	}

	private static void place(List<Integer> spots, Map<Integer, LoadoutItem> placed, LoadoutItem i, ToIntFunction<LoadoutItem> bankItem)
	{
		int item = i == null ? -1 : bankItem.applyAsInt(i);
		spots.add(item > 0 && placed.computeIfAbsent(item, n -> i) == i ? item : -1);
	}
}
