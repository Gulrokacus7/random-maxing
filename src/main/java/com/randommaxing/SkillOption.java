package com.randommaxing;

import java.util.EnumSet;
import java.util.Set;
import net.runelite.api.Skill;

/** Trainable skills as a config list choice (net.runelite.api.Skill also lists Overall). */
public enum SkillOption
{
	ATTACK(Skill.ATTACK),
	DEFENCE(Skill.DEFENCE),
	STRENGTH(Skill.STRENGTH),
	HITPOINTS(Skill.HITPOINTS),
	RANGED(Skill.RANGED),
	PRAYER(Skill.PRAYER),
	MAGIC(Skill.MAGIC),
	COOKING(Skill.COOKING),
	WOODCUTTING(Skill.WOODCUTTING),
	FLETCHING(Skill.FLETCHING),
	FISHING(Skill.FISHING),
	FIREMAKING(Skill.FIREMAKING),
	CRAFTING(Skill.CRAFTING),
	SMITHING(Skill.SMITHING),
	MINING(Skill.MINING),
	HERBLORE(Skill.HERBLORE),
	AGILITY(Skill.AGILITY),
	THIEVING(Skill.THIEVING),
	SLAYER(Skill.SLAYER),
	FARMING(Skill.FARMING),
	RUNECRAFT(Skill.RUNECRAFT),
	HUNTER(Skill.HUNTER),
	CONSTRUCTION(Skill.CONSTRUCTION),
	SAILING(Skill.SAILING);

	private final Skill skill;

	SkillOption(Skill skill)
	{
		this.skill = skill;
	}

	public Skill getSkill()
	{
		return skill;
	}

	public static Set<Skill> toSkills(Set<SkillOption> options)
	{
		Set<Skill> out = EnumSet.noneOf(Skill.class);
		if (options != null)
		{
			for (SkillOption o : options)
			{
				out.add(o.skill);
			}
		}
		return out;
	}

	@Override
	public String toString()
	{
		return skill.getName();
	}
}
