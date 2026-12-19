package com.randommaxing.engine;

/**
 * Objective sizes for Random Roll. CUSTOM uses the player's own XP and level values; TABLE takes XP from
 * the XP table by skill level (and is CUSTOM for everything else); the other presets use the values below.
 */
public enum Difficulty
{
	CUSTOM("My own amounts", 0, 0, 0, 0, 0, false),
	TABLE("By level (XP table)", 0, 0, 0, 0, 0, false),
	EASY("Easy", 10_000, 10_000, 50_000, 1, 2, false),
	MEDIUM("Medium", 50_000, 50_000, 150_000, 1, 3, false),
	HARD("Hard", 250_000, 150_000, 500_000, 2, 5, false),
	EXTREME("Extreme", 1_000_000, 25_000, 2_000_000, 1, 10, true);

	private final String label;
	final int fixedXp;
	final int minXp;
	final int maxXp;
	final int minLevels;
	final int maxLevels;
	/** Extreme draws XP on a log scale so both tiny and huge objectives show up. */
	final boolean logScale;

	Difficulty(String label, int fixedXp, int minXp, int maxXp, int minLevels, int maxLevels, boolean logScale)
	{
		this.label = label;
		this.fixedXp = fixedXp;
		this.minXp = minXp;
		this.maxXp = maxXp;
		this.minLevels = minLevels;
		this.maxLevels = maxLevels;
		this.logScale = logScale;
	}

	/** This choice with its real amounts; {@code mine} is the player's own ("50k-250k XP"). */
	public String describe(RandomizationMode mode, String mine)
	{
		if (this == TABLE)
		{
			return label;
		}
		if (this == CUSTOM)
		{
			return "My own: " + mine;
		}
		return label + ": " + (mode == RandomizationMode.LEVELS ? minLevels + "-" + maxLevels + " levels"
			: mode == RandomizationMode.FIXED_XP ? Skills.shortXp(fixedXp) + " XP"
			: Skills.shortXp(minXp) + "-" + Skills.shortXp(maxXp) + " XP");
	}

	@Override
	public String toString()
	{
		return label;
	}
}
