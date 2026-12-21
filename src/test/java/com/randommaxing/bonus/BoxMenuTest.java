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

	@Test
	public void testMinutes()
	{
		assertEquals("<1m", BoxMenu.minutes(0));
		assertEquals("12m", BoxMenu.minutes(12));
		assertEquals("1h", BoxMenu.minutes(60));
		assertEquals("1h 30m", BoxMenu.minutes(90));
		assertEquals("2h 5m", BoxMenu.minutes(125));
	}

	@Test
	public void testHiddenText()
	{
		assertNull(BoxMenu.hiddenText(new BoxState(true, HideMode.NONE, 0)));
		assertEquals("hidden 12m", BoxMenu.hiddenText(new BoxState(true, HideMode.TIMED, 12)));
		assertEquals("hidden until you leave this area", BoxMenu.hiddenText(new BoxState(true, HideMode.AREA, 0)));
		assertEquals("hidden until next login", BoxMenu.hiddenText(new BoxState(true, HideMode.LOGIN, 0)));
		assertNull(BoxMenu.hiddenText(new BoxState(false, HideMode.LOGIN, 0)));
	}

	@Test
	public void testNothingOn()
	{
		List<Group> groups = BoxMenu.build(new Input());
		assertNotNull(groups);
		assertTrue(groups.isEmpty());
	}

	@Test
	public void testXpShownOnly()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		List<Group> groups = BoxMenu.build(in);
		assertEquals(1, groups.size());
		Group g = groups.get(0);
		assertEquals(Box.XP, g.box);
		assertEquals("XP Tracker", g.title);
		assertNull(g.state);
		assertEquals(Arrays.asList("Hide for 1h", "Hide for 1h 30m", "Hide for 2h",
			"Hide until I leave this area", "Hide until next login", "Turn off"), labels(g.items));
		int n = 0;
		for (Item i : g.items)
		{
			if (i.act == Act.HIDE_FOR)
			{
				assertEquals(new int[]{60, 90, 120}[n], i.minutes);
				n++;
			}
		}
		assertEquals(3, n);
	}

	@Test
	public void testXpHiddenTimed()
	{
		Input in = new Input();
		in.xp = new BoxState(true, HideMode.TIMED, 12);
		List<Group> groups = BoxMenu.build(in);
		assertEquals(1, groups.size());
		Group g = groups.get(0);
		assertEquals("hidden 12m", g.state);
		assertEquals(Arrays.asList("Show now", "Turn off"), labels(g.items));
	}

	@Test
	public void testBonusesInsideXpBox()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.bonusesOn = true;
		in.open = new ArrayList<>(Arrays.asList(new OpenBonus("a", "Herb run"), new OpenBonus("b", "Birdhouse run")));
		List<Group> groups = BoxMenu.build(in);
		assertEquals(2, groups.size());
		assertEquals(Box.XP, groups.get(0).box);
		assertEquals(Box.BONUS, groups.get(1).box);
		Group b = group(groups, Box.BONUS);
		assertEquals("Bonus objectives", b.title);
		assertNull(b.state);
		assertEquals(Arrays.asList("Snooze Herb run", "Snooze Birdhouse run",
			"Ignore Herb run until I log out", "Ignore Herb run until my next objective",
			"Ignore Birdhouse run until I log out", "Ignore Birdhouse run until my next objective"), labels(b.items));
		assertEquals("a", b.items.get(0).bonusId);
	}

	@Test
	public void testSeparateBonusBoxShown()
	{
		Input in = new Input();
		in.xp = BoxState.shown();
		in.bonus = BoxState.shown();
		in.bonusesOn = true;
		in.snoozed = 2;
		List<Group> groups = BoxMenu.build(in);
		assertEquals(3, groups.size());
		assertEquals(Box.XP, groups.get(0).box);
		assertEquals(Box.BONUS, groups.get(1).box);
		assertEquals(Box.BOTH, groups.get(2).box);

		Group b = group(groups, Box.BONUS);
		assertEquals("2 snoozed", b.state);
		assertEquals(Act.UNSNOOZE_ALL, b.items.get(0).act);
		assertEquals("Unsnooze all (2)", b.items.get(0).label);
		List<String> bl = labels(b.items);
		List<String> tail = bl.subList(bl.size() - 6, bl.size());
		assertEquals(Arrays.asList("Hide box for 1h", "Hide box for 1h 30m", "Hide box for 2h",
			"Hide box until I leave this area", "Hide box until next login", "Turn off box"), tail);

		Group both = group(groups, Box.BOTH);
		assertNull(both.state);
		for (Item i : both.items)
		{
			assertNotEquals(Act.SHOW, i.act);
		}
	}

	@Test
	public void testBonusBoxHiddenLogin()
	{
		Input in = new Input();
		in.bonus = new BoxState(true, HideMode.LOGIN, 0);
		in.snoozed = 1;
		List<Group> groups = BoxMenu.build(in);
		assertEquals(1, groups.size());
		Group b = groups.get(0);
		assertEquals(Box.BONUS, b.box);
		assertEquals("hidden until next login, 1 snoozed", b.state);
		assertEquals(Act.SHOW, b.items.get(0).act);
		assertEquals("Show box now", b.items.get(0).label);
		assertEquals(Act.UNSNOOZE_ALL, b.items.get(1).act);
		for (Item i : b.items)
		{
			assertFalse(i.label.startsWith("Hide box"));
		}
	}

	@Test
	public void testBothOneHidden()
	{
		Input in = new Input();
		in.xp = new BoxState(true, HideMode.TIMED, 5);
		in.bonus = BoxState.shown();
		List<Group> groups = BoxMenu.build(in);
		assertEquals(3, groups.size());
		Group both = group(groups, Box.BOTH);
		assertEquals("one hidden", both.state);
		assertEquals("Show both now", both.items.get(0).label);
		assertTrue(labels(both.items).contains("Hide both for 1h"));
		assertEquals("Turn off both", both.items.get(both.items.size() - 1).label);
	}

	@Test
	public void testBothBothHidden()
	{
		Input in = new Input();
		in.xp = new BoxState(true, HideMode.AREA, 0);
		in.bonus = new BoxState(true, HideMode.LOGIN, 0);
		List<Group> groups = BoxMenu.build(in);
		assertEquals(3, groups.size());
		Group both = group(groups, Box.BOTH);
		assertEquals("both hidden", both.state);
		assertEquals(Arrays.asList("Show both now", "Turn off both"), labels(both.items));
	}

	@Test
	public void testItemBoxesMatchGroups()
	{
		Input in = new Input();
		in.xp = new BoxState(true, HideMode.TIMED, 5);
		in.bonus = new BoxState(true, HideMode.AREA, 0);
		in.bonusesOn = true;
		in.snoozed = 1;
		in.open = new ArrayList<>(Arrays.asList(new OpenBonus("a", "Herb run")));
		List<Group> groups = BoxMenu.build(in);
		assertFalse(groups.isEmpty());
		for (Group g : groups)
		{
			for (Item i : g.items)
			{
				assertEquals(g.box, i.box);
			}
		}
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
