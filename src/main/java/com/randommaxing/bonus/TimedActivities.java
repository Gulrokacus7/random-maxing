package com.randommaxing.bonus;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Timed activities: farm and birdhouse runs, driven only by their timers. A recorded planting sets
 * when the run is grown; once grown, the run is offered (every time, no chance roll and no cooldown)
 * unless it is snoozed or ignored. Timers are saved as timestamps, so they keep running while logged
 * out, across plugin restarts and client restarts.
 */
public final class TimedActivities
{
	/** Default: plantings this close together are one run. */
	public static final long DEFAULT_WINDOW_MS = 30 * 60_000L;

	private TimedActivities()
	{
	}

	/**
	 * Records a planting. Plantings within {@code windowMs} of the previous one on the same run are the
	 * same run: it is grown when its slowest item is.
	 */
	public static void recordPlanting(BonusState st, RunType type, String item, long now, long windowMs)
	{
		String key = type.name();
		long cycle = RunType.minutesFor(item, type) * 60_000L;
		long grown = now + cycle;
		Long last = st.getPlantedAt().get(key);
		Long ready = st.getReadyAt().get(key);
		boolean sameRun = last != null && ready != null && now - last < windowMs;
		if (sameRun)
		{
			grown = Math.max(grown, ready);
			cycle = Math.max(cycle, st.getCycleMs().getOrDefault(key, 0L));
		}
		int count = sameRun ? st.getRunCount().getOrDefault(key, 0) + 1 : 1;
		st.getRunCount().put(key, count);
		st.getPatchesKnown().merge(key, Math.min(BonusSettings.max(type), count), Math::max);
		st.getPlantedAt().put(key, now);
		st.getReadyAt().put(key, grown);
		st.getCycleMs().put(key, cycle);
		// A new crop: it may be offered again once grown, and an old snooze no longer applies.
		st.getReadyOffered().remove(key);
		st.getSnoozedUntil().remove(key);
	}

	/**
	 * "Start tracking now": every run you turned on that has no timer yet counts as ready now, so it's
	 * offered straight away instead of waiting for your first planting. Runs already timed are left
	 * alone. Returns how many runs were started.
	 */
	public static int startNow(BonusSettings s, BonusState st, long now)
	{
		int n = 0;
		for (BonusKind k : BonusKind.values())
		{
			if (k.getCategory() != BonusCategory.TIMED || !s.allows(k))
			{
				continue;
			}
			for (RunType t : k.runs())
			{
				if (!st.getReadyAt().containsKey(t.name()))
				{
					st.getPlantedAt().put(t.name(), now - cycleMs(st, t));
					st.getReadyAt().put(t.name(), now);
					st.getReadyOffered().remove(t.name());
					n++;
				}
			}
		}
		return n;
	}

	public static boolean isReady(BonusState st, RunType t, long now)
	{
		Long r = st.getReadyAt().get(t.name());
		return r != null && r <= now;
	}

	public static boolean isGrowing(BonusState st, RunType t, long now)
	{
		Long r = st.getReadyAt().get(t.name());
		return r != null && r > now;
	}

	/** One full growth cycle of the run's current crop (or the run's default when unknown). */
	public static long cycleMs(BonusState st, RunType t)
	{
		Long c = st.getCycleMs().get(t.name());
		if (c != null && c > 0)
		{
			return c;
		}
		Long planted = st.getPlantedAt().get(t.name());
		Long ready = st.getReadyAt().get(t.name());
		return planted != null && ready != null && ready > planted ? ready - planted : t.getDefaultMinutes() * 60_000L;
	}

	/** Grown, not yet offered for this crop, and not snoozed or ignored. */
	static boolean canOffer(BonusState st, RunType t, long now, long mainKey, Set<String> session)
	{
		String key = t.name();
		Long snooze = st.getSnoozedUntil().get(key);
		Long ignoredFor = st.getIgnoredForObjective().get(key);
		return isReady(st, t, now) && !st.getReadyOffered().contains(key)
			&& (snooze == null || snooze <= now)
			&& (ignoredFor == null || ignoredFor != mainKey)
			&& !session.contains(key);
	}

	/**
	 * Timed activities to offer now, not counting runs already on show or waiting. The herb + birdhouse
	 * run is offered instead of the two single runs when both are ready and it is turned on.
	 */
	public static List<BonusObjective> due(BonusSettings s, BonusState st, long now, long mainKey, Set<String> session)
	{
		List<BonusObjective> out = new ArrayList<>();
		if (!s.timed)
		{
			return out;
		}
		Set<RunType> covered = EnumSet.noneOf(RunType.class);
		if (st.getCurrent() != null)
		{
			covered.addAll(st.getCurrent().runs());
		}
		for (BonusObjective b : st.getQueue())
		{
			covered.addAll(b.runs());
		}
		if (s.allows(BonusKind.FARM_AND_BIRDHOUSE) && st.getReadyAt().containsKey(RunType.HERB.name())
			&& st.getReadyAt().containsKey(RunType.BIRDHOUSE.name()))
		{
			// Offered as one run when both are ready (i.e. once the slower of the two is).
			if (!covered.contains(RunType.HERB) && !covered.contains(RunType.BIRDHOUSE)
				&& canOffer(st, RunType.HERB, now, mainKey, session) && canOffer(st, RunType.BIRDHOUSE, now, mainKey, session))
			{
				out.add(BonusObjective.farmAndBirdhouse(BonusTrigger.READY, s.patchesFor(RunType.HERB, st),
					s.patchesFor(RunType.BIRDHOUSE, st), now));
				st.getReadyOffered().add(RunType.HERB.name());
				st.getReadyOffered().add(RunType.BIRDHOUSE.name());
			}
			if (doneTogether(st))
			{
				// Done together: the faster one waits for the slower instead of coming up alone.
				covered.add(RunType.HERB);
				covered.add(RunType.BIRDHOUSE);
			}
		}
		for (RunType t : RunType.values())
		{
			BonusKind k = BonusKind.forRun(t);
			if (k != null && s.allows(k) && !covered.contains(t) && canOffer(st, t, now, mainKey, session))
			{
				out.add(BonusObjective.run(k, BonusTrigger.READY, s.patchesFor(t, st), now));
				covered.add(t);
				st.getReadyOffered().add(t.name());
			}
		}
		return out;
	}

	/** Herbs and birdhouses planted this close together are one herb + birdhouse run. */
	static final long TOGETHER_MS = 60 * 60_000L;

	/** The last herb and birdhouse plantings were close enough to be one trip. */
	static boolean doneTogether(BonusState st)
	{
		Long h = st.getPlantedAt().get(RunType.HERB.name());
		Long b = st.getPlantedAt().get(RunType.BIRDHOUSE.name());
		return h != null && b != null && Math.abs(h - b) <= TOGETHER_MS;
	}

	/** Snooze: not offered again for one full growth cycle. Planting times are left alone. */
	static void snooze(BonusState st, BonusObjective b, long now)
	{
		for (RunType t : b.runs())
		{
			st.getSnoozedUntil().put(t.name(), now + cycleMs(st, t));
			st.getReadyOffered().remove(t.name());
		}
	}
}
