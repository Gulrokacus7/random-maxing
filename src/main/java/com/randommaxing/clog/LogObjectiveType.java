package com.randommaxing.clog;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Kinds of Collection Log objective. */
@RequiredArgsConstructor
@Getter
public enum LogObjectiveType
{
	NEW_ANY("New entry", false),
	NEW_MULTI("New entries", false),
	NEW_IN_CATEGORY("Category unique", false),
	NEW_SKILLING("Skilling item", true),
	NEW_FROM_PAGE("Activity unique", true),
	COMPLETE_PAGE("Complete a collection", true),
	COMPLETE_CATEGORY("Complete a tab", false),
	/** From the CLog Based Skilling pathway: one new item from a skill's activity (only its listed items count). */
	SKILL_CLOG("Skilling clog", true);

	private final String label;
	/** Measured from individual confirmed items rather than the game's counts. */
	private final boolean itemLevel;
}
