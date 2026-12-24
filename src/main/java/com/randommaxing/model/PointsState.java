package com.randommaxing.model;

import java.util.*;
import lombok.Getter;
import lombok.Setter;

/** The points score: total, where it came from, totals per day and the latest gains. */
public class PointsState
{
	public static final int LOG_LIMIT = 30;

	/** Everything ever earned: the score. */
	@Getter
	@Setter
	private int earned;
	/** Points per source (PointsEngine.Source names); null in saves from before sources were kept. */
	private Map<String, Integer> sources;
	/** Points per day (yyyy-MM-dd), the latest ones. */
	private TreeMap<String, Integer> days;
	/** The day with the most points (yyyy-MM-dd), or null. */
	@Getter
	private String bestDay;
	@Getter
	private int bestDayPoints;
	private List<PointsEntry> log = new ArrayList<>();

	public boolean hasSources()
	{
		return sources != null;
	}

	public Map<String, Integer> getSources()
	{
		if (sources == null)
		{
			sources = new HashMap<>();
		}
		return sources;
	}

	public TreeMap<String, Integer> getDays()
	{
		if (days == null)
		{
			days = new TreeMap<>();
		}
		return days;
	}

	public void setBestDay(String day, int points)
	{
		bestDay = day;
		bestDayPoints = points;
	}

	public List<PointsEntry> getLog()
	{
		if (log == null)
		{
			log = new ArrayList<>();
		}
		return log;
	}

	/** One gain. */
	@Getter
	public static class PointsEntry
	{
		private long at;
		private int amount;
		private String reason;

		public PointsEntry()
		{
		}

		public PointsEntry(long at, int amount, String reason)
		{
			this.at = at;
			this.amount = amount;
			this.reason = reason;
		}
	}
}
