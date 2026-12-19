package com.randommaxing.pathway;

import java.util.Random;

/**
 * Pathway difficulty scales your own objective values instead of replacing them, so your
 * explicit settings always stay in charge.
 */
public enum PathwayDifficulty
{
	EASY("Easy: half the XP", 0.5),
	MEDIUM("Medium: same as Normal", 1.0),
	HARD("Hard: double the XP", 2.0),
	EXTREME("Extreme: half to 4x", 0),
	CUSTOM("Normal", 1.0);

	private final String label;
	private final double multiplier;

	PathwayDifficulty(String label, double multiplier)
	{
		this.label = label;
		this.multiplier = multiplier;
	}

	/** Multiplier for this objective. Extreme rolls a new one each time, on a log scale. */
	public double roll(Random rng)
	{
		if (this == EXTREME)
		{
			return Math.exp(Math.log(0.5) + rng.nextDouble() * (Math.log(4.0) - Math.log(0.5)));
		}
		return multiplier;
	}

	public String shortName()
	{
		return name().charAt(0) + name().substring(1).toLowerCase();
	}

	@Override
	public String toString()
	{
		return label;
	}
}
