package com.randommaxing.engine;

/** How objectives are generated. */
public enum RandomizationMode
{
	FIXED_XP("Fixed XP"),
	XP_RANGE("Random XP range"),
	LEVELS("Random levels"),
	MILESTONE("Next milestone"),
	MIXED("Mixed");

	private final String label;

	RandomizationMode(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
