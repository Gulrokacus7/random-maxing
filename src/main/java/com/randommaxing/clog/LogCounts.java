package com.randommaxing.clog;

/**
 * Obtained / total counts as the game reports them through player variables. These are
 * authoritative and arrive at login without opening the Collection Log.
 */
public final class LogCounts
{
	private int total;
	private int max;
	private int[] counts = new int[LogCategory.values().length];
	private int[] maxes = new int[LogCategory.values().length];

	public LogCounts()
	{
	}

	public LogCounts(int total, int max, int[] counts, int[] maxes)
	{
		this.total = total;
		this.max = max;
		this.counts = counts.clone();
		this.maxes = maxes.clone();
	}

	/** True once the game has sent the totals (every log has slots). */
	public boolean isReady()
	{
		return max > 0;
	}

	public int getTotal()
	{
		return total;
	}

	public int getMax()
	{
		return max;
	}

	public int get(LogCategory c)
	{
		return counts == null || counts.length <= c.ordinal() ? 0 : counts[c.ordinal()];
	}

	public int getMax(LogCategory c)
	{
		return maxes == null || maxes.length <= c.ordinal() ? 0 : maxes[c.ordinal()];
	}

	public double fraction()
	{
		return max <= 0 ? 0 : Math.min(1.0, total / (double) max);
	}

	public LogCounts copy()
	{
		return new LogCounts(total, max, counts == null ? new int[5] : counts, maxes == null ? new int[5] : maxes);
	}
}
