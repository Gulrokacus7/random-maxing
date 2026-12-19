package com.randommaxing.bonus;

/** How much a new bonus objective stands out. */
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

	GlowStrength(String label, int rings, float fill)
	{
		this.label = label;
		this.rings = rings;
		this.fill = fill;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
