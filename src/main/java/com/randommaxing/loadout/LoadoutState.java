package com.randommaxing.loadout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Every loadout of one account, in display order. */
public class LoadoutState
{
	public static final int VERSION = 1;

	private int version = VERSION;
	private List<Loadout> loadouts = new ArrayList<>();

	public List<Loadout> getLoadouts()
	{
		return loadouts;
	}

	public Loadout find(String id)
	{
		for (Loadout l : loadouts)
		{
			if (l.getId().equals(id))
			{
				return l;
			}
		}
		return null;
	}

	/** What setup shows for a skill or bonus: its preferred loadout, else its first; null if it has none. */
	public Loadout box(String link)
	{
		Loadout first = null;
		for (Loadout l : loadouts)
		{
			if (l.getLinks().contains(link))
			{
				if (l.isPreferred())
				{
					return l;
				}
				first = first == null ? l : first;
			}
		}
		return first;
	}

	/** The same, made if there is none yet. */
	public Loadout makeBox(String link)
	{
		Loadout l = box(link);
		if (l == null)
		{
			l = create(LoadoutLinks.describe(link));
			l.getLinks().add(link);
		}
		return l;
	}

	public Loadout create(String name)
	{
		Loadout l = new Loadout(name);
		loadouts.add(l);
		return l;
	}

	/** A copy right after the original. It starts without links, so it doesn't compete with the original. */
	public Loadout duplicate(String id)
	{
		Loadout from = find(id);
		if (from == null)
		{
			return null;
		}
		Loadout l = from.copy();
		l.setId(UUID.randomUUID().toString());
		String base = from.getName();
		l.setName(Loadout.cleanName((base.length() > Loadout.MAX_NAME - 5 ? base.substring(0, Loadout.MAX_NAME - 5) : base) + " copy"));
		l.getLinks().clear();
		l.setPreferred(false);
		loadouts.add(loadouts.indexOf(from) + 1, l);
		return l;
	}

	public boolean delete(String id)
	{
		return loadouts.removeIf(l -> l.getId().equals(id));
	}

	/** Moves a loadout by some places (negative = earlier). */
	public boolean move(String id, int by)
	{
		Loadout l = find(id);
		int from = loadouts.indexOf(l);
		int to = from + by;
		if (l == null || by == 0 || to < 0 || to >= loadouts.size())
		{
			return false;
		}
		loadouts.remove(from);
		loadouts.add(to, l);
		return true;
	}

	/** Stores an edited copy over the loadout with the same id; false if it has been deleted since. */
	public boolean replace(Loadout edited)
	{
		Loadout old = find(edited.getId());
		if (old == null)
		{
			return false;
		}
		loadouts.set(loadouts.indexOf(old), edited.copy());
		repair();
		return true;
	}

	/** Fixes whatever an old, hand-edited or damaged save may be missing. */
	public void repair()
	{
		version = VERSION;
		if (loadouts == null)
		{
			loadouts = new ArrayList<>();
		}
		loadouts.removeIf(Objects::isNull);
		Set<String> ids = new HashSet<>();
		for (Loadout l : loadouts)
		{
			if (l.getId() == null || l.getId().isEmpty() || !ids.add(l.getId()))
			{
				l.setId(UUID.randomUUID().toString());
				ids.add(l.getId());
			}
			l.setName(Loadout.cleanName(l.getName()));
			if (l.getItems() == null)
			{
				l.setItems(new ArrayList<>());
			}
			Set<Integer> seen = new HashSet<>();
			l.getItems().removeIf(i -> i == null || i.getId() <= 0 || !seen.add(i.getId()));
			for (LoadoutItem i : l.getItems())
			{
				i.setQuantity(Math.max(0, i.getQuantity()));
				if (i.getName() == null)
				{
					i.setName("Item " + i.getId());
				}
			}
			if (l.getLinks() == null)
			{
				l.setLinks(new ArrayList<>());
			}
			l.getLinks().removeIf(Objects::isNull);
		}
	}
}
