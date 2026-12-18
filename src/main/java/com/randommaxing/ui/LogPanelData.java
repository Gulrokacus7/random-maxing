package com.randommaxing.ui;

import com.randommaxing.clog.LogMode;
import com.randommaxing.clog.LogProgress;
import com.randommaxing.clog.LogState;
import com.randommaxing.clog.LogStructure;

/** Collection Log information for the panel. The state is a private deep copy; the structure is immutable. */
public final class LogPanelData
{
	public final boolean enabled;
	public final LogMode mode;
	public final boolean skillObjectives;
	/** Null until read from the game cache. */
	public final LogStructure structure;
	public final LogState state;
	/** Progress on the current Collection Log objective, or null. */
	public final LogProgress progress;
	/** Challenge mode: the skill objective's XP is done and it's waiting on the Collection Log part. */
	public final boolean challengeHeld;
	/** Game setting for new-entry notifications (0 = off, -1 = unknown). */
	public final int newItemOption;
	/** A full sync was requested and is waiting for the log's Search to be opened. */
	public final boolean fullSyncArmed;
	/** "Pets required for skill log" setting: when off, pets are shown as optional. */
	public boolean petsRequired;
	public boolean rareRequired;
	/** Current XP in the goal's skill, for CLog Based Skilling (XP backup). */
	public int backupXpNow;

	public LogPanelData(boolean enabled, LogMode mode, boolean skillObjectives, LogStructure structure, LogState state,
		LogProgress progress, boolean challengeHeld, int newItemOption)
	{
		this(enabled, mode, skillObjectives, structure, state, progress, challengeHeld, newItemOption, false);
	}

	public LogPanelData(boolean enabled, LogMode mode, boolean skillObjectives, LogStructure structure, LogState state,
		LogProgress progress, boolean challengeHeld, int newItemOption, boolean fullSyncArmed)
	{
		this.fullSyncArmed = fullSyncArmed;
		this.enabled = enabled;
		this.mode = mode;
		this.skillObjectives = skillObjectives;
		this.structure = structure;
		this.state = state;
		this.progress = progress;
		this.challengeHeld = challengeHeld;
		this.newItemOption = newItemOption;
	}

	public static LogPanelData disabled(boolean skillObjectives)
	{
		return new LogPanelData(false, LogMode.INDEPENDENT, skillObjectives, null, null, null, false, -1);
	}

	/** Whether the current log objective should show on the Home tab. */
	public boolean showOnHome()
	{
		if (!enabled || state == null || state.getCurrent() == null)
		{
			return false;
		}
		return mode != LogMode.INDEPENDENT || state.isPrimary() || !skillObjectives;
	}
}
