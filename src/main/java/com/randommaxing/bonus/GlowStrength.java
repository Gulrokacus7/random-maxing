package com.randommaxing.bonus;

import lombok.RequiredArgsConstructor;

/** How much a new bonus objective stands out. */
@RequiredArgsConstructor
public enum GlowStrength
{
	NORMAL("Normal", 3, 0f),
	BRIGHT("Bright", 5, 0.25f),
	VERY_BRIGHT("Very bright", 7, 0.5f);

	private final String label;
	/** Rings of glow around the box. */
	final int rings;
	/** How far the background fades to the glow color (0-1). */
	final float fill;

	@Override
	public String toString()
	{
		return label;
	}
}
