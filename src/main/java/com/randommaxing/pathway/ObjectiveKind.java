package com.randommaxing.pathway;

import com.randommaxing.model.ObjectiveType;

/** HOW MUCH a pathway objective asks for. Independent of which skills a pathway picks. */
public enum ObjectiveKind
{
	FIXED_XP("Fixed XP", ObjectiveType.FIXED_XP),
	RANDOM_XP("Random XP range", ObjectiveType.XP_RANGE),
	FIXED_LEVELS("Fixed levels", ObjectiveType.FIXED_LEVELS),
	RANDOM_LEVELS("Random levels", ObjectiveType.LEVELS),
	NEXT_MILESTONE("Next milestone", ObjectiveType.MILESTONE),
	RANDOM_MILESTONE("Random milestone", ObjectiveType.RANDOM_MILESTONE),
	MULTI_SKILL_XP("Multi-skill XP", ObjectiveType.MULTI_SKILL);

	private final String label;
	private final ObjectiveType type;

	ObjectiveKind(String label, ObjectiveType type)
	{
		this.label = label;
		this.type = type;
	}

	public ObjectiveType getType()
	{
		return type;
	}

	public boolean isXp()
	{
		return this == FIXED_XP || this == RANDOM_XP || this == MULTI_SKILL_XP;
	}

	public boolean isLevels()
	{
		return this == FIXED_LEVELS || this == RANDOM_LEVELS;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
