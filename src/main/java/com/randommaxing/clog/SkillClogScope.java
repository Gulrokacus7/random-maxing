package com.randommaxing.clog;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What a CLog Based Skilling goal accepts. */
@RequiredArgsConstructor
public enum SkillClogScope
{
	ANY_IN_SKILL("Any clog from the skill",
		"Any missing Firemaking clog counts, from Wintertodt, Shades of Mort'ton or anywhere else."),
	ONE_ACTIVITY("Clogs from one activity",
		"Each goal picks one activity. If it's Wintertodt, a pyromancer piece counts, but a Shades of Mort'ton clog doesn't.");

	private final String label;
	/** A Firemaking example of what counts. */
	@Getter
	private final String example;

	@Override
	public String toString()
	{
		return label;
	}
}
