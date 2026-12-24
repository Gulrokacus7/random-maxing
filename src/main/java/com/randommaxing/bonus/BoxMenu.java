package com.randommaxing.bonus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The boxes' Shift+right-click menu as plain data. Four kinds of entry, each a one-level submenu:
 * "Activity Alerts" and "XP Tracker" (hide that box, independently), one entry per bonus objective on show
 * (snooze, skip, complete, dismiss, so its name appears once), and "Manage".
 *
 * <p>The words mean one thing each: <b>Snooze</b> = remind me later; <b>Hide</b> = take a box off my
 * screen (nothing else changes); <b>Dismiss</b> = stop reminding me about this objective.
 */
public final class BoxMenu
{
	/** Which entry a group is: the bonus box ("Activity Alerts"), the XP box, one objective, or Manage. */
	public enum Box { XP, BONUS, BOTH, OBJECTIVE, MANAGE }
	public enum HideMode { NONE, TIMED, MANUAL, AREA }
	public enum Act { HIDE_FOR, HIDE, HIDE_AREA, SHOW, SNOOZE_HOUR, SKIP, COMPLETE, DISMISS_TASK, DISMISS_SESSION, DISABLE, UNSNOOZE_ALL, OPEN_SETTINGS }

	/** The one fixed hide length. */
	public static final int HIDE_MINUTES = 60;
	public static final String ALERTS = "Activity Alerts";
	public static final String XP_TRACKER = "XP Tracker";
	public static final String BOTH = "Both";
	public static final String MANAGE = "Manage";
	/** The entries that are always on a box's menu; objective entries are added per objective. */
	public static final String[] FIXED = {ALERTS, XP_TRACKER, BOTH, MANAGE};

	/** One box: on = the box exists (switched on in settings); hide = how it is hidden right now. */
	public static final class BoxState
	{
		public final boolean on;
		public final HideMode hide;
		/** Minutes left, used only when hide == TIMED. */
		public final long minutesLeft;

		public BoxState(boolean on, HideMode hide, long minutesLeft)
		{
			this.on = on;
			this.hide = hide == null ? HideMode.NONE : hide;
			this.minutesLeft = minutesLeft;
		}

		public static BoxState off()
		{
			return new BoxState(false, HideMode.NONE, 0);
		}

		public static BoxState shown()
		{
			return new BoxState(true, HideMode.NONE, 0);
		}

		public boolean hidden()
		{
			return on && hide != HideMode.NONE;
		}
	}

	/** A bonus objective on show: its id, a short name such as "Herb run", and what can be done with it. */
	public static final class OpenBonus
	{
		public final String id;
		public final String name;
		/** A farm or birdhouse run, contract or guild patches (as against a random challenge). */
		public final boolean timed;
		/** Its growth cycle is longer than an hour, so "Skip this time" differs from "Snooze 1 hour". */
		public final boolean longCycle;
		/** It has runs you can mark done by hand. */
		public final boolean completable;

		public OpenBonus(String id, String name, boolean timed, boolean longCycle, boolean completable)
		{
			this.id = id;
			this.name = name;
			this.timed = timed;
			this.longCycle = longCycle;
			this.completable = completable;
		}
	}

	public static final class Input
	{
		public BoxState xp = BoxState.off();
		/** The bonus part of the display (its own box, or its section inside the XP box). */
		public BoxState bonus = BoxState.off();
		/** Bonus objectives are switched on. */
		public boolean bonusesOn;
		public List<OpenBonus> open = new ArrayList<>();
		/** How many activities are snoozed right now. */
		public int snoozed;
	}

	public static final class Item
	{
		public final String label;
		public final Act act;
		/** For an objective's items: the bonus id; otherwise null. */
		public final String bonusId;

		public Item(String label, Act act, String bonusId)
		{
			this.label = label;
			this.act = act;
			this.bonusId = bonusId;
		}
	}

	public static final class Group
	{
		public final Box box;
		/** The menu entry's name: "Activity Alerts", "XP Tracker", "Manage" or the objective's name. */
		public final String title;
		/** Current state such as "hidden \u00b7 12m left", or null when there is nothing to say. */
		public final String state;
		public final List<Item> items;

		public Group(Box box, String title, String state, List<Item> items)
		{
			this.box = box;
			this.title = title;
			this.state = state;
			this.items = items == null ? Collections.<Item>emptyList() : items;
		}
	}

