package com.randommaxing.engine;

/**
 * Difficulty presets. CUSTOM uses the XP and level values from the settings panel; the other
 * presets replace them with the values below.
 */
public enum Difficulty
{
	CUSTOM("Custom (use my values)", 0, 0, 0, 0, 0, false),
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

	@Override
	public String toString()
	{
		return label;
	}
}
