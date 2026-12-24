package com.randommaxing.bonus;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Kinds of bonus objective. Farming runs map to a {@link RunType}; more kinds can be added here. */
public enum BonusKind
{
	HERB_RUN(RunType.HERB, "Herb runs", "bonusHerbRuns"),
	TREE_RUN(RunType.TREE, "Tree runs", "bonusTreeRuns"),
	FRUIT_TREE_RUN(RunType.FRUIT_TREE, "Fruit tree runs", "bonusFruitTreeRuns"),
	BIRDHOUSE_RUN(RunType.BIRDHOUSE, "Birdhouse runs", "bonusBirdhouseRuns"),
	/** Hespori is grown: fight it and plant a new seed. */
	HESPORI_RUN(RunType.HESPORI, "Hespori", "bonusHespori"),
	/** The Farming Guild's contracts, followed from the contract and the guild's patches: see {@link FarmContract}. */
	FARM_CONTRACT(null, "Farming contracts", "bonusFarmContracts"),
	/** Farming Guild patches you picked to follow: see {@link GuildPatches}. */
	GUILD_PATCHES(null, "Guild patches", "bonusGuildPatches"),
	/** A short burst of XP in one skill, outside the main objective. */
	SKILL_BURST(null, "XP bursts", "bonusSkillBursts"),
	/** A herb run and a birdhouse run as one, for players who have both on and time them together. */
	FARM_AND_BIRDHOUSE(null, "Herb + birdhouse", "bonusRunsTogether"),
	/** Finish any raid (Chambers of Xeric, Theatre of Blood, Tombs of Amascut). */
	RAID(null, "Raids", "bonusRaids"),
	/** Finish any combat achievement task. */
	COMBAT_TASK(null, "Combat achievements", "bonusCombatTasks"),
	/** Finish a specific quest the account meets the known requirements for. */
	QUEST(null, "Quests", "bonusQuests");

	private final RunType run;
	private final String label;
	/** The plugin setting that turns this kind on. */
	private final String configKey;

	BonusKind(RunType run, String label, String configKey)
	{
		this.run = run;
		this.label = label;
		this.configKey = configKey;
	}

	public String getLabel()
	{
		return label;
	}

	public String getConfigKey()
	{
		return configKey;
	}

	public RunType getRun()
	{
		return run;
	}

	/** Runs (and the herb + birdhouse run) and farming contracts are timed activities; everything else is a random challenge. */
	public BonusCategory getCategory()
	{
		return run != null || this == FARM_AND_BIRDHOUSE || this == FARM_CONTRACT || this == GUILD_PATCHES ? BonusCategory.TIMED : BonusCategory.CHALLENGE;
	}

	/** The runs this kind is made of (empty for challenges and farming contracts). */
	public List<RunType> runs()
	{
		if (this == FARM_AND_BIRDHOUSE)
		{
			return Arrays.asList(RunType.HERB, RunType.BIRDHOUSE);
		}
		return run == null ? Collections.emptyList() : Collections.singletonList(run);
	}

	public static BonusKind forRun(RunType run)
	{
		for (BonusKind k : values())
		{
			if (run != null && k.run == run)
			{
				return k;
			}
		}
		return null;
	}
}
