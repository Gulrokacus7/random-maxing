package com.randommaxing.bonus;

import java.util.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Saved per account: the bonus objective on show, the ones waiting, run timers, snoozes and totals.
 * Getters are null-safe, so saves from before a field existed still load. "Ignore until logout" is
 * deliberately not here: it lives in memory only (see {@link BonusController}).
 */
public class BonusState
{
	@Getter
	@Setter
	private BonusObjective current;
	/** Waiting to be shown: timed activities first, then at most one random challenge. */
	private List<BonusObjective> queue = new ArrayList<>();

	// ---- timed activities (keys are RunType names)
	/** When the last planting on that run is fully grown (epoch ms). */
	private Map<String, Long> readyAt = new HashMap<>();
	/** When it was last planted. */
	private Map<String, Long> plantedAt = new HashMap<>();
	/** How long one growth cycle of the current crop takes (the slowest item in the run). */
	private Map<String, Long> cycleMs = new HashMap<>();
	/** Runs already offered for the current crop (cleared by planting, snoozing or ignoring). */
	private List<String> readyOffered = new ArrayList<>();
	/** Snoozed runs: not offered again before this time. */
	private Map<String, Long> snoozedUntil = new HashMap<>();

	// ---- random challenges
	/** assignedAt of the main objective that already had its halfway roll. */
	@Getter
	@Setter
	private long midwayFor;
	/** Last time a random challenge was offered or snoozed: the cooldown runs from here. */
	@Getter
	@Setter
	private long lastOfferAt;
	/** The bonuses you clicked in the game box (the glow stops; the box stays until they're done). */
	private List<String> acknowledged;

	public List<String> getAcknowledged()
	{
		if (acknowledged == null)
		{
			acknowledged = new ArrayList<>();
		}
		return acknowledged;
	}

	/** Everything to do now: the bonus on show and the timed activities that are ready behind it. */
	public List<BonusObjective> open()
	{
		List<BonusObjective> out = new ArrayList<>();
		if (current != null)
		{
			out.add(current);
		}
		for (BonusObjective b : getQueue())
		{
			if (b.getCategory() == BonusCategory.TIMED)
			{
				out.add(b);
			}
		}
		return out;
	}

	/** Farming Guild patches as you last saw them: patch name -> "value:epoch seconds". */
	private Map<String, String> guildPatches;
	/** The farming contract right now (worked out while you play, not saved). */
	@Getter
	@Setter
	private transient FarmContract.Status contract;

	public Map<String, String> getGuildPatches()
	{
		if (guildPatches == null)
		{
			guildPatches = new HashMap<>();
		}
		return guildPatches;
	}

	/** Farming Guild patches being followed (worked out while you play, not saved): all ten, and when yours are ready by name. */
	@Getter
	@Setter
	private transient List<FarmContract.PatchInfo> guildView;
	@Setter
	private transient Map<String, Long> guildTimers;

	public Map<String, Long> getGuildTimers()
	{
		return guildTimers == null ? Collections.emptyMap() : guildTimers;
	}

	@Getter
	@Setter
	private String lastChallengeKind;
	@Getter
	@Setter
	private int lastQuestId = -1;

	// ---- shared
	/** Key (run or challenge kind) -> the main objective it is ignored for. */
	private Map<String, Long> ignoredForObjective = new HashMap<>();
	/** Ids of bonuses that already paid out (the newest few), so nothing pays twice. */
	private List<String> rewardedIds = new ArrayList<>();

	// ---- totals
	@Getter
	@Setter
	private int completed;
	@Getter
	@Setter
	private int dismissed;
	@Getter
	@Setter
	private int snoozed;
	@Getter
	@Setter
	private int ignored;
	private Map<String, Integer> completedByKind = new HashMap<>();
	private Map<String, Integer> snoozedByKind = new HashMap<>();
	private Map<String, Integer> ignoredByKind = new HashMap<>();

	public List<BonusObjective> getQueue()
	{
		if (queue == null)
		{
			queue = new ArrayList<>();
		}
		return queue;
	}

	public Map<String, Long> getReadyAt()
	{
		if (readyAt == null)
		{
			readyAt = new HashMap<>();
		}
		return readyAt;
	}

	public Map<String, Long> getPlantedAt()
	{
		if (plantedAt == null)
		{
			plantedAt = new HashMap<>();
		}
		return plantedAt;
	}

