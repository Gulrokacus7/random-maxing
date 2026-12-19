package com.randommaxing.bonus;

/** Where a bonus objective shows on the game screen. */
public enum BonusBoxMode
{
	TOGETHER("Progress box"),
	SEPARATE("Its own box"),
	OFF("Don't show");

	private final String label;

	BonusBoxMode(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
