package com.randommaxing.bonus;

/** What the player can do with the bonus objective on show (completing it is detected from the game). */
public enum BonusAction
{
	/** Not now: timed activities come back after one growth cycle, challenges go back to the random pool. */
	SNOOZE,
	/** Hide it until the current main objective is done and a new one starts. */
	IGNORE_FOR_OBJECTIVE,
	/** Hide it until the next login (kept in memory only, never saved). */
	IGNORE_FOR_SESSION
}
