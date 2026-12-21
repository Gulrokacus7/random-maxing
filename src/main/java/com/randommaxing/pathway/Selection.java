package com.randommaxing.pathway;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Skill;

/**
 * A pathway's answer to "which skills?", plus a few optional shaping hints the objective factory
 * applies generically (no pathway logic lives in the factory).
 */
public class Selection
{
	final List<Skill> skills;
	/** Overrides the player's objective type (e.g. Milestone and Completionist pathways). */
	ObjectiveKind forcedKind;
	/** Targets never go above this level (Level Brackets, Completionist, Seasonal chapters). */
	int levelCap = 99;
	/** Scales XP amounts and level counts (Rogue, Boss, Seasonal chapters). */
	double sizeMultiplier = 1.0;
	/** For milestone kinds: 0 = next milestone, 1 = the one after, ... (Boss). */
	int milestoneSkip;
	/** The target is the next level, whatever the size settings say (Next Level). */
	boolean oneLevel;
	/** Flavor text shown above the objective title. */
	String tag;

	public Selection(List<Skill> skills)
	{
		this.skills = new ArrayList<>(skills);
	}

	public List<Skill> getSkills()
	{
		return skills;
	}

	public ObjectiveKind getForcedKind()
	{
		return forcedKind;
	}

	public int getLevelCap()
	{
		return levelCap;
	}

	public double getSizeMultiplier()
	{
		return sizeMultiplier;
	}

	public String getTag()
	{
		return tag;
	}

	Selection kind(ObjectiveKind k)
	{
		this.forcedKind = k;
		return this;
	}

	Selection cap(int level)
	{
		this.levelCap = Math.min(this.levelCap, level);
		return this;
	}

	Selection size(double m)
	{
		this.sizeMultiplier *= m;
		return this;
	}

	Selection skip(int n)
	{
		this.milestoneSkip = n;
		return this;
	}

	Selection tag(String t)
	{
		this.tag = t;
		return this;
	}
}
