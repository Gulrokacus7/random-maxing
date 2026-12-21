package com.randommaxing.alerts;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** The Activity Alerts settings an alert decision needs. */
public final class AlertSettings
{
	/** The ON/OFF pill on the progress box. Only the player changes it. */
	public final boolean master;
	public final Set<AlertActivity> enabled;
	public final boolean sound;
	public final boolean flash;
	/** Only alert while RuneLite isn't the focused window. */
	public final boolean onlyUnfocused;

	public AlertSettings(boolean master, Set<AlertActivity> enabled, boolean sound, boolean flash, boolean onlyUnfocused)
	{
		this.master = master;
		this.enabled = Collections.unmodifiableSet(enabled.isEmpty() ? EnumSet.noneOf(AlertActivity.class) : EnumSet.copyOf(enabled));
		this.sound = sound;
		this.flash = flash;
		this.onlyUnfocused = onlyUnfocused;
	}
}
