package com.randommaxing.alerts;

/** How loud an activity alert plays. */
public enum AlertVolume
{
	QUIET("Quiet", 25),
	MEDIUM("Medium", 50),
	LOUD("Loud", 75),
	FULL("Full", 100);

	private final String label;
	private final int percent;

	AlertVolume(String label, int percent)
	{
		this.label = label;
		this.percent = percent;
	}

	/** The volume as a percentage of full. */
	public int getPercent()
	{
		return percent;
	}

	/** Gain in decibels for RuneLite's AudioPlayer: 20 * log10(percent / 100.0), as a float. FULL = 0. */
	public float getGainDb()
	{
		return (float) (20 * Math.log10(percent / 100.0));
	}

	@Override
	public String toString()
	{
		return label;
	}
}
