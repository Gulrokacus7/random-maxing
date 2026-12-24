package com.randommaxing.bonus;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Skill;

/**
 * Coordinates the two bonus systems ({@link TimedActivities}, {@link RandomChallenges}): one bonus on
 * show, the rest waiting in a queue, progress and completion, and the player's actions. Pure logic:
 * every call gets the state, the time and the current main objective's key ({@code mainKey}, the
 * objective's assignedAt). The "ignore until logout" set is passed in and never stored here.
 *
 * Queue rules: timed activities wait ahead of challenges, and a waiting timed activity takes the slot
 * from a challenge on show (the challenge waits, its progress kept). There is never more than one
 * challenge, and a challenge that has waited {@link #CHALLENGE_WAIT_MS} is dropped.
 */
@Slf4j
public class BonusEngine
{
	/** A random challenge waiting behind timed activities for longer than this is dropped. */
	static final long CHALLENGE_WAIT_MS = 2 * 60 * 60_000L;
	/** How many paid-out ids to remember (enough to stop any double payout). */
	private static final int REWARDED_MEMORY = 50;

	private final RandomChallenges challenges;

	public BonusEngine(Random rng)
	{
		challenges = new RandomChallenges(rng);
	}

	/** Rolls a random challenge and queues it. Returns it, or null if none came up. */
	public BonusObjective rollChallenge(BonusTrigger trigger, BonusSettings s, BonusState st, Map<Skill, Integer> xp,
		List<Skill> burstSkills, Supplier<List<QuestEligibility.Quest>> quests, long now, long mainKey, Set<String> session)
	{
		BonusObjective b = challenges.roll(trigger, s, st, xp, burstSkills, quests, now, mainKey, session);
		if (b != null)
		{
			st.getQueue().add(b);
			log.debug("Random Maxing: random challenge queued ({}): {}", trigger, b.getTitle());
		}
		return b;
	}

	/**
	 * Drops what is no longer allowed, queues due timed activities and fills the slot. Returns the bonus
	 * that has just been put on show (to announce), or null.
	 */
	public static BonusObjective refresh(BonusSettings s, BonusState st, Map<Skill, Integer> xp, long now, long mainKey,
		Set<String> session)
	{
		prune(s, st, now, mainKey);
		BonusObjective joined = joinRuns(s, st, now, mainKey, session);
		for (BonusObjective b : TimedActivities.due(s, st, now, mainKey, session))
		{
			st.getQueue().add(timedCount(st.getQueue()), b);
			log.debug("Random Maxing: timed activity due: {}", b.getTitle());
		}
		BonusObjective cur = st.getCurrent();
		if (cur != null && cur.getCategory() == BonusCategory.CHALLENGE && timedCount(st.getQueue()) > 0)
		{
			// A ready run shouldn't wait behind a challenge: the challenge steps back, keeping its progress.
			st.getQueue().add(timedCount(st.getQueue()), cur);
			st.setCurrent(null);
			log.debug("Random Maxing: {} waits while a timed activity is shown", cur.getTitle());
		}
		if (st.getCurrent() == null && !st.getQueue().isEmpty())
		{
			BonusObjective next = st.getQueue().remove(0);
			next.start(xp);
			st.setCurrent(next);
			return next;
		}
		return joined != null && joined == st.getCurrent() ? joined : null;
	}

	/**
	 * Herbs and birdhouses are timed together, but one of them is already open on its own (from before
	 * that was turned on, say): once the other is ready too, the open run becomes both. Otherwise the
	 * open one would keep the other from ever coming up. Returns the new run, or null.
	 */
	private static BonusObjective joinRuns(BonusSettings s, BonusState st, long now, long mainKey, Set<String> session)
	{
		if (!s.timed || !s.allows(BonusKind.FARM_AND_BIRDHOUSE))
		{
			return null;
		}
		List<BonusObjective> open = new ArrayList<>();
		if (st.getCurrent() != null)
		{
			open.add(st.getCurrent());
		}
		open.addAll(st.getQueue());
		open.removeIf(b -> b.getKind() != BonusKind.HERB_RUN && b.getKind() != BonusKind.BIRDHOUSE_RUN);
		if (open.isEmpty())
		{
			return null;
		}
		BonusObjective one = open.get(0);
		BonusObjective other = open.stream().filter(b -> b.getKind() != one.getKind()).findFirst().orElse(null);
		RunType missing = one.getKind() == BonusKind.HERB_RUN ? RunType.BIRDHOUSE : RunType.HERB;
		if (other == null && !TimedActivities.canOffer(st, missing, now, mainKey, session))
		{
			return null;
		}
		BonusObjective both = BonusObjective.join(one, other, s.patchesFor(RunType.HERB, st), s.patchesFor(RunType.BIRDHOUSE, st), now);
		if (st.getCurrent() == one)
		{
			st.setCurrent(both);
		}
		else
		{
			st.getQueue().set(st.getQueue().indexOf(one), both);
		}
		if (other != null)
		{
			st.getQueue().remove(other);
		}
		st.getReadyOffered().add(RunType.HERB.name());
		st.getReadyOffered().add(RunType.BIRDHOUSE.name());
		log.debug("Random Maxing: open run now covers both: {}", both.getTitle());
		return both;
	}

