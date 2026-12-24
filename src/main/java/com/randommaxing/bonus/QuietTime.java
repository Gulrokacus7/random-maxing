package com.randommaxing.bonus;

import java.util.Set;

/** When the boxes stay off the game screen: in combat, just after it, and for a whole raid. */
public final class QuietTime
{
	/** The boxes come back this long after the last hit: 17 game ticks, just over 10 seconds. */
	static final int COMBAT_TICKS = 17;

	/** Tombs of Amascut has no "inside" flag, so its map regions tell (RuneLite's own list). */
	private static final Set<Integer> TOMBS = Set.of(14160, 14162, 14164, 14674, 14676, 15184, 15186, 15188, 15696, 15698, 15700);

	private int lastHit = -COMBAT_TICKS;
	private boolean raid;

	public void hit(int tick)
	{
		lastHit = tick;
	}

	public void setRaid(boolean inRaid)
	{
		raid = inRaid;
	}

	public boolean now(int tick)
	{
		// The game's tick count can start over; a hit "in the future" is an old one.
		return raid || (tick >= lastHit && tick - lastHit < COMBAT_TICKS);
	}

	/** Chambers: 1 = inside. Theatre: 1 = in a party, 2 = inside, 3 = inside but dead. */
	public static boolean inRaid(int chambers, int theatre, int region)
	{
		return chambers == 1 || theatre >= 2 || TOMBS.contains(region);
	}
}
