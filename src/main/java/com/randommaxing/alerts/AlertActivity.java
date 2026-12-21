package com.randommaxing.alerts;

import net.runelite.api.Skill;

/** An activity Activity Alerts can watch. Each has its own on/off setting. */
public enum AlertActivity
{
	MINING(Skill.MINING, true, 2, false),
	FISHING(Skill.FISHING, true, 2, false),
	WOODCUTTING(Skill.WOODCUTTING, true, 2, false),
	FIREMAKING(Skill.FIREMAKING, false, 4, true),
	COOKING(Skill.COOKING, false, 2, false),
	FLETCHING(Skill.FLETCHING, false, 2, false),
	SMITHING(Skill.SMITHING, false, 3, false),
	CRAFTING(Skill.CRAFTING, false, 2, false),
	HERBLORE(Skill.HERBLORE, false, 2, false),
	/** No skilling animation: watched by XP drops and running between obstacles. */
	AGILITY(Skill.AGILITY, false, 6, true);

	private final Skill skill;
	private final boolean onByDefault;
	/** The shortest wait (game ticks) before an alert, whatever the setting: covers the activity's normal gaps. */
	private final int minTicks;
	/** Walking counts as still doing it (running a course, stepping along a line of fires). */
	private final boolean movingKeepsActive;

	AlertActivity(Skill skill, boolean onByDefault, int minTicks, boolean movingKeepsActive)
	{
		this.skill = skill;
		this.onByDefault = onByDefault;
		this.minTicks = minTicks;
		this.movingKeepsActive = movingKeepsActive;
	}

	public Skill getSkill()
	{
		return skill;
	}

	public boolean isOnByDefault()
	{
		return onByDefault;
	}

	public int getMinTicks()
	{
		return minTicks;
	}

	public boolean isMovingKeepsActive()
	{
		return movingKeepsActive;
	}

	/** Agility has no animation of its own: an XP drop starts it. */
	public boolean isStartedByXp()
	{
		return this == AGILITY;
	}

	public String getLabel()
	{
		String n = name();
		return n.charAt(0) + n.substring(1).toLowerCase();
	}

	/** The activity whose animation this is, or null. */
	public static AlertActivity ofAnimation(int animation)
	{
		return ActivityAnimations.of(animation);
	}

	/** The activity for this skill, or null. */
	public static AlertActivity ofSkill(Skill skill)
	{
		for (AlertActivity a : values())
		{
			if (a.skill == skill)
			{
				return a;
			}
		}
		return null;
	}
}
