package com.randommaxing.engine;

import java.util.Random;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Experience;

/**
 * The one place XP objective sizes come from (pathways and XP bursts). Picks a range from the skill's
 * level (or virtual level past 99), draws one target from it, and applies the caps.
 *
 * <p>To rebalance, edit the tables below; nothing else needs to change. Players can replace them with
 * their own {@link XpTable}.
 *
 * <pre>
 * Before 99 (by current real level)     After 99 (by virtual level, maxed skills only)
 *   1-9      250 -   1,500                99-101   25,000 -   300,000
 *   10-19    500 -   3,000                102-104  30,000 -   400,000
 *   20-29  1,000 -   5,000                105-109  40,000 -   500,000
 *   30-39  1,500 -  10,000                110-114  50,000 -   650,000
 *   40-49  2,500 -  20,000                115-119  60,000 -   800,000
 *   50-59  4,000 -  35,000                120-126  75,000 - 1,000,000
 *   60-69  6,000 -  60,000
 *   70-74  8,000 -  85,000
 *   75-79 10,000 - 110,000
 *   80-84 12,500 - 140,000
 *   85-89 15,000 - 175,000
 *   90-94 20,000 - 215,000
 *   95-98 25,000 - 250,000
 * </pre>
 *
 * Draws use a triangular spread peaking at 35% of the range: mostly mid-size objectives, with small
 * and large ones now and then. Caps: never past 99 for a skill below 99 (the rest of the way to 99
 * if that is less, even below the minimum); never past 200M; nothing at all at 200M.
 */
@RequiredArgsConstructor
public final class XpScaling
{
	/** First level of each band and its range. */
	static final int[] START = {1, 10, 20, 30, 40, 50, 60, 70, 75, 80, 85, 90, 95};
	static final int[] MIN = {250, 500, 1_000, 1_500, 2_500, 4_000, 6_000, 8_000, 10_000, 12_500, 15_000, 20_000, 25_000};
	static final int[] MAX = {1_500, 3_000, 5_000, 10_000, 20_000, 35_000, 60_000, 85_000, 110_000, 140_000, 175_000, 215_000, 250_000};

	static final int[] POST_START = {99, 102, 105, 110, 115, 120};
	static final int[] POST_MIN = {25_000, 30_000, 40_000, 50_000, 60_000, 75_000};
	static final int[] POST_MAX = {300_000, 400_000, 500_000, 650_000, 800_000, 1_000_000};

	/** Where the triangular spread peaks, as a share of the range. */
	static final double PEAK = 0.35;
	/** A new draw this close (share) to the last one is drawn again once. */
	static final double TOO_CLOSE = 0.03;

	/** A level's range. */
	@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
	public static final class Range
	{
		public final int min;
		public final int max;

		public Range scaled(double factor)
		{
			return new Range(min, Math.max(min, (int) Math.round(max * factor)));
		}

		@Override
		public String toString()
		{
			return min + "-" + max;
		}
	}

	private final Random rng;
	private XpTable table = XpTable.DEFAULT;
	private int last = -1;

	/** The player's own table, or the built-in one. */
	public void setTable(XpTable table)
	{
		this.table = table == null ? XpTable.DEFAULT : table;
	}

	/** The built-in range for a skill with {@code xp}: by real level below 99, by virtual level from 99 on. */
	public static Range rangeFor(int xp)
	{
		if (xp >= Skills.MAX_XP)
		{
			int v = Experience.getLevelForXp(Math.min(xp, Skills.XP_CAP));
			return band(v, POST_START, POST_MIN, POST_MAX);
		}
		return band(Skills.level(xp), START, MIN, MAX);
	}

	/** The range for a real level 1-99 (99 uses the first post-99 band). */
	public static Range rangeForLevel(int level)
	{
		return level >= Skills.MAX_LEVEL ? band(level, POST_START, POST_MIN, POST_MAX) : band(level, START, MIN, MAX);
	}

	private static Range band(int level, int[] start, int[] min, int[] max)
	{
		int i = 0;
		for (int b = 0; b < start.length; b++)
		{
			if (level >= start[b])
			{
				i = b;
			}
		}
		return new Range(min[i], max[i]);
	}

	/**
	 * A main-objective XP amount for a skill at {@code xp}, times {@code size} (difficulty, Boss mode),
	 * capped. 0 means no objective is possible (the skill is at 200M).
	 */
	public int target(int xp, double size)
	{
		return capped(xp, draw(table.rangeFor(xp), size));
	}

	/** An XP burst: the same level range with its top cut to {@code factor}, capped. */
	public int burst(int xp, double factor)
	{
		return capped(xp, draw(table.rangeFor(xp).scaled(factor), 1.0));
	}

	/** One draw from a range, scaled by {@code size}, rounded to a tidy number. */
	int draw(Range r, double size)
	{
		int v = shaped(r, rng.nextDouble(), size);
		if (last > 0 && Math.abs(v - last) <= last * TOO_CLOSE)
		{
			v = shaped(r, rng.nextDouble(), size); // avoid near-repeats
		}
		last = v;
		return v;
	}

	private static int shaped(Range r, double u, double size)
	{
		int min = Math.max(1, (int) Math.round(r.min * size));
		int max = Math.max(min, (int) Math.round(r.max * size));
		return Math.max(min, Math.min(max, tidy(fromUniform(min, max, u))));
	}

	/** Inverse of the triangular spread: u=0 gives min, u=1 gives max. */
	public static double fromUniform(double min, double max, double u)
	{
		double span = max - min;
		if (span <= 0)
		{
			return min;
		}
		double c = PEAK;
		u = Math.max(0, Math.min(1, u));
		double t = u < c ? Math.sqrt(u * c) : 1 - Math.sqrt((1 - u) * (1 - c));
		return min + t * span;
	}

	/** Rounds to 50 under 10k, 250 under 100k, 500 above. */
	static int tidy(double v)
	{
		int step = v < 10_000 ? 50 : v < 100_000 ? 250 : 500;
		return (int) Math.max(step, Math.round(v / step) * step);
	}

	/**
	 * The caps. Below 99: at most the XP left to 99 (and that whole remainder when it is smaller than the
	 * amount). From 99 on: at most the XP left to 200M. Always at least 1, except 0 at 200M.
	 */
	public static int capped(int xp, int amount)
	{
		if (xp >= Skills.XP_CAP)
		{
			return 0;
		}
		long room = xp < Skills.MAX_XP ? Skills.MAX_XP - (long) xp : Skills.XP_CAP - (long) xp;
		return (int) Math.max(1, Math.min(room, Math.max(1, amount)));
	}

	/** The pre-99 table as text, for settings and docs. */
	public static String describe()
	{
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < START.length; i++)
		{
			int end = i + 1 < START.length ? START[i + 1] - 1 : 98;
			if (sb.length() > 0)
			{
				sb.append(", ");
			}
			sb.append(START[i]).append('-').append(end).append(": ").append(Skills.shortXp(MIN[i])).append('-')
				.append(Skills.shortXp(MAX[i]));
		}
		return sb.toString();
	}
}
