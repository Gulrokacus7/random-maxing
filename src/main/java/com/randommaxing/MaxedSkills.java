package com.randommaxing;

/** Whether skills already at 99 can be assigned (their objectives then count XP towards 200M). */
public enum MaxedSkills
{
	OFF("Off"),
	ALL("All maxed skills"),
	CHOSEN("Only the chosen skills");

	private final String label;

	MaxedSkills(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
