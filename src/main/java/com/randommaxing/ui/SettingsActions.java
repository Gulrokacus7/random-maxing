package com.randommaxing.ui;

import com.randommaxing.bonus.RunType;
import com.randommaxing.loadout.Loadout;

/** What the Settings tab can do. Called on the Swing thread. */
public interface SettingsActions
{
	SettingsActions NONE = new SettingsActions()
	{
	};

	/** Saves one setting (config key, value). */
	default void set(String key, Object value)
	{
	}

	/** The run is ready in this many minutes (0 = now). */
	default void readyIn(RunType run, int minutes)
	{
	}

	/** You just did the run: its timer starts over. */
	default void justDone(RunType run)
	{
	}

	/** Forget the run's timer until you next plant. */
	default void clearTimer(RunType run)
	{
	}

	/** Saves an edited bank loadout. */
	default void saveLoadout(Loadout edited)
	{
	}

	default void deleteLoadout(String id)
	{
	}

	/** Plays the chosen alert sound. */
	default void testAlertSound()
	{
	}

	/** Flashes the screen the chosen way. */
	default void testAlertFlash()
	{
	}
}
