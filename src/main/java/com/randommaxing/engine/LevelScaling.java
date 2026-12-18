package com.randommaxing.engine;

/**
 * Smaller XP objectives for low levels, so a level 10 skill isn't asked for 250k XP. The amount drawn
 * from your XP range (or the fixed amount) is multiplied by the skill's level band:
 *
 * <pre>
 *   Level  1-19   x0.04   (default range: 2k-10k)
 *   Level 20-34   x0.10   (5k-25k)
 *   Level 35-49   x0.25   (12.5k-62.5k)
 *   Level 50-64   x0.50   (25k-125k)
 *   Level 65+     full    (50k-250k)
 * </pre>
 *
 * Applied after the amount is drawn, so the random sequence (and Random Roll's skill picks) are the
 * same whether it is on or off. Rounded to 500 XP, never below 500.
 */
public final class LevelScaling
{
	/** Lowest level of each band and its multiplier. */
	static final int[] BAND_START = {1, 20, 35, 50, 65};
	static final double[] FACTOR = {0.04, 0.10, 0.25, 0.50, 1.0};

	private LevelScaling()
	{
	}

	public static double factor(int level)
	{
		double f = FACTOR[0];
		for (int i = 0; i < BAND_START.length; i++)
		{
			if (level >= BAND_START[i])
			{
				f = FACTOR[i];
			}
		}
		return f;
	}

	/** {@code amount} scaled for a skill at {@code level}. */
	public static int scale(int amount, int level)
	{
		double f = factor(level);
		if (f >= 1.0)
		{
			return amount;
		}
		long v = Math.round(amount * f / 500.0) * 500L;
		return (int) Math.max(500, Math.min(amount, v));
	}

	/** A short line for settings and docs: the bands for a given range. */
	public static String describe(int min, int max)
	{
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < BAND_START.length; i++)
		{
			String levels = i + 1 < BAND_START.length ? BAND_START[i] + "-" + (BAND_START[i + 1] - 1) : BAND_START[i] + "+";
			if (sb.length() > 0)
			{
				sb.append(", ");
			}
			sb.append("level ").append(levels).append(": ").append(Skills.shortXp(scale(min, BAND_START[i])))
				.append("-").append(Skills.shortXp(scale(max, BAND_START[i])));
		}
		return sb.toString();
	}
}
