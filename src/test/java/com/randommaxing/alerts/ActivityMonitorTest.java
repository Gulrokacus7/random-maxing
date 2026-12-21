package com.randommaxing.alerts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.util.EnumSet;
import net.runelite.api.Skill;
import net.runelite.api.gameval.AnimationID;
import org.junit.Test;

public class ActivityMonitorTest
{
	private static final int IDLE = -1;
	private static final int MINE = AnimationID.HUMAN_MINING_RUNE_PICKAXE;
	private static final int FISH = AnimationID.HUMAN_HARPOON;
	private static final int CHOP = AnimationID.HUMAN_WOODCUTTING_RUNE_AXE;
	private static final int LIGHT = AnimationID.HUMAN_CREATEFIRE;

	/** Runs ticks from..to (inclusive) with the same animation, returning the first alert. */
	private static AlertActivity run(ActivityMonitor m, int from, int to, int animation, boolean moving)
	{
		AlertActivity first = null;
		for (int t = from; t <= to; t++)
		{
			AlertActivity a = m.tick(t, animation, moving);
			if (a != null && first == null)
			{
				first = a;
			}
		}
		return first;
	}

	@Test
	public void animationsAreSortedBySkill()
	{
		assertEquals(AlertActivity.MINING, AlertActivity.ofAnimation(MINE));
		assertEquals(AlertActivity.FISHING, AlertActivity.ofAnimation(FISH));
		assertEquals(AlertActivity.WOODCUTTING, AlertActivity.ofAnimation(CHOP));
		assertEquals(AlertActivity.FIREMAKING, AlertActivity.ofAnimation(LIGHT));
		assertEquals(AlertActivity.COOKING, AlertActivity.ofAnimation(AnimationID.HUMAN_COOKING));
		assertEquals(AlertActivity.SMITHING, AlertActivity.ofAnimation(AnimationID.HUMAN_SMITHING));
		assertEquals(AlertActivity.FLETCHING, AlertActivity.ofAnimation(AnimationID.HUMAN_FLETCHING));
		assertEquals(AlertActivity.CRAFTING, AlertActivity.ofAnimation(AnimationID.HUMAN_GLASSBLOWING));
		assertEquals(AlertActivity.HERBLORE, AlertActivity.ofAnimation(AnimationID.HUMAN_HERBING_VIAL));
		assertNull(AlertActivity.ofAnimation(IDLE));
		assertNull(AlertActivity.ofAnimation(AnimationID.HUMAN_PICKUPFLOOR));
	}

