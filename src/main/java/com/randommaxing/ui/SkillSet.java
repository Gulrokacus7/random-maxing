package com.randommaxing.ui;

import java.util.EnumSet;
import java.util.Set;
import net.runelite.api.Skill;

/** A list of skills being saved as a setting. */
public final class SkillSet
{
	public final Set<Skill> skills;

	SkillSet(Set<Skill> skills)
	{
		this.skills = skills.isEmpty() ? EnumSet.noneOf(Skill.class) : EnumSet.copyOf(skills);
	}
}
