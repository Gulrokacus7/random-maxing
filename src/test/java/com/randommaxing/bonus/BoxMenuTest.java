package com.randommaxing.bonus;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.randommaxing.bonus.BoxMenu.Act;
import com.randommaxing.bonus.BoxMenu.Box;
import com.randommaxing.bonus.BoxMenu.BoxState;
import com.randommaxing.bonus.BoxMenu.Group;
import com.randommaxing.bonus.BoxMenu.HideMode;
import com.randommaxing.bonus.BoxMenu.Input;
import com.randommaxing.bonus.BoxMenu.Item;
import com.randommaxing.bonus.BoxMenu.OpenBonus;

public class BoxMenuTest
{
	private static List<String> labels(List<Item> items)
	{
		List<String> out = new ArrayList<>();
		for (Item i : items)
		{
			out.add(i.label);
		}
		return out;
	}

	private static Group group(List<Group> groups, Box box)
	{
		for (Group g : groups)
		{
			if (g.box == box)
			{
				return g;
			}
		}
		fail("no group for " + box);
		return null;
	}

	private static Group named(List<Group> groups, String title)
	{
		for (Group g : groups)
		{
			if (g.title.equals(title))
			{
				return g;
			}
		}
		fail("no group named " + title);
		return null;
	}

	@Test
	public void testMinutes()
	{
		assertEquals("<1m", BoxMenu.minutes(0));
		assertEquals("12m", BoxMenu.minutes(12));
		assertEquals("1h", BoxMenu.minutes(60));
		assertEquals("1h 30m", BoxMenu.minutes(90));
	}

	@Test
	public void testHiddenText()
	{
		assertNull(BoxMenu.hiddenText(new BoxState(true, HideMode.NONE, 0)));
		assertEquals("hidden \u00b7 42m left", BoxMenu.hiddenText(new BoxState(true, HideMode.TIMED, 42)));
		assertEquals("hidden", BoxMenu.hiddenText(new BoxState(true, HideMode.MANUAL, 0)));
		assertEquals("hidden until you leave", BoxMenu.hiddenText(new BoxState(true, HideMode.AREA, 0)));
		assertNull(BoxMenu.hiddenText(new BoxState(false, HideMode.MANUAL, 0)));
	}

	@Test
	public void testNothingOn()
	{
		assertTrue(BoxMenu.build(new Input()).isEmpty());
		assertTrue(BoxMenu.build(null).isEmpty());
	}

