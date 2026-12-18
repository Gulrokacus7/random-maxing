package com.randommaxing.pathway;

/** What happens to the active objective when the player switches system or pathway. */
public enum SwitchMode
{
	/** Keep working on it; the new pathway takes over once it's completed. */
	KEEP,
	/** Swap it for a new objective from the new pathway now. No streak penalty. */
	REPLACE,
	/** Save it with the mode being left; it comes back when you switch back. No streak penalty. */
	SAVE,
	/** Abandon it: counts as a skip (streak resets, Rogue penalty / Boss chain apply). */
	ABANDON
}
