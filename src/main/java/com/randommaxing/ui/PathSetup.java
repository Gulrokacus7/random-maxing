package com.randommaxing.ui;

import com.randommaxing.MaxedSkills;
import java.util.EnumSet;
import java.util.Set;
import net.runelite.api.Skill;

/** The choices on a pathway's Setup section (combat and 99s). Copied before editing. */
public final class PathSetup
{
	public boolean includeCombat;
	/** Each skill's own Enabled skills checkbox (combat ones only count while includeCombat is on). */
	public Set<Skill> skills = EnumSet.allOf(Skill.class);
	public MaxedSkills maxed = MaxedSkills.OFF;
	public Set<Skill> maxedChosen = EnumSet.noneOf(Skill.class);
	/** CLog Based Skilling has its own 99 rule (clogs, not XP). */
	public MaxedSkills clogMaxed = MaxedSkills.OFF;
	public Set<Skill> clogChosen = EnumSet.noneOf(Skill.class);

	public PathSetup copy()
	{
		PathSetup c = new PathSetup();
		c.includeCombat = includeCombat;
		c.skills = skills.isEmpty() ? EnumSet.noneOf(Skill.class) : EnumSet.copyOf(skills);
		c.maxed = maxed;
		c.maxedChosen = maxedChosen.isEmpty() ? EnumSet.noneOf(Skill.class) : EnumSet.copyOf(maxedChosen);
		c.clogMaxed = clogMaxed;
		c.clogChosen = clogChosen.isEmpty() ? EnumSet.noneOf(Skill.class) : EnumSet.copyOf(clogChosen);
		return c;
	}
}