	@Test
	public void testHideChoicesAreTheSameOnEveryBox()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.bonus = BoxState.shown();
		List<Group> groups = BoxMenu.build(in);
		Group xp = group(groups, Box.XP);
		Group alerts = group(groups, Box.BONUS);
		assertEquals("XP Tracker", xp.title);
		assertEquals("Activity Alerts", alerts.title);
		List<String> hide = Arrays.asList("Hide for 1 hour", "Hide until next login", "Hide until I leave this area");
		assertEquals(hide, labels(xp.items));
		assertEquals(hide, labels(alerts.items));
		assertEquals(Act.HIDE_FOR, alerts.items.get(0).act);
		assertEquals(Act.HIDE, alerts.items.get(1).act);
		assertEquals(Act.HIDE_AREA, alerts.items.get(2).act);
		assertNull(alerts.state);
	}

	@Test
	public void testHiddenBoxOffersShowAndSaysHowLong()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.bonus = new BoxState(true, HideMode.TIMED, 42);
		List<Group> groups = BoxMenu.build(in);
		Group alerts = group(groups, Box.BONUS);
		assertEquals("hidden \u00b7 42m left", alerts.state);
		assertEquals(Arrays.asList("Show Activity Alerts"), labels(alerts.items));
		assertEquals(Act.SHOW, alerts.items.get(0).act);
		// The other box is untouched.
		assertEquals(Arrays.asList("Hide for 1 hour", "Hide until next login", "Hide until I leave this area"), labels(group(groups, Box.XP).items));
	}

	@Test
	public void testBothHidesOrShowsTheTwoBoxes()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.bonus = BoxState.shown();
		Group both = group(BoxMenu.build(in), Box.BOTH);
		assertEquals("Both", both.title);
		assertNull(both.state);
		assertEquals(Arrays.asList("Hide for 1 hour", "Hide until next login", "Hide until I leave this area"), labels(both.items));
		assertEquals(Act.HIDE_AREA, both.items.get(2).act);

		in.xp = new BoxState(true, HideMode.TIMED, 5);
		both = group(BoxMenu.build(in), Box.BOTH);
		assertEquals("one hidden", both.state);
		assertEquals(Arrays.asList("Show both", "Hide for 1 hour", "Hide until next login", "Hide until I leave this area"), labels(both.items));

		in.bonus = new BoxState(true, HideMode.MANUAL, 0);
		both = group(BoxMenu.build(in), Box.BOTH);
		assertEquals("both hidden", both.state);
		assertEquals(Arrays.asList("Show both"), labels(both.items));
	}

	@Test
	public void testBothNeedsTwoBoxes()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		for (Group g : BoxMenu.build(in))
		{
			assertNotEquals(Box.BOTH, g.box);
		}
	}

	@Test
	public void testManualHideShowsAsHidden()
	{
		Input in = new Input();
		in.xp = new BoxState(true, HideMode.MANUAL, 0);
		Group xp = group(BoxMenu.build(in), Box.XP);
		assertEquals("hidden", xp.state);
		assertEquals(Arrays.asList("Show XP Tracker"), labels(xp.items));
	}

	@Test
	public void testEachObjectiveHasItsOwnEntryWithItsNameOnce()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.bonusesOn = true;
		in.open = new ArrayList<>(Arrays.asList(
			new OpenBonus("a", "Herb run", true, true, true),
			new OpenBonus("b", "Farming contract", true, false, false),
			new OpenBonus("c", "Raid", false, false, false)));
		List<Group> groups = BoxMenu.build(in);

		Group herb = named(groups, "Herb run");
		assertEquals(Box.OBJECTIVE, herb.box);
		assertEquals(Arrays.asList("Snooze 1 hour", "Skip this time", "Complete", "Dismiss for this task", "Dismiss until logout", "Disable permanently\u2026"), labels(herb.items));
		assertEquals(Act.SNOOZE_HOUR, herb.items.get(0).act);
		assertEquals(Act.SKIP, herb.items.get(1).act);
		for (Item i : herb.items)
		{
			assertEquals("every action carries its own objective", "a", i.bonusId);
		}

		// A one-hour cycle: skipping would be the same as snoozing, so it isn't offered; nothing to complete by hand.
		assertEquals(Arrays.asList("Snooze 1 hour", "Dismiss for this task", "Dismiss until logout", "Disable permanently\u2026"), labels(named(groups, "Farming contract").items));
		assertEquals(Arrays.asList("Snooze 1 hour", "Dismiss for this task", "Dismiss until logout", "Disable permanently\u2026"), labels(named(groups, "Raid").items));

		// No item anywhere repeats an objective name.
		for (Group g : groups)
		{
			for (Item i : g.items)
			{
				assertFalse(i.label, i.label.contains("Herb run") || i.label.contains("Raid") || i.label.contains("Farming contract"));
			}
		}
	}

	@Test
	public void testMenuStaysShortWithManyObjectives()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.bonus = BoxState.shown();
		in.bonusesOn = true;
		for (int i = 0; i < 6; i++)
		{
			in.open.add(new OpenBonus("id" + i, "Objective " + i, true, true, true));
		}
		List<Group> groups = BoxMenu.build(in);
		// Top level: Activity Alerts, XP Tracker, Both, six objectives, Manage. Never one entry per action.
		assertEquals(3 + 6 + 1, groups.size());
	}

	@Test
	public void testObjectivesNeedBonusesOn()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.open = new ArrayList<>(Arrays.asList(new OpenBonus("a", "Herb run", true, true, true)));
		for (Group g : BoxMenu.build(in))
		{
			assertNotEquals(Box.OBJECTIVE, g.box);
		}
	}

	@Test
	public void testManage()
	{
		Input in = new Input();
		in.bonusesOn = true;
		Group m = group(BoxMenu.build(in), Box.MANAGE);
		assertNull(m.state);
		assertEquals(Arrays.asList("Settings\u2026"), labels(m.items));

		in.snoozed = 2;
		m = group(BoxMenu.build(in), Box.MANAGE);
		assertEquals("2 snoozed", m.state);
		assertEquals(Arrays.asList("Unsnooze all (2)", "Settings\u2026"), labels(m.items));
		assertEquals(Act.UNSNOOZE_ALL, m.items.get(0).act);
	}

	@Test
	public void testFixedEntriesMatchTheOverlay()
	{
		assertArrayEquals(new String[]{"Activity Alerts", "XP Tracker", "Both", "Manage"}, BonusOverlay.MENU_GROUPS);
	}

	@Test
	public void testUnsnoozeAll()
	{
		BonusState st = new BonusState();
		long now = 1_000_000L;
		st.getSnoozedUntil().put("HERB", now + 60_000L);
		st.getSnoozedUntil().put("BIRDHOUSE", now + 120_000L);
		st.getSnoozedUntil().put("TREE", now - 1L); // already over
		assertEquals(2, BonusEngine.activeSnoozes(st, now));
		assertEquals(2, BonusEngine.unsnoozeAll(st, now));
		assertEquals(0, BonusEngine.activeSnoozes(st, now));
		assertTrue(st.getSnoozedUntil().isEmpty());
	}
}