	private BoxMenu()
	{
	}

	public static List<Group> build(Input in)
	{
		List<Group> groups = new ArrayList<>();
		if (in == null)
		{
			return groups;
		}
		final BoxState xp = in.xp == null ? BoxState.off() : in.xp;
		final BoxState bonus = in.bonus == null ? BoxState.off() : in.bonus;

		if (bonus.on)
		{
			groups.add(new Group(Box.BONUS, ALERTS, hiddenText(bonus), hideItems(bonus, ALERTS)));
		}
		if (xp.on)
		{
			groups.add(new Group(Box.XP, XP_TRACKER, hiddenText(xp), hideItems(xp, XP_TRACKER)));
		}
		if (xp.on && bonus.on)
		{
			List<Item> items = new ArrayList<>();
			if (xp.hidden() || bonus.hidden())
			{
				items.add(new Item("Show both", Act.SHOW, null));
			}
			if (!xp.hidden() || !bonus.hidden())
			{
				items.add(new Item("Hide for 1 hour", Act.HIDE_FOR, null));
				items.add(new Item("Hide until next login", Act.HIDE, null));
				items.add(new Item("Hide until I leave this area", Act.HIDE_AREA, null));
			}
			String state = xp.hidden() && bonus.hidden() ? "both hidden" : xp.hidden() || bonus.hidden() ? "one hidden" : null;
			groups.add(new Group(Box.BOTH, BOTH, state, items));
		}
		if (in.bonusesOn && in.open != null)
		{
			for (OpenBonus b : in.open)
			{
				if (b == null)
				{
					continue;
				}
				List<Item> items = new ArrayList<>();
				items.add(new Item("Snooze 1 hour", Act.SNOOZE_HOUR, b.id));
				if (b.timed && b.longCycle)
				{
					items.add(new Item("Skip this time", Act.SKIP, b.id));
				}
				if (b.completable)
				{
					items.add(new Item("Complete", Act.COMPLETE, b.id));
				}
				items.add(new Item("Dismiss for this task", Act.DISMISS_TASK, b.id));
				items.add(new Item("Dismiss until logout", Act.DISMISS_SESSION, b.id));
				items.add(new Item("Disable permanently\u2026", Act.DISABLE, b.id));
				groups.add(new Group(Box.OBJECTIVE, b.name, null, items));
			}
		}
		if (xp.on || bonus.on || in.bonusesOn)
		{
			List<Item> items = new ArrayList<>();
			if (in.snoozed > 0)
			{
				items.add(new Item("Unsnooze all (" + in.snoozed + ")", Act.UNSNOOZE_ALL, null));
			}
			items.add(new Item("Settings\u2026", Act.OPEN_SETTINGS, null));
			groups.add(new Group(Box.MANAGE, MANAGE, in.snoozed > 0 ? in.snoozed + " snoozed" : null, items));
		}
		return groups;
	}

	/** Hide for 1 hour, until next login, or until I leave this area; a hidden box offers only to be shown. */
	private static List<Item> hideItems(BoxState s, String name)
	{
		List<Item> items = new ArrayList<>();
		if (s.hidden())
		{
			items.add(new Item("Show " + name, Act.SHOW, null));
		}
		else
		{
			items.add(new Item("Hide for 1 hour", Act.HIDE_FOR, null));
			items.add(new Item("Hide until next login", Act.HIDE, null));
			items.add(new Item("Hide until I leave this area", Act.HIDE_AREA, null));
		}
		return items;
	}

	/** "hidden \u00b7 42m left", "hidden", or null when the box is showing. */
	public static String hiddenText(BoxState s)
	{
		if (s == null || !s.hidden())
		{
			return null;
		}
		switch (s.hide)
		{
			case TIMED:
				return "hidden \u00b7 " + minutes(s.minutesLeft) + " left";
			case AREA:
				return "hidden until you leave";
			default:
				return "hidden";
		}
	}

	public static String minutes(long m)
	{
		if (m <= 0)
		{
			return "<1m";
		}
		if (m < 60)
		{
			return m + "m";
		}
		long hours = m / 60;
		long rest = m % 60;
		if (rest == 0)
		{
			return hours + "h";
		}
		return hours + "h " + rest + "m";
	}
}
