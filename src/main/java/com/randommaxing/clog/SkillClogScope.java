package com.randommaxing.clog;

/** What a CLog Based Skilling goal accepts. */
public enum SkillClogScope
{
	ANY_IN_SKILL("Any clog from the skill",
		"Any missing Firemaking clog counts, from Wintertodt, Shades of Mort'ton or anywhere else."),
	ONE_ACTIVITY("Clogs from one activity",
		"Each goal picks one activity. If it's Wintertodt, a pyromancer piece counts, but a Shades of Mort'ton clog doesn't.");

	private final String label;
	private final String example;

	SkillClogScope(String label, String example)
	{
		this.label = label;
		this.example = example;
	}

	/** A Firemaking example of what counts. */
	public String getExample()
	{
		return example;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
