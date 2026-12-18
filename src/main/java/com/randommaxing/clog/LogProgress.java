package com.randommaxing.clog;

/** Progress on a Collection Log objective. */
public final class LogProgress
{
	public final int have;
	public final int need;

	public LogProgress(int have, int need)
	{
		this.have = Math.max(0, Math.min(have, need));
		this.need = Math.max(1, need);
	}

	public boolean isComplete()
	{
		return have >= need;
	}

	public double fraction()
	{
		return have / (double) need;
	}
}
