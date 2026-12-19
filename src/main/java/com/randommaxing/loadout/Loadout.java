package com.randommaxing.loadout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A saved set of items for a skill, run or bonus. */
@Data
@NoArgsConstructor
public class Loadout
{
	public static final int MAX_NAME = 24;
	/** Spots an item can be put in; more than any bank has. */
	static final int MAX_SPOTS = 1600;

	/** Never changes, whatever the loadout is called. */
	private String id;
	private String name;
	private List<LoadoutItem> items = new ArrayList<>();
	/** What it is for: see {@link LoadoutLinks}. */
	private List<String> links = new ArrayList<>();
	/** Shown alone when several loadouts are for the same thing. */
	private boolean preferred;
	private boolean disabled;

	public Loadout(String name)
	{
		this.id = UUID.randomUUID().toString();
		this.name = cleanName(name);
	}

	/** Trimmed, single-spaced, without markup, at most {@link #MAX_NAME} long. */
	public static String cleanName(String name)
	{
		String n = name == null ? "" : name.replaceAll("[<>|]", "").replaceAll("\\s+", " ").trim();
		n = n.length() > MAX_NAME ? n.substring(0, MAX_NAME).trim() : n;
		return n.isEmpty() ? "Loadout" : n;
	}

	public LoadoutItem find(int itemId)
	{
		for (LoadoutItem i : items)
		{
			if (i.getId() == itemId)
			{
				return i;
			}
		}
		return null;
	}

	/** Adds an item, or changes the amount if it's already in. */
	public void put(int itemId, String itemName, int quantity)
	{
		LoadoutItem i = find(itemId);
		if (i == null)
		{
			boolean placed = isPlaced();
			items.add(new LoadoutItem(itemId, itemName, quantity));
			if (placed)
			{
				// Stays in the spot it lands in, whatever is taken out later.
				pin();
			}
		}
		else
		{
			i.setQuantity(Math.max(0, quantity));
		}
	}

	public boolean remove(int itemId)
	{
		return items.removeIf(i -> i.getId() == itemId);
	}

	/**
	 * The items by spot, null = empty. Items the player placed keep their spot; the others, and any whose spot
	 * is taken, go in the first free ones. Leaves out items that aren't wanted.
	 */
	List<LoadoutItem> arrange(Predicate<LoadoutItem> wanted)
	{
		List<LoadoutItem> cells = new ArrayList<>();
		List<LoadoutItem> rest = new ArrayList<>();
		for (LoadoutItem i : items)
		{
			if (!wanted.test(i))
			{
				continue;
			}
			int spot = i.getSpot();
			if (spot < 0 || spot >= MAX_SPOTS || (spot < cells.size() && cells.get(spot) != null))
			{
				rest.add(i);
				continue;
			}
			grow(cells, spot);
			cells.set(spot, i);
		}
		for (LoadoutItem i : items)
		{
			if (i.getAlso() == null || (!cells.contains(i) && !rest.contains(i)))
			{
				continue;
			}
			for (Integer spot : i.getAlso())
			{
				if (spot != null && spot >= 0 && spot < MAX_SPOTS && (spot >= cells.size() || cells.get(spot) == null))
				{
					grow(cells, spot);
					cells.set(spot, i);
				}
			}
		}
		for (LoadoutItem i : rest)
		{
			int free = cells.indexOf(null);
			if (free < 0)
			{
				cells.add(i);
			}
			else
			{
				cells.set(free, i);
			}
		}
		return cells;
	}

	private static void grow(List<LoadoutItem> cells, int spot)
	{
		while (cells.size() <= spot)
		{
			cells.add(null);
		}
	}

	/** True once the player has put an item somewhere. */
	public boolean isPlaced()
	{
		return items.stream().anyMatch(i -> i.getSpot() >= 0);
	}

	/** Fixes every item to the spot it shows in now, and lists them in that order. */
	public void pin()
	{
		pin(arrange(i -> true));
	}

	private void pin(List<LoadoutItem> cells)
	{
		Map<Integer, List<Integer>> spots = new HashMap<>();
		for (int n = 0; n < cells.size(); n++)
		{
			if (cells.get(n) != null)
			{
				spots.computeIfAbsent(cells.get(n).getId(), id -> new ArrayList<>()).add(n);
			}
		}
		for (LoadoutItem i : items)
		{
			List<Integer> at = spots.get(i.getId());
			if (at != null)
			{
				i.setSpot(at.get(0));
				i.setAlso(at.size() == 1 ? null : new ArrayList<>(at.subList(1, at.size())));
			}
		}
		items.sort(Comparator.comparingInt(LoadoutItem::getSpot));
	}

