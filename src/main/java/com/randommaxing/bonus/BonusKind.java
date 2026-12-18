package com.randommaxing.bonus;

/** Kinds of bonus objective. Farming runs map to a {@link RunType}; more kinds can be added here. */
public enum BonusKind
{
	HERB_RUN(RunType.HERB, "Herb runs", "bonusHerbRuns"),
	TREE_RUN(RunType.TREE, "Tree runs", "bonusTreeRuns"),
	FRUIT_TREE_RUN(RunType.FRUIT_TREE, "Fruit tree runs", "bonusFruitTreeRuns"),
	BIRDHOUSE_RUN(RunType.BIRDHOUSE, "Birdhouse runs", "bonusBirdhouseRuns"),
	/** Hespori is grown: fight it and plant a new seed. */
	HESPORI_RUN(RunType.HESPORI, "Hespori", "bonusHespori"),
	/** A short burst of XP in one skill, outside the main objective. */
	SKILL_BURST(null, "XP bursts", "bonusSkillBursts"),
	/** A herb run and a birdhouse run together. */
	FARM_AND_BIRDHOUSE(null, "Herb + birdhouse (together)", "bonusFarmAndBirdhouse"),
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

	/** Runs (and the herb + birdhouse run) are timed activities; everything else is a random challenge. */
	public BonusCategory getCategory()
	{
		return run != null || this == FARM_AND_BIRDHOUSE ? BonusCategory.TIMED : BonusCategory.CHALLENGE;
	}

	/** The runs this kind is made of (empty for challenges). */
	public java.util.List<RunType> runs()
	{
		if (this == FARM_AND_BIRDHOUSE)
		{
			return java.util.Arrays.asList(RunType.HERB, RunType.BIRDHOUSE);
		}
		return run == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(run);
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
