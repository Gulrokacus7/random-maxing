package com.randommaxing.bonus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The boxes' Shift+right-click menu as plain data: "XP Tracker", "Bonus objectives" and "Both", each with the
 * choices that make sense right now (a hidden box offers "Show now", a snoozed activity "Unsnooze"), and
 * its state for the label. Snooze and Ignore act on bonus objectives (the activities); Hide acts on a box.
 */
public final class BoxMenu
{
	public enum Box { XP, BONUS, BOTH }
	public enum HideMode { NONE, TIMED, AREA, LOGIN }
	public enum Act { HIDE_FOR, HIDE_AREA, HIDE_LOGIN, TURN_OFF, SHOW, SNOOZE, IGNORE_SESSION, IGNORE_OBJECTIVE, UNSNOOZE_ALL }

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

	/** A bonus objective on show: its id and a short name such as "Herb run". */
	public static final class OpenBonus
	{
		public final String id;
		public final String name;

		public OpenBonus(String id, String name)
		{
			this.id = id;
			this.name = name;
		}
	}

	public static final class Input
	{
		public BoxState xp = BoxState.off();
		public BoxState bonus = BoxState.off();
		/** Bonus objectives are switched on (they may show inside the XP box even when the bonus box is off). */
		public boolean bonusesOn;
		public List<OpenBonus> open = new ArrayList<>();
		/** How many activities are snoozed right now. */
		public int snoozed;
		public int[] hideMinutes = {60, 90, 120};
	}

	public static final class Item
	{
		public final String label;
		public final Act act;
		public final Box box;
		/** For HIDE_FOR: the minutes; otherwise 0. */
		public final int minutes;
		/** For SNOOZE, IGNORE_SESSION, IGNORE_OBJECTIVE: the bonus id; otherwise null. */
		public final String bonusId;

		public Item(String label, Act act, Box box, int minutes, String bonusId)
		{
			this.label = label;
			this.act = act;
			this.box = box;
			this.minutes = minutes;
			this.bonusId = bonusId;
		}
	}

	public static final class Group
	{
		public final Box box;
		/** "XP Tracker", "Bonus objectives" or "Both". */
		public final String title;
		/** Current state such as "hidden 12m", or null when there is nothing to say. */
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
		final int[] hideMinutes = in.hideMinutes == null ? new int[0] : in.hideMinutes;

		if (xp.on)
		{
			List<Item> items = new ArrayList<>();
			if (xp.hidden())
			{
				items.add(new Item("Show now", Act.SHOW, Box.XP, 0, null));
				items.add(new Item("Turn off", Act.TURN_OFF, Box.XP, 0, null));
			}
			else
			{
				for (int m : hideMinutes)
				{
					items.add(new Item("Hide for " + minutes(m), Act.HIDE_FOR, Box.XP, m, null));
				}
				items.add(new Item("Hide until I leave this area", Act.HIDE_AREA, Box.XP, 0, null));
				items.add(new Item("Hide until next login", Act.HIDE_LOGIN, Box.XP, 0, null));
				items.add(new Item("Turn off", Act.TURN_OFF, Box.XP, 0, null));
			}
			if (!items.isEmpty())
			{
				groups.add(new Group(Box.XP, "XP Tracker", hiddenText(xp), items));
			}
		}

		if (in.bonusesOn || bonus.on)
		{
			List<Item> items = new ArrayList<>();
			if (bonus.hidden())
			{
				items.add(new Item("Show box now", Act.SHOW, Box.BONUS, 0, null));
			}
			if (in.snoozed > 0)
			{
				items.add(new Item("Unsnooze all (" + in.snoozed + ")", Act.UNSNOOZE_ALL, Box.BONUS, 0, null));
			}
			if (in.bonusesOn && in.open != null)
			{
				for (OpenBonus b : in.open)
				{
					if (b == null)
					{
						continue;
					}
					items.add(new Item("Snooze " + b.name, Act.SNOOZE, Box.BONUS, 0, b.id));
				}
				for (OpenBonus b : in.open)
				{
					if (b == null)
					{
						continue;
					}
					items.add(new Item("Ignore " + b.name + " until I log out", Act.IGNORE_SESSION, Box.BONUS, 0, b.id));
					items.add(new Item("Ignore " + b.name + " until my next objective", Act.IGNORE_OBJECTIVE, Box.BONUS, 0, b.id));
				}
			}
			if (bonus.on && !bonus.hidden())
			{
				for (int m : hideMinutes)
				{
					items.add(new Item("Hide box for " + minutes(m), Act.HIDE_FOR, Box.BONUS, m, null));
				}
				items.add(new Item("Hide box until I leave this area", Act.HIDE_AREA, Box.BONUS, 0, null));
				items.add(new Item("Hide box until next login", Act.HIDE_LOGIN, Box.BONUS, 0, null));
			}
			if (bonus.on)
			{
				items.add(new Item("Turn off box", Act.TURN_OFF, Box.BONUS, 0, null));
			}

			List<String> parts = new ArrayList<>();
			String hidden = hiddenText(bonus);
			if (hidden != null)
			{
				parts.add(hidden);
			}
			if (in.snoozed > 0)
			{
				parts.add(in.snoozed + " snoozed");
			}
			String state = parts.isEmpty() ? null : String.join(", ", parts);

			if (!items.isEmpty())
			{
				groups.add(new Group(Box.BONUS, "Bonus objectives", state, items));
			}
		}

		if (xp.on && bonus.on)
		{
			List<Item> items = new ArrayList<>();
			boolean xpHidden = xp.hidden();
			boolean bonusHidden = bonus.hidden();
			if (xpHidden || bonusHidden)
			{
				items.add(new Item("Show both now", Act.SHOW, Box.BOTH, 0, null));
			}
			if (!xpHidden || !bonusHidden)
			{
				for (int m : hideMinutes)
				{
					items.add(new Item("Hide both for " + minutes(m), Act.HIDE_FOR, Box.BOTH, m, null));
				}
				items.add(new Item("Hide both until I leave this area", Act.HIDE_AREA, Box.BOTH, 0, null));
				items.add(new Item("Hide both until next login", Act.HIDE_LOGIN, Box.BOTH, 0, null));
			}
			items.add(new Item("Turn off both", Act.TURN_OFF, Box.BOTH, 0, null));

			String state;
			if (xpHidden && bonusHidden)
			{
				state = "both hidden";
			}
			else if (xpHidden || bonusHidden)
			{
				state = "one hidden";
			}
			else
			{
				state = null;
			}
			groups.add(new Group(Box.BOTH, "Both", state, items));
		}

		return groups;
	}

	public static String hiddenText(BoxState s)
	{
		if (s == null || !s.hidden())
		{
			return null;
		}
		switch (s.hide)
		{
			case TIMED:
				return "hidden " + minutes(s.minutesLeft);
			case AREA:
				return "hidden until you leave this area";
			case LOGIN:
				return "hidden until next login";
			default:
				return null;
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
