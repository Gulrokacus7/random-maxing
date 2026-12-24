package com.randommaxing.pathway;

import lombok.RequiredArgsConstructor;

/** What "starting XP" means in normalized progress = (current - start) / (99 XP - start). */
@RequiredArgsConstructor
public enum BaselineMode
{
	JOURNEY_START("XP when the journey began"),
	LEVEL_ONE("Level 1 (0 XP)");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