	public Map<String, Long> getCycleMs()
	{
		if (cycleMs == null)
		{
			cycleMs = new HashMap<>();
		}
		return cycleMs;
	}

	public List<String> getReadyOffered()
	{
		if (readyOffered == null)
		{
			readyOffered = new ArrayList<>();
		}
		return readyOffered;
	}

	public Map<String, Long> getSnoozedUntil()
	{
		if (snoozedUntil == null)
		{
			snoozedUntil = new HashMap<>();
		}
		return snoozedUntil;
	}

	public Map<String, Long> getIgnoredForObjective()
	{
		if (ignoredForObjective == null)
		{
			ignoredForObjective = new HashMap<>();
		}
		return ignoredForObjective;
	}

	public List<String> getRewardedIds()
	{
		if (rewardedIds == null)
		{
			rewardedIds = new ArrayList<>();
		}
		return rewardedIds;
	}

	public Map<String, Integer> getCompletedByKind()
	{
		if (completedByKind == null)
		{
			completedByKind = new HashMap<>();
		}
		return completedByKind;
	}

	public Map<String, Integer> getSnoozedByKind()
	{
		if (snoozedByKind == null)
		{
			snoozedByKind = new HashMap<>();
		}
		return snoozedByKind;
	}

	public Map<String, Integer> getIgnoredByKind()
	{
		if (ignoredByKind == null)
		{
			ignoredByKind = new HashMap<>();
		}
		return ignoredByKind;
	}

	/** Brings a loaded save up to date: old objectives get an id; the one on show counts as started. */
	public void migrate()
	{
		if (current != null)
		{
			current.ensureId();
			current.markStarted();
			current.capPatches();
		}
		for (BonusObjective b : getQueue())
		{
			b.ensureId();
			b.capPatches();
		}
		// Counts saved before the caps (e.g. 6 birdhouses from a miscount) come back down.
		for (Map.Entry<String, Integer> e : getPatchesKnown().entrySet())
		{
			try
			{
				e.setValue(Math.min(BonusSettings.max(RunType.valueOf(e.getKey())), e.getValue()));
			}
			catch (IllegalArgumentException ignored)
			{
				// not a run type
			}
		}
	}

	/** Plantings in the run going on now, and the most you've planted in one run (your patch count). */
	private Map<String, Integer> runCount;
	private Map<String, Integer> patchesKnown;

	public Map<String, Integer> getRunCount()
	{
		if (runCount == null)
		{
			runCount = new HashMap<>();
		}
		return runCount;
	}

	public Map<String, Integer> getPatchesKnown()
	{
		if (patchesKnown == null)
		{
			patchesKnown = new HashMap<>();
		}
		return patchesKnown;
	}

	public BonusState copy()
	{
		BonusState s = new BonusState();
		s.runCount = new HashMap<>(getRunCount());
		s.patchesKnown = new HashMap<>(getPatchesKnown());
		s.guildPatches = new HashMap<>(getGuildPatches());
		s.contract = contract;
		s.guildView = guildView;
		s.guildTimers = guildTimers;
		s.current = current == null ? null : current.copy();
		for (BonusObjective b : getQueue())
		{
			s.getQueue().add(b.copy());
		}
		s.readyAt = new HashMap<>(getReadyAt());
		s.plantedAt = new HashMap<>(getPlantedAt());
		s.cycleMs = new HashMap<>(getCycleMs());
		s.readyOffered = new ArrayList<>(getReadyOffered());
		s.snoozedUntil = new HashMap<>(getSnoozedUntil());
		s.midwayFor = midwayFor;
		s.lastOfferAt = lastOfferAt;
		s.acknowledged = new ArrayList<>(getAcknowledged());
		s.lastChallengeKind = lastChallengeKind;
		s.lastQuestId = lastQuestId;
		s.ignoredForObjective = new HashMap<>(getIgnoredForObjective());
		s.rewardedIds = new ArrayList<>(getRewardedIds());
		s.completed = completed;
		s.dismissed = dismissed;
		s.snoozed = snoozed;
		s.ignored = ignored;
		s.completedByKind = new HashMap<>(getCompletedByKind());
		s.snoozedByKind = new HashMap<>(getSnoozedByKind());
		s.ignoredByKind = new HashMap<>(getIgnoredByKind());
		return s;
	}
}
