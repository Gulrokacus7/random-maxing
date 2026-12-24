package com.randommaxing.engine;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** XP amounts offered for the Fixed XP mode. */
@RequiredArgsConstructor
public enum FixedIncrement
{
	XP_10K(10_000),
	XP_25K(25_000),
	XP_50K(50_000),
	XP_100K(100_000),
	XP_250K(250_000),
	XP_500K(500_000),
	XP_1M(1_000_000);

	@Getter
	private final int xp;

	@Override
	public String toString()
	{
		return String.format("%,d XP", xp);
	}
}
