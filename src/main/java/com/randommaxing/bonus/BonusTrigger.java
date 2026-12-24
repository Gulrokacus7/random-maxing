package com.randommaxing.bonus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Why a bonus objective was offered. */
@RequiredArgsConstructor
public enum BonusTrigger
{
	/** Random challenge: the main objective reached its halfway point. */
	MIDWAY("Halfway through"),
	/** Random challenge: a main objective was finished and a new one starts (name kept for old saves). */
	BETWEEN("New objective"),
	/** Timed activity: a run finished growing. */
	READY("Run ready");

	@Getter
	private final String label;
}