	private static void prune(BonusSettings s, BonusState st, long now, long mainKey)
	{
		// Left a run half done and its crops have grown again (logged out, say): it starts over.
		if (st.getCurrent() != null && st.getCurrent().resetGrown(st, now))
		{
			log.debug("Random Maxing: run grown again, progress reset: {}", st.getCurrent().getTitle());
		}
		for (BonusObjective b : st.getQueue())
		{
			b.resetGrown(st, now);
		}
		BonusObjective cur = st.getCurrent();
		if (cur != null && !s.allows(cur.getKind()))
		{
			release(st, cur);
			st.setCurrent(null);
			log.debug("Random Maxing: bonus turned off in settings, removed: {}", cur.getTitle());
		}
		for (Iterator<BonusObjective> it = st.getQueue().iterator(); it.hasNext(); )
		{
			BonusObjective b = it.next();
			boolean stale = b.getCategory() == BonusCategory.CHALLENGE && now - b.getOfferedAt() > CHALLENGE_WAIT_MS;
			if (!s.allows(b.getKind()) || stale)
			{
				release(st, b);
				it.remove();
			}
		}
		// "Ignore until the next objective" entries for an earlier objective have run out.
		st.getIgnoredForObjective().values().removeIf(v -> v != mainKey);
	}

	/** A removed timed activity can be offered again for the same crop (e.g. turned back on). */
	private static void release(BonusState st, BonusObjective b)
	{
		for (RunType t : b.runs())
		{
			st.getReadyOffered().remove(t.name());
		}
	}

	static int timedCount(List<BonusObjective> q)
	{
		int n = 0;
		while (n < q.size() && q.get(n).getCategory() == BonusCategory.TIMED)
		{
			n++;
		}
		return n;
	}

	// ------------------------------------------------------------ progress

	/** Records a planting and counts it towards the timed activity on show or waiting. Returns true if one moved. */
	public static boolean onPlant(BonusState st, RunType type, String item, long now, long windowMs)
	{
		return onPlant(st, type, item, now, windowMs, TimedActivities.UNKNOWN_OFFSET);
	}

	/** With the account's farming tick offset, so the run comes up when the crops are really grown. */
	public static boolean onPlant(BonusState st, RunType type, String item, long now, long windowMs, int offsetMinutes)
	{
		TimedActivities.recordPlanting(st, type, item, now, windowMs, offsetMinutes);
		List<BonusObjective> order = new ArrayList<>();
		if (st.getCurrent() != null)
		{
			order.add(st.getCurrent());
		}
		order.addAll(st.getQueue());
		for (BonusObjective b : order)
		{
			if (b.getKind().getRun() == type)
			{
				b.addDone();
				b.plantedAt(now);
				return true;
			}
			if (b.getKind() == BonusKind.FARM_AND_BIRDHOUSE && (type == RunType.HERB || type == RunType.BIRDHOUSE))
			{
				if (type == RunType.HERB)
				{
					b.addDone();
				}
				else
				{
					b.addDone2();
				}
				if (type == RunType.HERB)
				{
					b.plantedAt(now);
				}
				else
				{
					b.plantedAt2(now);
				}
				return true;
			}
		}
		return false;
	}

	/** You set a run's timer: ready in this many minutes (0 = now). It can be offered again, even if snoozed or ignored. */
	public static void setReadyIn(BonusState st, RunType type, int minutes, long now, Set<String> session)
	{
		TimedActivities.setReadyIn(st, type, minutes, now);
		timerEdited(st, type, now, session);
	}

	/**
	 * You said part of an open run is finished (the plugin missed some of it). Its timer keeps going from
	 * your last planting, or starts now if none was seen. Returns false if the run isn't open any more.
	 */
	public static boolean markDone(BonusState st, String id, RunType part, long now, int offsetMinutes)
	{
		BonusObjective b = st.open().stream().filter(x -> id.equals(x.getId())).findFirst().orElse(null);
		if (b == null || !b.runs().contains(part))
		{
			return false;
		}
		if (b.markDone(part, now))
		{
			TimedActivities.setJustDone(st, part, now, offsetMinutes);
		}
		return true;
	}