	/**
	 * Puts an item in a spot, empty or not. Like the bank's own two modes, an item already there either swaps
	 * places with it, or moves over along with its neighbours up to the first gap.
	 */
	public void moveTo(int itemId, int spot, boolean insert)
	{
		moveTo(itemId, -1, spot, insert, i -> true);
	}

	/** The same for the one in a certain spot, going by how the box looks with only the wanted items. */
	void moveTo(int itemId, int fromSpot, int spot, boolean insert, Predicate<LoadoutItem> wanted)
	{
		List<LoadoutItem> cells = arrange(wanted);
		LoadoutItem moved = find(itemId);
		int from = fromSpot >= 0 && fromSpot < cells.size() && cells.get(fromSpot) == moved ? fromSpot : cells.indexOf(moved);
		if (moved == null || from < 0 || spot < 0 || spot >= MAX_SPOTS || from == spot)
		{
			return;
		}
		grow(cells, spot);
		if (insert)
		{
			cells.set(from, null);
			int step = from < spot ? -1 : 1;
			int gap = spot;
			while (cells.get(gap) != null)
			{
				gap += step;
			}
			for (; gap != spot; gap -= step)
			{
				cells.set(gap, cells.get(gap - step));
			}
		}
		else
		{
			cells.set(from, cells.get(spot));
		}
		cells.set(spot, moved);
		pin(cells);
	}

	/** Shows an item once more, in the first free spot after this one. The amount to bring stays the same. */
	public void duplicate(int itemId, int spot)
	{
		List<LoadoutItem> cells = arrange(i -> true);
		LoadoutItem i = find(itemId);
		int to = Math.max(0, spot);
		while (to < cells.size() && cells.get(to) != null)
		{
			to++;
		}
		if (i != null && to < MAX_SPOTS)
		{
			grow(cells, to);
			cells.set(to, i);
			pin(cells);
		}
	}

	/**
	 * Takes out the one in a spot. With the same item in other spots too, those stay, and the amount goes down by
	 * one unless there were more spots than that.
	 */
	public void removeAt(int itemId, int spot)
	{
		List<LoadoutItem> cells = arrange(i -> true);
		LoadoutItem i = find(itemId);
		int shown = Collections.frequency(cells, i);
		if (i == null || spot < 0 || spot >= cells.size() || cells.get(spot) != i || shown < 2)
		{
			remove(itemId);
			return;
		}
		cells.set(spot, null);
		if (i.getQuantity() >= shown)
		{
			i.setQuantity(i.getQuantity() - 1);
		}
		pin(cells);
	}

	/**
	 * Adds imported items in their places. What's already in those places and isn't imported moves down below
	 * them, in the same arrangement; nothing is taken out. Amounts by item; one without keeps the one it has.
	 */
	void importAt(GearLayout layout, Map<Integer, Integer> amounts, IntFunction<String> names)
	{
		List<LoadoutItem> old = arrange(i -> true);
		Set<Integer> imported = new HashSet<>(layout.items.values());
		int below = (GearLayout.ROWS + 1) * LoadoutView.PER_ROW;
		List<LoadoutItem> cells = new ArrayList<>();
		grow(cells, Math.max(old.size(), below));
		for (int n = 0; n < old.size(); n++)
		{
			LoadoutItem i = old.get(n);
			if (i != null && !layout.covers(n) && (n < below || !imported.contains(i.getId())))
			{
				cells.set(n, i);
			}
		}
		for (int n = 0; n < old.size(); n++)
		{
			LoadoutItem i = old.get(n);
			if (i != null && layout.covers(n) && !imported.contains(i.getId()))
			{
				int to = n + below;
				while (to < cells.size() && cells.get(to) != null)
				{
					to++;
				}
				grow(cells, to);
				cells.set(to, i);
			}
		}
		layout.items.forEach((spot, item) ->
		{
			LoadoutItem i = find(item);
			if (i == null)
			{
				i = new LoadoutItem(item, names.apply(item), 0);
				items.add(i);
			}
			i.setQuantity(amounts.getOrDefault(item, i.getQuantity()));
			cells.set(spot, i);
		});
		pin(cells);
	}

	/** Swaps two items in the list, and their spots. */
	public void swap(int a, int b)
	{
		int spot = items.get(a).getSpot();
		items.get(a).setSpot(items.get(b).getSpot());
		items.get(b).setSpot(spot);
		Collections.swap(items, a, b);
	}

	/** Same id. */
	public Loadout copy()
	{
		Loadout l = new Loadout();
		l.id = id;
		l.name = name;
		l.items = new ArrayList<>();
		for (LoadoutItem i : items)
		{
			l.items.add(i.copy());
		}
		l.links = new ArrayList<>(links);
		l.preferred = preferred;
		l.disabled = disabled;
		return l;
	}
}
