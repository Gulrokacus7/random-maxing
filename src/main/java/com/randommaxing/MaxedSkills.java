package com.randommaxing;

import lombok.RequiredArgsConstructor;

/** Whether skills already at 99 can be assigned (their objectives then count XP towards 200M). */
@RequiredArgsConstructor
public enum MaxedSkills
{
	OFF("Off"),
	ALL("All maxed skills"),
	CHOSEN("Only the chosen skills");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
