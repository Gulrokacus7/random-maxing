package com.randommaxing.alerts;

import net.runelite.api.Skill;

/**
 * Pure game-tick logic that tracks the single activity the player is doing and reports when it went idle.
 */
public final class ActivityMonitor
{
	/** What the monitor believes about the current activity. */
	public enum State
	{
		INACTIVE, ACTIVE, PAUSED, ALERTED
	}

	private static final int TICK_MS = 600;

	private AlertActivity current;
	private int lastActive;
	private State state;
	private int delayTicks;

	public ActivityMonitor()
	{
		current = null;
		lastActive = 0;
		state = State.INACTIVE;
		delayTicks = 0;
	}

	/** Sets the player's idle delay in game ticks; 0 means alert as soon as the activity's own gap allows. */
	public void setDelayTicks(int ticks)
	{
		delayTicks = ticks;
	}

	/** Feeds one game tick and returns the activity that just went idle, or null. */
	public AlertActivity tick(int tick, int animation, boolean moving)
	{
		AlertActivity a = AlertActivity.ofAnimation(animation);
		if (a != null)
		{
			current = a;
			lastActive = tick;
			state = State.ACTIVE;
			return null;
		}

		if (current == null)
		{
			return null;
		}

		if (moving)
		{
			if (current.isMovingKeepsActive())
			{
				lastActive = tick;
				state = State.ACTIVE;
				return null;
			}
			current = null;
			state = State.INACTIVE;
			return null;
		}

		int wait = Math.max(delayTicks, current.getMinTicks());
		if (tick - lastActive >= wait)
		{
			AlertActivity idle = current;
			current = null;
			state = State.ALERTED;
			return idle;
		}

		state = State.PAUSED;
		return null;
	}

	/** Feeds an XP drop: it keeps the matching activity going, and starts Agility from nothing. */
	public void xpGained(Skill skill, int tick)
	{
		AlertActivity act = AlertActivity.ofSkill(skill);
		if (act == null)
		{
			return;
		}

		if (current == act)
		{
			lastActive = tick;
			state = State.ACTIVE;
		}
		else if (current == null && act.isStartedByXp())
		{
			current = act;
			lastActive = tick;
			state = State.ACTIVE;
		}
	}

	/** Forgets the activity (logout, world hop): no current activity, state INACTIVE. Keeps the delay setting. */
	public void reset()
	{
		current = null;
		state = State.INACTIVE;
		lastActive = 0;
	}

	/** The activity currently being done, or null. */
	public AlertActivity current()
	{
		return current;
	}

	/** The current state of the monitor. */
	public State state()
	{
		return state;
	}

	/** Converts seconds to game ticks (600 ms each), rounded up; 0 becomes 0. */
	public static int ticksFor(int seconds)
	{
		if (seconds <= 0)
		{
			return 0;
		}
		long millis = (long) seconds * 1000L;
		return (int) ((millis + TICK_MS - 1) / TICK_MS);
	}
}
