package com.randommaxing.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/** Skill constants and XP helpers shared by the engine and the UI. */
public final class Skills
{
	/** Level that counts as maxed for this plugin. */
	public static final int MAX_LEVEL = 99;
	/** XP needed for level 99 (13,034,431). Objectives never target more than this. */
	public static final int MAX_XP = Experience.getXpForLevel(MAX_LEVEL);

	/** Every trainable skill the client knows about, in skill-guide order (no OVERALL). */
	public static final List<Skill> TRAINABLE;

	static
	{
		List<Skill> list = new ArrayList<>();
		for (Skill s : Skill.values())
		{
			if (!"OVERALL".equals(s.name()))
			{
				list.add(s);
			}
		}
		TRAINABLE = Collections.unmodifiableList(list);
	}

	private Skills()
	{
	}

	public static int xp(Map<Skill, Integer> xp, Skill skill)
	{
		Integer v = xp.get(skill);
		return v == null ? 0 : v;
	}

	public static int level(int xp)
	{
		return Math.min(MAX_LEVEL, Experience.getLevelForXp(Math.max(0, xp)));
	}

	public static int xpForLevel(int level)
	{
		return Experience.getXpForLevel(Math.max(1, Math.min(MAX_LEVEL, level)));
	}

	public static int xpToMax(int xp)
	{
		return Math.max(0, MAX_XP - xp);
	}

	/** Combat skills that are optional (Prayer and Slayer are not in this set). */
	public static final java.util.Set<Skill> COMBAT = java.util.Collections.unmodifiableSet(java.util.EnumSet.of(
		Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.HITPOINTS, Skill.RANGED, Skill.MAGIC));

	/** The game's XP limit per skill. */
	public static final int XP_CAP = 200_000_000;

	public static boolean isMaxed(int xp)
	{
		return xp >= MAX_XP;
	}

	/** "RUNECRAFT" -> "Runecraft". */
	/** 2000 -> "2k", 12500 -> "12.5k", 1500000 -> "1.5M". */
	public static String shortXp(int xp)
	{
		if (xp >= 1_000_000)
		{
			return trim(xp / 1_000_000.0) + "M";
		}
		if (xp >= 1_000)
		{
			return trim(xp / 1_000.0) + "k";
		}
		return String.valueOf(xp);
	}

	private static String trim(double v)
	{
		return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 10) / 10.0);
	}

	public static String displayName(Skill skill)
	{
		return skill.getName();
	}
}
