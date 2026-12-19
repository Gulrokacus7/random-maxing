package com.randommaxing.engine;

import com.randommaxing.model.PointsState;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Points are a score: they only go up. Earned from objectives (with streak milestones like Slayer's every
 * 10th/50th/100th task), bonus objectives, Collection Log objectives and pathway milestones.
 */
public final class PointsEngine
{
	public static final int OBJECTIVE = 10;
	public static final int BONUS = 15;
	public static final int SKILL_CLOG = 25;
	public static final int LOG_OBJECTIVE = 10;
	public static final int PATHWAY_MILESTONE = 100;

	/** Days of totals kept (the panel shows today and the last 7 days). */
	static final int DAYS_KEPT = 31;

	/** What points came from. */
	public enum Source
	{
		OBJECTIVE("Objectives"),
		STREAK("Streak bonuses"),
		BONUS("Bonus objectives"),
		CLOG("Collection Log"),
		MILESTONE("Bosses and chapters");

		private final String label;

		Source(String label)
		{
			this.label = label;
		}

		public String getLabel()
		{
			return label;
		}
	}

	private PointsEngine()
	{
	}

	/** Points for completing an objective that brought the streak to {@code streak} (Slayer-style milestones). */
	public static int forObjective(int streak)
	{
		if (streak > 0)
		{
			if (streak % 1000 == 0)
			{
				return 500;
			}
			if (streak % 250 == 0)
			{
				return 350;
			}
			if (streak % 100 == 0)
			{
				return 250;
			}
			if (streak % 50 == 0)
			{
				return 150;
			}
			if (streak % 10 == 0)
			{
				return 50;
			}
		}
		return OBJECTIVE;
	}

	public static void earn(PointsState p, int amount, Source source, String reason, long now)
	{
		if (amount <= 0)
		{
			return;
		}
		upgrade(p);
		p.setEarned(p.getEarned() + amount);
		p.getSources().merge(source.name(), amount, Integer::sum);
		addToDay(p, amount, now);
		p.getLog().add(new PointsState.PointsEntry(now, amount, reason));
		while (p.getLog().size() > PointsState.LOG_LIMIT)
		{
			p.getLog().remove(0);
		}
	}

	private static void addToDay(PointsState p, int amount, long at)
	{
		String day = day(at).toString();
		int total = p.getDays().merge(day, amount, Integer::sum);
		if (total > p.getBestDayPoints())
		{
			p.setBestDay(day, total);
		}
		// yyyy-MM-dd sorts by date.
		while (p.getDays().size() > DAYS_KEPT)
		{
			p.getDays().remove(p.getDays().firstKey());
		}
	}

	private static LocalDate day(long at)
	{
		return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate();
	}

	/** Points earned in the last {@code days} days, today included. */
	public static int lastDays(PointsState p, int days, long now)
	{
		String from = day(now).minusDays(days - 1L).toString();
		return p.getDays().tailMap(from).values().stream().mapToInt(Integer::intValue).sum();
	}

	/** Points from before sources were kept. */
	public static int earlier(PointsState p)
	{
		return Math.max(0, p.getEarned() - p.getSources().values().stream().mapToInt(Integer::intValue).sum());
	}

	/**
	 * Saves from when points could be spent: the score is everything ever earned, so spent points count again.
	 * Days and sources are filled in from the recent history; spends and refunds leave it.
	 */
	public static void upgrade(PointsState p)
	{
		if (p.hasSources())
		{
			return;
		}
		p.getLog().removeIf(e -> e.getAmount() <= 0 || e.getReason() == null || e.getReason().startsWith("Refund: "));
		for (PointsState.PointsEntry e : p.getLog())
		{
			p.getSources().merge(sourceOf(e).name(), e.getAmount(), Integer::sum);
			addToDay(p, e.getAmount(), e.getAt());
		}
		// Even with nothing to fill in, it's done.
		p.getSources();
	}

	private static Source sourceOf(PointsState.PointsEntry e)
	{
		String r = e.getReason();
		return r.startsWith("Bonus: ") ? Source.BONUS
			: r.startsWith("Objective") ? e.getAmount() > OBJECTIVE ? Source.STREAK : Source.OBJECTIVE
			: r.startsWith("Skilling clog") || r.startsWith("Collection Log") ? Source.CLOG : Source.MILESTONE;
	}
}
