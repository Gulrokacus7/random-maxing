package com.randommaxing.bonus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The two independent bonus systems. */
@RequiredArgsConstructor
public enum BonusCategory
{
	/** Farming and birdhouse runs, offered by their timers whenever they are ready. */
	TIMED("Timed activity"),
	/** Quests, raids, combat achievements and XP bursts, offered now and then by chance. */
	CHALLENGE("Random challenge");

	@Getter
	private final String label;
}