	/** You said you just did a run the plugin didn't see. No points: only real plantings pay. */
	public static void setJustDone(BonusState st, RunType type, long now, int offsetMinutes, Set<String> session)
	{
		TimedActivities.setJustDone(st, type, now, offsetMinutes);
		timerEdited(st, type, now, session);
	}

	/** Forgets a run's timer until the next planting. */
	public static void clearTimer(BonusState st, RunType type, long now, Set<String> session)
	{
		TimedActivities.clearTimer(st, type.name());
		timerEdited(st, type, now, session);
	}

	private static void timerEdited(BonusState st, RunType type, long now, Set<String> session)
	{
		st.getIgnoredForObjective().remove(type.name());
		session.remove(type.name());
		if (TimedActivities.isReady(st, type, now))
		{
			return;
		}
		// Not ready any more: a run on show or waiting that needs it goes away until it is.
		BonusObjective cur = st.getCurrent();
		if (cur != null && cur.runs().contains(type))
		{
			release(st, cur);
			st.setCurrent(null);
		}
		for (Iterator<BonusObjective> it = st.getQueue().iterator(); it.hasNext(); )
		{
			BonusObjective b = it.next();
			if (b.runs().contains(type))
			{
				release(st, b);
				it.remove();
			}
		}
	}

	/** Your patch count for a run changed: runs on show or waiting ask for the new number. */
	public static void setPatches(BonusState st, RunType type, int n)
	{
		if (st.getCurrent() != null)
		{
			st.getCurrent().setPatches(type, n);
		}
		for (BonusObjective b : st.getQueue())
		{
			b.setPatches(type, n);
		}
	}

	public static boolean onPlant(BonusState st, RunType type, String item, long now)
	{
		return onPlant(st, type, item, now, TimedActivities.DEFAULT_WINDOW_MS);
	}

	private static final java.util.regex.Pattern RAID_DONE = java.util.regex.Pattern.compile(
		"^Your completed (Chambers of Xeric|Theatre of Blood|Tombs of Amascut)\\b.* count is", java.util.regex.Pattern.CASE_INSENSITIVE);
	private static final java.util.regex.Pattern COMBAT_TASK_DONE = java.util.regex.Pattern.compile(
		"^Congratulations, you've completed an? \\w+ combat task", java.util.regex.Pattern.CASE_INSENSITIVE);
	/** Old saves only: the generic "complete any quest" bonus. Specific quests are checked by their state. */
	private static final java.util.regex.Pattern QUEST_DONE = java.util.regex.Pattern.compile(
		"^Congratulations,? you've completed a quest", java.util.regex.Pattern.CASE_INSENSITIVE);

	/** A game message that finishes the raid or combat task on show; returns true if it moved. */
	public static boolean onGameMessage(BonusState st, String message)
	{
		BonusObjective b = st.getCurrent();
		if (b == null || message == null)
		{
			return false;
		}
		String m = message.trim();
		if ((b.getKind() == BonusKind.RAID && RAID_DONE.matcher(m).find())
			|| (b.getKind() == BonusKind.COMBAT_TASK && COMBAT_TASK_DONE.matcher(m).find())
			|| (b.getKind() == BonusKind.QUEST && b.getQuestId() < 0 && QUEST_DONE.matcher(m).find()))
		{
			b.addDone();
			return true;
		}
		return false;
	}

	/** The quest bonus on show is finished in game (checked from the quest's state). */
	public static boolean onQuestFinished(BonusState st, int questId)
	{
		BonusObjective b = st.getCurrent();
		if (b != null && b.getKind() == BonusKind.QUEST && b.getQuestId() == questId && b.getDone() < b.getRequired())
		{
			b.addDone();
			return true;
		}
		return false;
	}

	/**
	 * Finishes every bonus that is complete (the one on show, and timed activities done while waiting).
	 * Returns those that should pay out: each id pays once, ever.
	 */
	public static List<BonusObjective> complete(BonusState st, Map<Skill, Integer> xp)
	{
		return complete(st, xp, 0);
	}

