package com.randommaxing.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything saved per RuneScape profile (account + world type). Serialized to JSON and stored
 * through RuneLite's RS-profile configuration, so each account keeps its own journey.
 */
public class ProgressionState
{
	public static final int HISTORY_LIMIT = 250;
	public static final int RECENT_LIMIT = 30;

	private Objective current;
	/** Manual mode: the last objective is done and the player has not asked for the next one yet. */
	private boolean awaitingManual;
	private List<CompletedObjective> history = new ArrayList<>();
	private int totalCompleted;
	private long totalObjectiveXp;
	private long totalActiveMillis;
	private int currentStreak;
	private PointsState points;
	private int longestStreak;
	private int rerolls;
	/** Objectives completed per skill, keyed by Skill name. */
	private Map<String, Integer> skillObjectiveCounts = new HashMap<>();
	/** Most recently assigned skills, newest last, keyed by Skill name. */
	private List<String> recentSkills = new ArrayList<>();
	private boolean maxedAnnounced;
	/** False until the first-run setup card has been completed. */
	private boolean setupDone;
	private long startedAt;

	// ---- Added with Progression Pathways. All optional so older saves load unchanged. ----

	/** Active pathway id, or null for Random Roll (the original system, and the default). */
	private String activePathway;
	/** Per-pathway memory, keyed by pathway id. */
	private Map<String, PathwayData> pathwayData = new HashMap<>();
	/** Objectives saved when switching away from a mode, by {@link #slot(String)}; resumed on return. */
	private Map<String, Objective> savedObjectives = new HashMap<>();
	/** CLog Based Skilling goals saved the same way. */
	private Map<String, com.randommaxing.clog.LogObjective> savedLogGoals = new HashMap<>();
	/** Completed objectives and XP earned per system ("RANDOM_ROLL" or a pathway id). */
	private Map<String, Integer> pathwayCompleted = new HashMap<>();
	private Map<String, Long> pathwayXp = new HashMap<>();
	/** Each skill's XP when the journey began: the "starting XP" for normalized progress. */
	private Map<String, Integer> baselineXp = new HashMap<>();
	/** Objectives swapped out when switching pathways (no streak penalty). */
	private int replaced;

	public Objective getCurrent()
	{
		return current;
	}

	public void setCurrent(Objective current)
	{
		this.current = current;
	}

	public boolean isAwaitingManual()
	{
		return awaitingManual;
	}

	public void setAwaitingManual(boolean awaitingManual)
	{
		this.awaitingManual = awaitingManual;
	}

	public List<CompletedObjective> getHistory()
	{
		if (history == null)
		{
			history = new ArrayList<>();
		}
		return history;
	}

	public int getTotalCompleted()
	{
		return totalCompleted;
	}

	public void setTotalCompleted(int totalCompleted)
	{
		this.totalCompleted = totalCompleted;
	}

	public long getTotalObjectiveXp()
	{
		return totalObjectiveXp;
	}

	public void setTotalObjectiveXp(long totalObjectiveXp)
	{
		this.totalObjectiveXp = totalObjectiveXp;
	}

	public long getTotalActiveMillis()
	{
		return totalActiveMillis;
	}

	public void setTotalActiveMillis(long totalActiveMillis)
	{
		this.totalActiveMillis = totalActiveMillis;
	}

	public PointsState getPoints()
	{
		if (points == null)
		{
			points = new PointsState();
		}
		return points;
	}

	public int getCurrentStreak()
	{
		return currentStreak;
	}

	public void setCurrentStreak(int currentStreak)
	{
		this.currentStreak = currentStreak;
	}

	public int getLongestStreak()
	{
		return longestStreak;
	}

	public void setLongestStreak(int longestStreak)
	{
		this.longestStreak = longestStreak;
	}

	public int getRerolls()
	{
		return rerolls;
	}

	public void setRerolls(int rerolls)
	{
		this.rerolls = rerolls;
	}

	public Map<String, Integer> getSkillObjectiveCounts()
	{
		if (skillObjectiveCounts == null)
		{
			skillObjectiveCounts = new HashMap<>();
		}
		return skillObjectiveCounts;
	}

	public List<String> getRecentSkills()
	{
		if (recentSkills == null)
		{
			recentSkills = new ArrayList<>();
		}
		return recentSkills;
	}

	public boolean isSetupDone()
	{
		return setupDone;
	}

	public void setSetupDone(boolean setupDone)
	{
		this.setupDone = setupDone;
	}

	public boolean isMaxedAnnounced()
	{
		return maxedAnnounced;
	}

	public void setMaxedAnnounced(boolean maxedAnnounced)
	{
		this.maxedAnnounced = maxedAnnounced;
	}

	public String getActivePathway()
	{
		return activePathway;
	}

	public void setActivePathway(String activePathway)
	{
		this.activePathway = activePathway;
	}

	public Map<String, PathwayData> getPathwayData()
	{
		if (pathwayData == null)
		{
			pathwayData = new HashMap<>();
		}
		return pathwayData;
	}

	public PathwayData dataFor(String pathwayId)
	{
		return getPathwayData().computeIfAbsent(pathwayId, k -> new PathwayData());
	}

	public Map<String, Integer> getPathwayCompleted()
	{
		if (pathwayCompleted == null)
		{
			pathwayCompleted = new HashMap<>();
		}
		return pathwayCompleted;
	}

	public Map<String, Long> getPathwayXp()
	{
		if (pathwayXp == null)
		{
			pathwayXp = new HashMap<>();
		}
		return pathwayXp;
	}

	public Map<String, Integer> getBaselineXp()
	{
		if (baselineXp == null)
		{
			baselineXp = new HashMap<>();
		}
		return baselineXp;
	}

	public int getReplaced()
	{
		return replaced;
	}

	public void setReplaced(int replaced)
	{
		this.replaced = replaced;
	}

	public long getStartedAt()
	{
		return startedAt;
	}

	public void setStartedAt(long startedAt)
	{
		this.startedAt = startedAt;
	}

	/** The save slot for a mode: its pathway id, or RANDOM_ROLL. */
	public static String slot(String pathway)
	{
		return pathway == null ? "RANDOM_ROLL" : pathway;
	}

	public Map<String, Objective> getSavedObjectives()
	{
		if (savedObjectives == null)
		{
			savedObjectives = new HashMap<>();
		}
		return savedObjectives;
	}

	public Map<String, com.randommaxing.clog.LogObjective> getSavedLogGoals()
	{
		if (savedLogGoals == null)
		{
			savedLogGoals = new HashMap<>();
		}
		return savedLogGoals;
	}

	/** Title of what's saved for this mode, or null. */
	public String savedTitle(String pathway)
	{
		Objective o = getSavedObjectives().get(slot(pathway));
		if (o != null)
		{
			return o.getTitle();
		}
		com.randommaxing.clog.LogObjective l = getSavedLogGoals().get(slot(pathway));
		return l == null ? null : l.getTitle();
	}
}
