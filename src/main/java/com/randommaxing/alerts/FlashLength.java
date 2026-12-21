package com.randommaxing.alerts;

/** How long the screen flash lasts. */
public enum FlashLength
{
	SHORT("Short", 1000),
	MEDIUM("Medium", 2000),
	LONG("Long", 4000);

	private final String label;
	private final long millis;

	FlashLength(String label, long millis)
	{
		this.label = label;
		this.millis = millis;
	}

	/** The length of the flash in milliseconds. */
	public long getMillis()
	{
		return millis;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
