package com.randommaxing.bonus;

import com.randommaxing.engine.Skills;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import net.runelite.api.Skill;

/**
 * Random challenges: quests, raids, combat achievements and XP bursts, rolled at progression moments
 * (a main objective reaching halfway, a new main objective starting). Each roll can fail; after an
 * offer (or a snooze) there is a cooldown; the same kind isn't offered twice in a row when another is
 * possible; and only one challenge exists at a time. Separate from timed activities in every way.
 */
public final class RandomChallenges
{
	private final Random rng;

	/** Burst sizes: the shared level table, its own memory of the last draw. */
	private final com.randommaxing.engine.XpScaling burstScaling;

	public RandomChallenges(Random rng)
	{
		this.rng = rng;
		this.burstScaling = new com.randommaxing.engine.XpScaling(rng);
	}

	/**
	 * Rolls for a challenge. Returns it (not yet on show: the caller queues it) or null.
	 *
	 * @param burstSkills skills an XP burst may use
	 * @param quests      eligible quests, asked for only if a quest is drawn
	 */
	public BonusObjective roll(BonusTrigger trigger, BonusSettings s, BonusState st, Map<Skill, Integer> xp,
		List<Skill> burstSkills, Supplier<List<QuestEligibility.Quest>> quests, long now, long mainKey, Set<String> session)
	{
		if (!s.challenges || (trigger == BonusTrigger.MIDWAY && !s.midway) || (trigger == BonusTrigger.BETWEEN && !s.between)
			|| trigger == BonusTrigger.READY)
		{
			return null;
		}
		if (hasChallenge(st) || now - st.getLastOfferAt() < s.cooldownMinutes * 60_000L)
		{
			return null;
		}
		if (rng.nextInt(100) >= s.chance)
		{
			return null;
		}
		List<BonusKind> options = new ArrayList<>();
		for (BonusKind k : BonusKind.values())
		{
			if (k.getCategory() != BonusCategory.CHALLENGE || !s.allows(k) || session.contains(k.name()))
			{
				continue;
			}
			Long ignoredFor = st.getIgnoredForObjective().get(k.name());
			if (ignoredFor != null && ignoredFor == mainKey)
			{
				continue;
			}
			if (k == BonusKind.SKILL_BURST && burstSkills.isEmpty())
			{
				continue;
			}
			options.add(k);
		}
		if (options.size() > 1 && st.getLastChallengeKind() != null)
		{
			options.removeIf(k -> k.name().equals(st.getLastChallengeKind()));
		}
		while (!options.isEmpty())
		{
			BonusKind kind = options.remove(rng.nextInt(options.size()));
			BonusObjective b = make(kind, s, st, xp, burstSkills, quests, now, trigger);
			if (b != null)
			{
				st.setLastOfferAt(now);
				st.setLastChallengeKind(kind.name());
				return b;
			}
		}
		return null;
	}

	private BonusObjective make(BonusKind kind, BonusSettings s, BonusState st, Map<Skill, Integer> xp, List<Skill> burstSkills,
		Supplier<List<QuestEligibility.Quest>> quests, long now, BonusTrigger trigger)
	{
		switch (kind)
		{
			case SKILL_BURST:
			{
				Skill skill = burstSkills.get(rng.nextInt(burstSkills.size()));
				burstScaling.setTable(s.xpTable);
				int amount = burstScaling.burst(Skills.xp(xp, skill), s.burstSize / 100.0);
				if (amount <= 0)
				{
					return null; // 200M
				}
				return BonusObjective.burst(skill, Skills.xp(xp, skill), amount, trigger, now);
			}
			case QUEST:
			{
				List<QuestEligibility.Quest> list = new ArrayList<>(quests.get());
				if (list.size() > 1)
				{
					list.removeIf(q -> q.id == st.getLastQuestId());
				}
				if (list.isEmpty())
				{
					return null;
				}
				QuestEligibility.Quest q = list.get(rng.nextInt(list.size()));
				st.setLastQuestId(q.id);
				return BonusObjective.quest(q.id, q.name, trigger, now);
			}
			case RAID:
			case COMBAT_TASK:
				return BonusObjective.once(kind, trigger, now);
			default:
				return null;
		}
	}

	/** A random challenge is on show or waiting: no second one. */
	static boolean hasChallenge(BonusState st)
	{
		if (st.getCurrent() != null && st.getCurrent().getCategory() == BonusCategory.CHALLENGE)
		{
			return true;
		}
		for (BonusObjective b : st.getQueue())
		{
			if (b.getCategory() == BonusCategory.CHALLENGE)
			{
				return true;
			}
		}
		return false;
	}
}
