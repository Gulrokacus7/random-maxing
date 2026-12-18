package com.randommaxing.clog;

/**
 * The five tabs of the in-game Collection Log, in game order, with the player variables the game
 * uses for each tab's obtained / total counts (the same numbers the log's overview shows).
 */
public enum LogCategory
{
	BOSSES("Bosses", 4613, 4614),
	RAIDS("Raids", 4615, 4616),
	CLUES("Clues", 4617, 4618),
	MINIGAMES("Minigames", 4619, 4620),
	OTHER("Other", 4621, 4622);

	private final String displayName;
	private final int countVarp;
	private final int maxVarp;

	LogCategory(String displayName, int countVarp, int maxVarp)
	{
		this.displayName = displayName;
		this.countVarp = countVarp;
		this.maxVarp = maxVarp;
	}

	public String getDisplayName()
	{
		return displayName;
	}

	public int getCountVarp()
	{
		return countVarp;
	}

	public int getMaxVarp()
	{
		return maxVarp;
	}

	/** Matches the tab name stored in the game cache; falls back to the tab's position. */
	public static LogCategory fromTab(String name, int index)
	{
		for (LogCategory c : values())
		{
			if (c.displayName.equalsIgnoreCase(name))
			{
				return c;
			}
		}
		return index >= 0 && index < values().length ? values()[index] : OTHER;
	}

	public static LogCategory fromName(String name)
	{
		if (name == null)
		{
			return null;
		}
		for (LogCategory c : values())
		{
			if (c.name().equals(name))
			{
				return c;
			}
		}
		return null;
	}
}
