package com.randommaxing.bonus;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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
		recordPlanting(st, type, item, now, windowMs, UNKNOWN_OFFSET);
	}

	/** The account's farming tick offset isn't known. */
	public static final int UNKNOWN_OFFSET = -1;

	/**
	 * When a planting is grown. Crops grow on fixed farming ticks, not a set time after planting, so they
	 * are ready up to one tick sooner than the full growth time. The ticks are shifted by a per-account
	 * offset (minutes); without it, the full growth time is used, which is never too early.
	 */
	static long grownAt(RunType type, String item, long now, int offsetMinutes)
	{
		return grownAt(type, RunType.minutesFor(item, type) * 60_000L, now, offsetMinutes);
	}

	private static long grownAt(RunType type, long growth, long now, int offsetMinutes)
	{
		long tick = type.getTickMinutes() * 60_000L;
		if (tick == 0 || offsetMinutes < 0)
		{
			return now + growth;
		}
		long shifted = now + offsetMinutes * 60_000L % tick;
		return now - shifted % tick + growth;
	}

	/** Records a planting, with the account's farming tick offset ({@link #UNKNOWN_OFFSET} if unknown). */
	public static void recordPlanting(BonusState st, RunType type, String item, long now, long windowMs, int offsetMinutes)
	{
		String key = type.name();
		long cycle = RunType.minutesFor(item, type) * 60_000L;
		long grown = grownAt(type, item, now, offsetMinutes);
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

	/** The longest "time left" that can be typed in: two days (Hespori, the slowest, takes 32 hours). */
	public static final int MAX_MINUTES = 48 * 60;

	/** Timer edited: the run is ready in this many minutes (0 = now). */
	static void setReadyIn(BonusState st, RunType t, int minutes, long now)
	{
		String key = t.name();
		long ready = now + Math.max(0, Math.min(MAX_MINUTES, minutes)) * 60_000L;
		long cycle = cycleMs(st, t);
		startTimer(st, key, Math.min(now, ready - cycle), ready, cycle);
	}

	/** Timer edited: the run was just done, with the same crop as last time (or the run's usual one). */
	static void setJustDone(BonusState st, RunType t, long now, int offsetMinutes)
	{
		long cycle = cycleMs(st, t);
		startTimer(st, t.name(), now, grownAt(t, cycle, now, offsetMinutes), cycle);
	}

	private static void startTimer(BonusState st, String key, long planted, long ready, long cycle)
	{
		clearTimer(st, key);
		st.getPlantedAt().put(key, planted);
		st.getReadyAt().put(key, ready);
		st.getCycleMs().put(key, cycle);
	}

	/** Forgets a run's timer; the next planting starts it again. The patch count is kept. */
	static void clearTimer(BonusState st, String key)
	{
		st.getPlantedAt().remove(key);
		st.getReadyAt().remove(key);
		st.getCycleMs().remove(key);
		st.getReadyOffered().remove(key);
		st.getSnoozedUntil().remove(key);
		st.getRunCount().remove(key);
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
			// The faster one waits for the slower instead of coming up alone.
			covered.add(RunType.HERB);
			covered.add(RunType.BIRDHOUSE);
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

	/** For a ready herb or birdhouse run that only comes up together with the other: the one still growing, or null. */
	public static RunType waitsFor(BonusState st, BonusSettings s, RunType t, long now)
	{
		RunType other = t == RunType.HERB ? RunType.BIRDHOUSE : t == RunType.BIRDHOUSE ? RunType.HERB : null;
		Long ready = other == null ? null : st.getReadyAt().get(other.name());
		return ready != null && ready > now && s.allows(BonusKind.FARM_AND_BIRDHOUSE) ? other : null;
	}

	/** When a run comes up, with its snooze; 0 = not known, or ignored for now. */
	private static long comesUp(BonusState st, String key, Long ready, long mainKey, Set<String> session)
	{
		Long ignoredFor = st.getIgnoredForObjective().get(key);
		if (ready == null || session.contains(key) || (ignoredFor != null && ignoredFor == mainKey))
		{
			return 0;
		}
		return Math.max(ready, st.getSnoozedUntil().getOrDefault(key, 0L));
	}

	/**
	 * The timed activities that aren't open yet but come up within {@code minutes}, soonest first, as a
	 * short note: "Ready soon: herbs in 25m, trees in 40m". Null when there are none.
	 */
	public static String soon(BonusSettings s, BonusState st, int minutes, long now, long mainKey, Set<String> session)
	{
		if (!s.timed || minutes <= 0)
		{
			return null;
		}
		Set<RunType> covered = EnumSet.noneOf(RunType.class);
		boolean contractOpen = false;
		for (BonusObjective b : st.open())
		{
			covered.addAll(b.runs());
			contractOpen |= b.getKind() == BonusKind.FARM_CONTRACT;
		}
		List<Object[]> found = new ArrayList<>();
		long herbs = comesUp(st, RunType.HERB.name(), st.getReadyAt().get(RunType.HERB.name()), mainKey, session);
		long birds = comesUp(st, RunType.BIRDHOUSE.name(), st.getReadyAt().get(RunType.BIRDHOUSE.name()), mainKey, session);
		if (s.allows(BonusKind.FARM_AND_BIRDHOUSE) && st.getReadyAt().containsKey(RunType.HERB.name())
			&& st.getReadyAt().containsKey(RunType.BIRDHOUSE.name())
			&& !covered.contains(RunType.HERB) && !covered.contains(RunType.BIRDHOUSE))
		{
			// They come up together, once the slower one is ready.
			covered.add(RunType.HERB);
			covered.add(RunType.BIRDHOUSE);
			if (herbs > 0 && birds > 0)
			{
				found.add(new Object[]{Math.max(herbs, birds), "herbs + birdhouses"});
			}
		}
		for (RunType t : RunType.values())
		{
			BonusKind k = BonusKind.forRun(t);
			if (k != null && s.allows(k) && !covered.contains(t))
			{
				String name = t == RunType.HERB ? "herbs" : t == RunType.BIRDHOUSE ? "birdhouses" : t == RunType.TREE ? "trees"
					: t == RunType.FRUIT_TREE ? "fruit trees" : "Hespori";
				found.add(new Object[]{comesUp(st, t.name(), st.getReadyAt().get(t.name()), mainKey, session), name});
			}
		}
		FarmContract.Status c = st.getContract();
		if (c != null && !contractOpen && s.allows(BonusKind.FARM_CONTRACT) && c.step != FarmContract.Step.NONE)
		{
			found.add(new Object[]{comesUp(st, BonusKind.FARM_CONTRACT.name(), c.readyAt, mainKey, session), "farming contract"});
		}
		for (Map.Entry<String, Long> g : st.getGuildTimers().entrySet())
		{
			found.add(new Object[]{comesUp(st, BonusKind.GUILD_PATCHES.name(), g.getValue(), mainKey, session), "guild " + g.getKey()});
		}
		found.removeIf(f -> (long) f[0] <= now || (long) f[0] > now + minutes * 60_000L);
		if (found.isEmpty())
		{
			return null;
		}
		found.sort(java.util.Comparator.comparingLong(f -> (long) f[0]));
		List<String> parts = new ArrayList<>();
		for (Object[] f : found)
		{
			long m = ((long) f[0] - now + 59_999) / 60_000;
			parts.add(f[1] + " in " + (m < 60 ? m + "m" : m % 60 == 0 ? m / 60 + "h" : m / 60 + "h " + m % 60 + "m"));
		}
		return "Ready soon: " + String.join(", ", parts);
	}

	/** Snooze for an hour: not offered again before then. Planting times are left alone. */
	static void snoozeHour(BonusState st, BonusObjective b, long now)
	{
		long until = now + FarmContract.SNOOZE_MS;
		if (b.getKind() == BonusKind.FARM_CONTRACT || b.getKind() == BonusKind.GUILD_PATCHES)
		{
			st.getSnoozedUntil().put(b.getKind().name(), until);
		}
		for (RunType t : b.runs())
		{
			st.getSnoozedUntil().put(t.name(), until);
			st.getReadyOffered().remove(t.name());
		}
	}

	/** Snooze: not offered again for one full growth cycle. Planting times are left alone. */
	static void snooze(BonusState st, BonusObjective b, long now)
	{
		if (b.getKind() == BonusKind.FARM_CONTRACT || b.getKind() == BonusKind.GUILD_PATCHES)
		{
			st.getSnoozedUntil().put(b.getKind().name(), now + FarmContract.SNOOZE_MS);
		}
		for (RunType t : b.runs())
		{
			st.getSnoozedUntil().put(t.name(), now + cycleMs(st, t));
			st.getReadyOffered().remove(t.name());
		}
	}
}
