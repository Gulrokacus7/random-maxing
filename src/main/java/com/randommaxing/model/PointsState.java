package com.randommaxing.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The points score: total, where it came from, totals per day and the latest gains. */
public class PointsState
{
	public static final int LOG_LIMIT = 30;

	/** Everything ever earned: the score. */
	private int earned;
	/** Points per source (PointsEngine.Source names); null in saves from before sources were kept. */
	private Map<String, Integer> sources;
	/** Points per day (yyyy-MM-dd), the latest ones. */
	private TreeMap<String, Integer> days;
	private String bestDay;
	private int bestDayPoints;
	private List<PointsEntry> log = new ArrayList<>();

	public int getEarned()
	{
		return earned;
	}

	public void setEarned(int earned)
	{
		this.earned = earned;
	}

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

	/** The day with the most points (yyyy-MM-dd), or null. */
	public String getBestDay()
	{
		return bestDay;
	}

	public int getBestDayPoints()
	{
		return bestDayPoints;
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

		public long getAt()
		{
			return at;
		}

		public int getAmount()
		{
			return amount;
		}

		public String getReason()
		{
			return reason;
		}
	}
}
