package com.randommaxing.pathway;

import com.randommaxing.model.Objective;

/**
 * A progression strategy: decides WHICH skills come next. It never decides amounts; that is the
 * {@link ObjectiveFactory}'s job.
 */
public interface Pathway
{
	/** @return the next selection, or null when nothing is eligible */
	Selection select(PathwayContext ctx);

	/**
	 * Called when an objective from this pathway completes (ctx.xp is the XP at completion).
	 *
	 * @return an announcement for the player (e.g. "Boss defeated!"), or null
	 */
	default String onCompleted(Objective o, PathwayContext ctx)
	{
		return null;
	}

	/** Called when the player rerolls or abandons an objective from this pathway. */
	default void onSkipped(PathwayContext ctx)
	{
	}

	/** One-line status for the dashboard (e.g. "Rotation 2: 9 skills left"), or null. */
	default String status(PathwayContext ctx)
	{
		return null;
	}
}