	@Test
	public void continuingActivityNeverAlerts()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(8);
		assertNull(run(m, 1, 200, FISH, false));
		assertEquals(ActivityMonitor.State.ACTIVE, m.state());
		assertEquals(AlertActivity.FISHING, m.current());
	}

	@Test
	public void stoppedActivityAlertsOnceAfterTheDelay()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(8);
		run(m, 1, 10, MINE, false);
		// Rock depleted: the animation stops on tick 11. Last active tick 10, so the alert is due on tick 18.
		assertNull(run(m, 11, 17, IDLE, false));
		assertEquals(ActivityMonitor.State.PAUSED, m.state());
		assertEquals(AlertActivity.MINING, m.tick(18, IDLE, false));
		assertEquals(ActivityMonitor.State.ALERTED, m.state());
		assertNull(m.current());
		// One alert per idle event: standing there longer adds nothing.
		assertNull(run(m, 19, 100, IDLE, false));
	}

	@Test
	public void shortPauseDoesNotAlert()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(8);
		run(m, 1, 10, CHOP, false);
		assertNull(run(m, 11, 15, IDLE, false)); // a gap between swings / the next tree
		assertNull(run(m, 16, 30, CHOP, false));
		assertEquals(ActivityMonitor.State.ACTIVE, m.state());
	}

	@Test
	public void resumingAfterAnAlertGivesANewAlertNextTime()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(3);
		run(m, 1, 5, FISH, false);
		assertEquals(AlertActivity.FISHING, run(m, 6, 20, IDLE, false));
		run(m, 21, 25, FISH, false); // the spot moved; fishing again
		assertEquals(ActivityMonitor.State.ACTIVE, m.state());
		assertEquals(AlertActivity.FISHING, run(m, 26, 40, IDLE, false));
	}

	@Test
	public void walkingAwayCancelsTheAlert()
	{
		// Inventory full, walking to the bank: the player is at the keyboard.
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(8);
		run(m, 1, 10, MINE, false);
		assertNull(run(m, 11, 14, IDLE, true));
		assertEquals(ActivityMonitor.State.INACTIVE, m.state());
		assertNull(run(m, 15, 60, IDLE, false));
	}

	@Test
	public void immediateStillWaitsTheActivitysShortestGap()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(0);
		run(m, 1, 10, MINE, false);
		// Mining's own gap is 2 ticks: nothing on tick 11, the alert on tick 12.
		assertNull(m.tick(11, IDLE, false));
		assertEquals(AlertActivity.MINING, m.tick(12, IDLE, false));
	}

	@Test
	public void xpDropKeepsTheActivityGoing()
	{
		// Lighting a line of logs: the animation gaps while stepping, the XP keeps it going.
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(5);
		run(m, 1, 2, LIGHT, false);
		for (int t = 3; t <= 40; t++)
		{
			if (t % 4 == 0)
			{
				m.xpGained(Skill.FIREMAKING, t);
			}
			assertNull(m.tick(t, IDLE, t % 4 == 1));
		}
		assertEquals(AlertActivity.FIREMAKING, m.current());
	}

	@Test
	public void xpInAnotherSkillDoesNotKeepItGoing()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(5);
		run(m, 1, 5, FISH, false);
		m.xpGained(Skill.COOKING, 7);
		assertEquals(AlertActivity.FISHING, run(m, 6, 12, IDLE, false));
	}

	@Test
	public void agilityStartsFromXpAndRunningKeepsItGoing()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(8);
		assertNull(run(m, 1, 3, IDLE, true));
		assertNull(m.current());
		m.xpGained(Skill.AGILITY, 4);
		assertEquals(AlertActivity.AGILITY, m.current());
		assertNull(run(m, 5, 30, IDLE, true)); // running the course
		assertEquals(AlertActivity.AGILITY, run(m, 31, 50, IDLE, false));
	}

	@Test
	public void otherSkillsDoNotStartFromXpAlone()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(2);
		m.xpGained(Skill.MINING, 1);
		assertNull(m.current());
		assertNull(run(m, 2, 20, IDLE, false));
	}

	@Test
	public void switchingActivityAlertsForTheNewOne()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(3);
		run(m, 1, 5, CHOP, false);
		run(m, 6, 10, AnimationID.HUMAN_FLETCHING, false);
		assertEquals(AlertActivity.FLETCHING, m.current());
		assertEquals(AlertActivity.FLETCHING, run(m, 11, 20, IDLE, false));
	}

	@Test
	public void resetForgetsTheActivity()
	{
		// Logging out or hopping worlds.
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(3);
		run(m, 1, 5, MINE, false);
		m.reset();
		assertEquals(ActivityMonitor.State.INACTIVE, m.state());
		assertNull(run(m, 6, 30, IDLE, false));
	}

	@Test
	public void deciderNeedsTheMasterSwitchAndTheActivity()
	{
		AlertDecider d = new AlertDecider();
		AlertSettings s = new AlertSettings(true, EnumSet.of(AlertActivity.MINING), true, true, false);
		assertEquals(AlertDecider.Delivery.BOTH, d.decide(AlertActivity.MINING, s, false, 10_000));
		assertEquals(AlertDecider.Delivery.NONE, d.decide(AlertActivity.FISHING, s, false, 20_000));
		AlertSettings off = new AlertSettings(false, EnumSet.of(AlertActivity.MINING), true, true, false);
		assertEquals(AlertDecider.Delivery.NONE, d.decide(AlertActivity.MINING, off, false, 30_000));
		assertEquals(AlertDecider.Delivery.NONE, d.decide(null, s, false, 40_000));
	}

	@Test
	public void deciderPicksSoundFlashBothOrNone()
	{
		EnumSet<AlertActivity> mining = EnumSet.of(AlertActivity.MINING);
		assertEquals(AlertDecider.Delivery.BOTH,
			new AlertDecider().decide(AlertActivity.MINING, new AlertSettings(true, mining, true, true, false), false, 10_000));
		assertEquals(AlertDecider.Delivery.SOUND,
			new AlertDecider().decide(AlertActivity.MINING, new AlertSettings(true, mining, true, false, false), false, 10_000));
		assertEquals(AlertDecider.Delivery.FLASH,
			new AlertDecider().decide(AlertActivity.MINING, new AlertSettings(true, mining, false, true, false), false, 10_000));
		assertEquals(AlertDecider.Delivery.NONE,
			new AlertDecider().decide(AlertActivity.MINING, new AlertSettings(true, mining, false, false, false), false, 10_000));
	}

	@Test
	public void deciderSkipsWhileFocusedWhenAsked()
	{
		AlertSettings s = new AlertSettings(true, EnumSet.of(AlertActivity.MINING), true, true, true);
		AlertDecider d = new AlertDecider();
		assertEquals(AlertDecider.Delivery.NONE, d.decide(AlertActivity.MINING, s, true, 10_000));
		assertEquals(AlertDecider.Delivery.BOTH, d.decide(AlertActivity.MINING, s, false, 20_000));
	}

	@Test
	public void deciderCoolsDownBetweenAlerts()
	{
		AlertSettings s = new AlertSettings(true, EnumSet.allOf(AlertActivity.class), true, false, false);
		AlertDecider d = new AlertDecider();
		assertEquals(AlertDecider.Delivery.SOUND, d.decide(AlertActivity.MINING, s, false, 10_000));
		assertEquals(AlertDecider.Delivery.NONE, d.decide(AlertActivity.FISHING, s, false, 10_000 + AlertDecider.COOLDOWN_MS - 1));
		assertEquals(AlertDecider.Delivery.SOUND, d.decide(AlertActivity.FISHING, s, false, 10_000 + AlertDecider.COOLDOWN_MS));
	}

	@Test
	public void suppressedAlertDoesNotStartTheCooldown()
	{
		AlertDecider d = new AlertDecider();
		AlertSettings off = new AlertSettings(false, EnumSet.allOf(AlertActivity.class), true, true, false);
		AlertSettings on = new AlertSettings(true, EnumSet.allOf(AlertActivity.class), true, true, false);
		assertEquals(AlertDecider.Delivery.NONE, d.decide(AlertActivity.MINING, off, false, 10_000));
		assertEquals(AlertDecider.Delivery.BOTH, d.decide(AlertActivity.MINING, on, false, 10_001));
	}

	@Test
	public void secondsBecomeTicksRoundedUp()
	{
		assertEquals(0, ActivityMonitor.ticksFor(0));
		assertEquals(5, ActivityMonitor.ticksFor(3));
		assertEquals(9, ActivityMonitor.ticksFor(5));
		assertEquals(17, ActivityMonitor.ticksFor(10));
		assertEquals(50, ActivityMonitor.ticksFor(30));
	}
}
