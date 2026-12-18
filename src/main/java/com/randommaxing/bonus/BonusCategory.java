package com.randommaxing.bonus;

/** The two independent bonus systems. */
public enum BonusCategory
{
	/** Farming and birdhouse runs, offered by their timers whenever they are ready. */
	TIMED("Timed activity"),
	/** Quests, raids, combat achievements and XP bursts, offered now and then by chance. */
	CHALLENGE("Random challenge");

	private final String label;

	BonusCategory(String label)
	{
		this.label = label;
	}

	public String getLabel()
	{
		return label;
	}
}
