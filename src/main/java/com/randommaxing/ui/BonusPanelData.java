package com.randommaxing.ui;

import com.randommaxing.bonus.BonusSettings;
import com.randommaxing.bonus.BonusState;

/** Bonus objective data for the panel. */
public class BonusPanelData
{
	public final boolean enabled;
	/** A copy, never shared with the plugin; null when disabled or logged out. */
	public final BonusState state;
	public final long now;
	/** Points a bonus pays right now. */
	public final int points;

	/** Which systems are on, for the "nothing yet" line. */
	public final boolean timedOn;
	public final boolean challengesOn;

	/** The bonus settings, for which timers to show; null = all of them. */
	public BonusSettings settings;

	public BonusPanelData(boolean enabled, BonusState state, long now, int points)
	{
		this(enabled, state, now, points, true, false);
	}

	public BonusPanelData(boolean enabled, BonusState state, long now, int points, boolean timedOn, boolean challengesOn)
	{
		this.enabled = enabled;
		this.state = state;
		this.now = now;
		this.points = points;
		this.timedOn = timedOn;
		this.challengesOn = challengesOn;
	}
}
