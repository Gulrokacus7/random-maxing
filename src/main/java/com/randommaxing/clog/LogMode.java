package com.randommaxing.clog;

/** How Collection Log progression fits alongside skill objectives. */
public enum LogMode
{
	INDEPENDENT("Independent", "Your log is tracked, but no log goals are given unless you ask for one on the Log tab."),
	SECONDARY("Secondary goal", "A log goal always runs alongside your skill objective, as an extra you can work on."),
	COMBINED("Combined", "Each new objective is either a skill objective or a log goal."),
	CHALLENGE("Challenge", "Every skill objective also needs a log goal done before it counts as complete.");

	private final String label;
	private final String description;

	LogMode(String label, String description)
	{
		this.label = label;
		this.description = description;
	}

	public String getDescription()
	{
		return description;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
