package com.randommaxing.engine;

import lombok.RequiredArgsConstructor;

/** How objectives are generated. */
@RequiredArgsConstructor
public enum RandomizationMode
{
	FIXED_XP("Fixed XP"),
	XP_RANGE("Random XP range"),
	LEVELS("Random levels"),
	MILESTONE("Next milestone"),
	MIXED("Mixed");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