	/** With the time, so a run that's counting up your patches can finish. */
	public static List<BonusObjective> complete(BonusState st, Map<Skill, Integer> xp, long now)
	{
		List<BonusObjective> out = new ArrayList<>();
		BonusObjective cur = st.getCurrent();
		if (cur != null && (now > 0 ? cur.isComplete(xp, now) : cur.isComplete(xp)))
		{
			st.setCurrent(null);
			finish(st, cur, out);
		}
		for (Iterator<BonusObjective> it = st.getQueue().iterator(); it.hasNext(); )
		{
			BonusObjective b = it.next();
			if (b.getCategory() == BonusCategory.TIMED && (now > 0 ? b.isComplete(xp, now) : b.isComplete(xp)))
			{
				it.remove();
				finish(st, b, out);
			}
		}
		return out;
	}

	private static void finish(BonusState st, BonusObjective b, List<BonusObjective> out)
	{
		b.ensureId();
		if (st.getRewardedIds().contains(b.getId()))
		{
			return;
		}
		st.getRewardedIds().add(b.getId());
		while (st.getRewardedIds().size() > REWARDED_MEMORY)
		{
			st.getRewardedIds().remove(0);
		}
		st.setCompleted(st.getCompleted() + 1);
		st.getCompletedByKind().merge(b.getKind().name(), 1, Integer::sum);
		out.add(b);
		log.debug("Random Maxing: bonus complete: {}", b.getTitle());
	}

	// ------------------------------------------------------------ actions

	/** Timed activities snoozed right now (a herb + birdhouse run counts as two). */
	public static int activeSnoozes(BonusState st, long now)
	{
		int n = 0;
		for (long until : st.getSnoozedUntil().values())
		{
			if (until > now)
			{
				n++;
			}
		}
		return n;
	}

	/** Ends every snooze: the activities can be offered again as soon as they're ready. Returns how many ended. */
	public static int unsnoozeAll(BonusState st, long now)
	{
		int n = activeSnoozes(st, now);
		st.getSnoozedUntil().clear();
		return n;
	}

	/**
	 * Applies the player's choice to the bonus on show. None of them pays points or counts as dismissed.
	 * Returns false if there was nothing on show.
	 */
	public static boolean act(BonusAction action, BonusState st, long now, long mainKey, Set<String> session)
	{
		return act(action, st, st.getCurrent(), now, mainKey, session);
	}

	/** The same for any open bonus, by its id. Returns false if it isn't open any more. */
	public static boolean act(BonusAction action, String id, BonusState st, long now, long mainKey, Set<String> session)
	{
		BonusObjective b = st.open().stream().filter(x -> id.equals(x.getId())).findFirst().orElse(null);
		return act(action, st, b, now, mainKey, session);
	}

	private static boolean act(BonusAction action, BonusState st, BonusObjective b, long now, long mainKey, Set<String> session)
	{
		if (b == null)
		{
			return false;
		}
		boolean timed = b.getCategory() == BonusCategory.TIMED;
		switch (action)
		{
			case SNOOZE:
				if (timed)
				{
					TimedActivities.snooze(st, b, now);
				}
				else
				{
					// Back to the random pool: the cooldown restarts and the same kind isn't drawn next.
					st.setLastOfferAt(now);
					st.setLastChallengeKind(b.getKind().name());
				}
				st.setSnoozed(st.getSnoozed() + 1);
				st.getSnoozedByKind().merge(b.getKind().name(), 1, Integer::sum);
				break;
			case SNOOZE_HOUR:
				if (timed)
				{
					TimedActivities.snoozeHour(st, b, now);
				}
				else
				{
					// Back to the random pool, and no other challenge for at least an hour.
					st.setLastOfferAt(now + FarmContract.SNOOZE_MS);
					st.setLastChallengeKind(b.getKind().name());
				}
				st.setSnoozed(st.getSnoozed() + 1);
				st.getSnoozedByKind().merge(b.getKind().name(), 1, Integer::sum);
				break;
			case IGNORE_FOR_OBJECTIVE:
				for (String k : b.keys())
				{
					st.getIgnoredForObjective().put(k, mainKey);
				}
				ignored(st, b);
				break;
			case IGNORE_FOR_SESSION:
			case DISABLE:
				session.addAll(b.keys());
				ignored(st, b);
				break;
			default:
				return false;
		}
		if (b == st.getCurrent())
		{
			st.setCurrent(null);
		}
		else
		{
			st.getQueue().remove(b);
		}
		log.debug("Random Maxing: bonus {}: {}", action, b.getTitle());
		return true;
	}

	private static void ignored(BonusState st, BonusObjective b)
	{
		// Timers are untouched; the run may be offered again once the ignore runs out, if still grown.
		release(st, b);
		st.setIgnored(st.getIgnored() + 1);
		st.getIgnoredByKind().merge(b.getKind().name(), 1, Integer::sum);
	}
}
