package com.randommaxing.ui;

import com.randommaxing.model.ProgressionState;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * Immutable view of plugin state, built on the client thread and read on the Swing thread. The
 * state object is a private deep copy.
 */
public final class PanelSnapshot
{
	public final boolean loggedIn;
	public final Map<Skill, Integer> xp;
	public final ProgressionState state;
	/** Logged-in time on the current objective that hasn't been flushed into it yet. */
	public final long liveMillis;
	public final Set<Skill> enabledSkills;
	public final boolean noneEligible;
	public final boolean autoNext;
	public final boolean maxed;
	/** Pathway data; null when logged out. */
	public final PathPanelData paths;
	public final boolean showXpRate;
	/** Collection Log data; never null when logged in. */
	public final LogPanelData log;
	/** Bonus objectives; null when off or logged out. */
	public BonusPanelData bonus;
	/** Set while the first-run setup hasn't been completed. */
	public FirstRun firstRun;
	/** Your current choices as a setup draft (for Change path); always filled when logged in. */
	public FirstRun setupDraft;
	/** Set when CLog Based Skilling has nothing left to assign. */
	public ClogDoneData clogDone;
	/** 0 = test mode not available (normal client), 1 = available, 2 = running. */
	public int testMode;

	public PanelSnapshot(Map<Skill, Integer> xp, ProgressionState state, long liveMillis, Set<Skill> enabledSkills,
		boolean noneEligible, boolean autoNext, boolean maxed, PathPanelData paths, boolean showXpRate)
	{
		this(xp, state, liveMillis, enabledSkills, noneEligible, autoNext, maxed, paths, showXpRate, LogPanelData.disabled(true));
	}

	public PanelSnapshot(Map<Skill, Integer> xp, ProgressionState state, long liveMillis, Set<Skill> enabledSkills,
		boolean noneEligible, boolean autoNext, boolean maxed, PathPanelData paths, boolean showXpRate, LogPanelData log)
	{
		this.log = log;
		this.paths = paths;
		this.showXpRate = showXpRate;
		this.loggedIn = true;
		this.xp = Collections.unmodifiableMap(new EnumMap<>(xp));
		this.state = state;
		this.liveMillis = liveMillis;
		this.enabledSkills = Collections.unmodifiableSet(enabledSkills.isEmpty() ? EnumSet.noneOf(Skill.class) : EnumSet.copyOf(enabledSkills));
		this.noneEligible = noneEligible;
		this.autoNext = autoNext;
		this.maxed = maxed;
	}

	private PanelSnapshot()
	{
		this.loggedIn = false;
		this.xp = Collections.emptyMap();
		this.state = null;
		this.liveMillis = 0;
		this.enabledSkills = Collections.emptySet();
		this.noneEligible = false;
		this.autoNext = true;
		this.maxed = false;
		this.paths = null;
		this.showXpRate = false;
		this.log = null;
	}

	public static PanelSnapshot loggedOut()
	{
		return new PanelSnapshot();
	}

	/**
	 * XP per hour on the active objective: XP gained since assignment over logged-in time on it.
	 * Returns 0 until at least a minute has been spent, so early numbers don't swing wildly.
	 */
	public long xpPerHour()
	{
		long millis = currentObjectiveMillis();
		if (state == null || state.getCurrent() == null || millis < 60_000)
		{
			return 0;
		}
		long gained = state.getCurrent().getProgressXp(xp);
		return Math.round(gained * 3_600_000.0 / millis);
	}

	/** Estimated logged-in time left at the current XP/hr, or -1 if unknown. */
	public long millisToFinish()
	{
		long rate = xpPerHour();
		if (rate <= 0)
		{
			return -1;
		}
		long remaining = state.getCurrent().getRequiredXp(xp) - state.getCurrent().getProgressXp(xp);
		return Math.round(Math.max(0, remaining) * 3_600_000.0 / rate);
	}

	/** Time spent on the active objective, including the live (unflushed) stretch. */
	public long currentObjectiveMillis()
	{
		if (state == null || state.getCurrent() == null)
		{
			return 0;
		}
		return state.getCurrent().getActiveMillis() + liveMillis;
	}
}
