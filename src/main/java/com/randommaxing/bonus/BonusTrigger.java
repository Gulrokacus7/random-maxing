package com.randommaxing.bonus;

/** Why a bonus objective was offered. */
public enum BonusTrigger
{
	/** Random challenge: the main objective reached its halfway point. */
	MIDWAY("Halfway through"),
	/** Random challenge: a main objective was finished and a new one starts (name kept for old saves). */
	BETWEEN("New objective"),
	/** Timed activity: a run finished growing. */
	READY("Run ready");

	private final String label;

	BonusTrigger(String label)
	{
		this.label = label;
	}

	public String getLabel()
	{
		return label;
	}
}
