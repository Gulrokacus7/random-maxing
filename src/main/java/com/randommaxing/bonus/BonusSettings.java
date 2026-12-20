package com.randommaxing.bonus;

import java.util.EnumSet;
import java.util.Set;

/** Plain snapshot of the bonus objective settings. Timed activities and random challenges are switched separately. */
public class BonusSettings
{
	/** Timed activities (farm and birdhouse runs) on. */
	public boolean timed;
	/** Random challenges (quests, raids, combat achievements, XP bursts) on. */
	public boolean challenges;
	/** Kinds turned on (each still needs its system's switch). */
	public Set<BonusKind> kinds = EnumSet.allOf(BonusKind.class);

	// ---- timed activities
	/** Plantings this close together are one run (minutes). */
	public int groupingMinutes = 30;
	public int herbPatches = 5;
	public int treePatches = 4;
	public int fruitTreePatches = 4;
	public int birdhouses = 4;
	/** Farming Guild patches to follow. */
	public Set<GuildCrops.Patch> guildPatches = EnumSet.noneOf(GuildCrops.Patch.class);
	/** The ones to bring up each time they're full again; the others only when newly grown. */
	public Set<GuildCrops.Patch> guildRegrow = GuildPatches.REGROWS;
	/** Contracts wait and come up beside a run instead of by themselves. */
	public boolean contractWithRuns;
	/** Guild patches wait and come up beside a run instead of by themselves. */
	public boolean guildWithRuns = true;

	// ---- random challenges
	/** Roll when a main objective reaches halfway. */
	public boolean midway = true;
	/** Roll when a new main objective starts. */
	public boolean between = true;
	/** Chance (0-100) that a roll brings a challenge. */
	public int chance = 25;
	/** Minutes after a challenge is offered or snoozed before another can be. */
	public int cooldownMinutes = 20;

	/** "How often" from 1 (rare) to 10 (often): chance per roll (%) and minutes between challenges. */
	static final int[] FREQ_CHANCE = {5, 10, 15, 20, 25, 35, 45, 55, 70, 85};
	static final int[] FREQ_COOLDOWN = {60, 50, 40, 30, 20, 15, 12, 10, 7, 5};

	/** Sets the chance and cooldown from a 1-10 "how often" level (5 = 25% and 20 minutes). */
	public void setFrequency(int level)
	{
		int i = Math.max(1, Math.min(10, level)) - 1;
		chance = FREQ_CHANCE[i];
		cooldownMinutes = FREQ_COOLDOWN[i];
	}

	/** A word for a 1-10 "how often" level. */
	public static String frequencyWord(int level)
	{
		return level <= 2 ? "Rarely" : level <= 4 ? "Now and then" : level <= 6 ? "Sometimes" : level <= 8 ? "Often" : "Very often";
	}
	/**
	 * XP burst size: the burst uses the skill's level range from the shared table with its top cut to
	 * this percent (the bottom stays), so bursts are shorter than main objectives.
	 */
	public int burstSize = 25;
	/** XP amounts by level; bursts take a share of them. */
	public com.randommaxing.engine.XpTable xpTable = com.randommaxing.engine.XpTable.DEFAULT;

	/** The kind is on and its system is on. */
	public boolean allows(BonusKind k)
	{
		// Timing them together only means something with both on.
		return kinds.contains(k) && (k != BonusKind.FARM_AND_BIRDHOUSE || (kinds.contains(BonusKind.HERB_RUN) && kinds.contains(BonusKind.BIRDHOUSE_RUN)))
			&& (k.getCategory() == BonusCategory.TIMED ? timed : challenges);
	}

	public boolean anyOn()
	{
		return timed || challenges;
	}

	public long groupingMs()
	{
		return Math.max(1, groupingMinutes) * 60_000L;
	}

	/**
	 * Patches a run asks for: your setting, or (setting 0, "learn") the most you've planted in one run.
	 * 0 = not known yet: the run asks you to plant all your patches and counts up.
	 */
	public int patchesFor(RunType t, BonusState st)
	{
		int set = patchesFor(t);
		return Math.min(max(t), set > 0 ? set : st.getPatchesKnown().getOrDefault(t.name(), 0));
	}

	/**
	 * You planted more in this run than your number: returns the new number (to save as your setting),
	 * or 0 if you haven't gone over.
	 */
	public int wentOver(RunType t, BonusState st)
	{
		int planted = Math.min(max(t), st.getRunCount().getOrDefault(t.name(), 0));
		int said = patchesFor(t);
		return said > 0 && planted > said ? planted : 0;
	}

	/** The most there can be: 10 herb, 7 tree, 7 fruit tree patches (OSRS Wiki), 4 birdhouse spots, 1 Hespori. */
	public static int max(RunType t)
	{
		switch (t)
		{
			case HERB:
				return 10;
			case TREE:
			case FRUIT_TREE:
				return 7;
			case BIRDHOUSE:
				return 4;
			case HESPORI:
			default:
				return 1;
		}
	}

	public int patchesFor(RunType t)
	{
		switch (t)
		{
			case HERB:
				return herbPatches;
			case TREE:
				return treePatches;
			case BIRDHOUSE:
				return Math.min(4, birdhouses);
			case HESPORI:
				return 1;
			case FRUIT_TREE:
			default:
				return fruitTreePatches;
		}
	}
}
