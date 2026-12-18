package com.randommaxing.bonus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;

/**
 * Which quests a player can be offered. Pure logic: the RuneLite side ({@link QuestReader}) fills in
 * each quest's state and the requirements the game's own quest table lists.
 *
 * Conservative by design: a quest is only eligible when its requirements could be read, every listed
 * skill level, quest point and combat requirement is met with real (unboosted) levels, and every
 * prerequisite quest is known and finished. Requirements the game table doesn't list (items, kills,
 * miniquests in other formats) can't be checked.
 */
public final class QuestEligibility
{
	private QuestEligibility()
	{
	}

	public enum State
	{
		NOT_STARTED, IN_PROGRESS, FINISHED
	}

	/** One quest as read from the game. */
	public static final class Quest
	{
		public final int id;
		public final String name;
		public State state;
		/** False when the requirements couldn't be read: such a quest is never offered. */
		public boolean known = true;
		public final Map<Skill, Integer> skills = new EnumMap<>(Skill.class);
		public final List<Integer> prerequisites = new ArrayList<>();
		public int questPoints;
		public int combat;

		public Quest(int id, String name, State state)
		{
			this.id = id;
			this.name = name;
			this.state = state;
		}
	}

	/** The player's real levels, quest points and combat level. */
	public static final class Player
	{
		public final Map<Skill, Integer> levels;
		public final int questPoints;
		public final int combat;

		public Player(Map<Skill, Integer> levels, int questPoints, int combat)
		{
			this.levels = levels;
			this.questPoints = questPoints;
			this.combat = combat;
		}
	}

	public static List<Quest> eligible(Collection<Quest> quests, Player p)
	{
		Map<Integer, Quest> byId = new HashMap<>();
		for (Quest q : quests)
		{
			byId.put(q.id, q);
		}
		List<Quest> out = new ArrayList<>();
		for (Quest q : quests)
		{
			if (isEligible(q, byId, p))
			{
				out.add(q);
			}
		}
		return out;
	}

	static boolean isEligible(Quest q, Map<Integer, Quest> byId, Player p)
	{
		if (q.state == null || q.state == State.FINISHED || !q.known)
		{
			return false;
		}
		for (Map.Entry<Skill, Integer> e : q.skills.entrySet())
		{
			Integer have = p.levels.get(e.getKey());
			if (have == null || have < e.getValue())
			{
				return false;
			}
		}
		for (int pre : q.prerequisites)
		{
			Quest r = byId.get(pre);
			// Unknown prerequisite: we can't tell, so don't offer it.
			if (r == null || r.state != State.FINISHED)
			{
				return false;
			}
		}
		return p.questPoints >= q.questPoints && p.combat >= q.combat;
	}
}
