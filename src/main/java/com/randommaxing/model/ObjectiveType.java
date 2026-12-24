package com.randommaxing.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The kind of objective that was generated. Shown in the UI and history. */
@RequiredArgsConstructor
public enum ObjectiveType
{
	FIXED_XP("Fixed XP"),
	XP_RANGE("Random XP"),
	LEVELS("Levels"),
	MILESTONE("Milestone"),
	CHALLENGE("Challenge"),
	// Added for Progression Pathways (Random Roll never produces these).
	FIXED_LEVELS("Fixed levels"),
	RANDOM_MILESTONE("Random milestone"),
	MULTI_SKILL("Multi-skill XP");

	@Getter
	private final String label;
}
