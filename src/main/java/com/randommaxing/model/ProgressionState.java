package com.randommaxing.model;

import com.randommaxing.clog.LogObjective;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

/**
 * Everything saved per RuneScape profile (account + world type). Serialized to JSON and stored
 * through RuneLite's RS-profile configuration, so each account keeps its own journey.
 */
public class ProgressionState
{
	public static final int HISTORY_LIMIT = 250;
	public static final int RECENT_LIMIT = 30;

	@Getter
	@Setter
	private Objective current;
	/** Manual mode: the last objective is done and the player has not asked for the next one yet. */
	@Getter
	@Setter
	private boolean awaitingManual;
	private List<CompletedObjective> history = new ArrayList<>();
	@Getter
	@Setter
	private int totalCompleted;
	@Getter
	@Setter
	private long totalObjectiveXp;
	@Getter
	@Setter
	private long totalActiveMillis;
	@Getter
	@Setter
	private int currentStreak;
	private PointsState points;
	@Getter
	@Setter
	private int longestStreak;
	@Getter
	@Setter
	private int rerolls;
	/** Objectives completed per skill, keyed by Skill name. */
	private Map<String, Integer> skillObjectiveCounts = new HashMap<>();
	/** Most recently assigned skills, newest last, keyed by Skill name. */
	private List<String> recentSkills = new ArrayList<>();
	@Getter
	@Setter
	private boolean maxedAnnounced;
	/** False until the first-run setup card has been completed. */
	@Getter
	@Setter
	private boolean setupDone;
	@Getter
	@Setter
	private long startedAt;

	// ---- Added with Progression Pathways. All optional so older saves load unchanged. ----

	/** Active pathway id, or null for Random Roll (the original system, and the default). */
	@Getter
	@Setter
	private String activePathway;
	/** Per-pathway memory, keyed by pathway id. */
	private Map<String, PathwayData> pathwayData = new HashMap<>();
	/** Objectives saved when switching away from a mode, by {@link #slot(String)}; resumed on return. */
	private Map<String, Objective> savedObjectives = new HashMap<>();
	/** CLog Based Skilling goals saved the same way. */
	private Map<String, LogObjective> savedLogGoals = new HashMap<>();
	/** Completed objectives and XP earned per system ("RANDOM_ROLL" or a pathway id). */
	private Map<String, Integer> pathwayCompleted = new HashMap<>();
	private Map<String, Long> pathwayXp = new HashMap<>();
	/** Each skill's XP when the journey began: the "starting XP" for normalized progress. */
	private Map<String, Integer> baselineXp = new HashMap<>();
	/** Objectives swapped out when switching pathways (no streak penalty). */
	@Getter
	@Setter
	private int replaced;

	public List<CompletedObjective> getHistory()
	{
		if (history == null)
		{
			history = new ArrayList<>();
		}
		return history;
	}

	public PointsState getPoints()
	{
		if (points == null)
		{
			points = new PointsState();
		}
		return points;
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

	public Map<String, LogObjective> getSavedLogGoals()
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
		LogObjective l = getSavedLogGoals().get(slot(pathway));
		return l == null ? null : l.getTitle();
	}
}
