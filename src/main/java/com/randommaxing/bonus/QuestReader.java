package com.randommaxing.bonus;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarPlayerID;

/**
 * Reads quests for {@link QuestEligibility}: each quest's state from the game ({@link net.runelite.api.Quest#getState})
 * and its requirements from the game cache's own quest table (the data behind the in-game quest list).
 * Nothing is downloaded. Must be called on the client thread.
 *
 * The requirement columns are read defensively: anything in an unexpected shape marks that quest as
 * unknown (never offered), and if the table yields no requirements at all the whole read is treated as
 * failed, so a broken read can never make every quest look requirement-free.
 */
@Slf4j
public class QuestReader
{
	private static final int MAX_TUPLES = 40;

	private final Client client;
	/** Requirements don't change during a session: read once. Quest states are read every time. */
	private Map<Integer, QuestEligibility.Quest> requirements;
	private boolean failed;

	public QuestReader(Client client)
	{
		this.client = client;
	}

	/** Quests the player can be offered right now (empty if nothing could be read). */
	public List<QuestEligibility.Quest> eligible()
	{
		if (!loadRequirements())
		{
			return new ArrayList<>();
		}
		List<QuestEligibility.Quest> all = new ArrayList<>();
		boolean onMembersWorld = client.getWorldType().contains(WorldType.MEMBERS);
		for (net.runelite.api.Quest q : net.runelite.api.Quest.values())
		{
			QuestEligibility.Quest r = requirements.get(q.getId());
			if (r == null)
			{
				continue;
			}
			QuestState s;
			try
			{
				s = q.getState(client);
			}
			catch (RuntimeException e)
			{
				s = null;
			}
			r.state = s == QuestState.FINISHED ? QuestEligibility.State.FINISHED
				: s == QuestState.IN_PROGRESS ? QuestEligibility.State.IN_PROGRESS
				: s == QuestState.NOT_STARTED ? QuestEligibility.State.NOT_STARTED : null;
			all.add(r);
		}
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Skill k : Skill.values())
		{
			levels.put(k, client.getRealSkillLevel(k));
		}
		int combat = client.getLocalPlayer() == null ? 0 : client.getLocalPlayer().getCombatLevel();
		QuestEligibility.Player p = new QuestEligibility.Player(levels, client.getVarpValue(VarPlayerID.QP), combat);
		List<QuestEligibility.Quest> out = QuestEligibility.eligible(all, p);
		if (!onMembersWorld)
		{
			out.removeIf(q -> membersOnly.getOrDefault(q.id, true));
		}
		log.debug("Random Maxing: {} of {} quests eligible for a bonus", out.size(), all.size());
		return out;
	}

	/** Members quests (unknown counts as members, so it's left out on free worlds). */
	private final Map<Integer, Boolean> membersOnly = new HashMap<>();

	/** Whether a quest is finished (used to complete a quest bonus). */
	public boolean isFinished(int questId)
	{
		for (net.runelite.api.Quest q : net.runelite.api.Quest.values())
		{
			if (q.getId() == questId)
			{
				try
				{
					return q.getState(client) == QuestState.FINISHED;
				}
				catch (RuntimeException e)
				{
					return false;
				}
			}
		}
		return false;
	}

	private boolean loadRequirements()
	{
		if (requirements != null || failed)
		{
			return !failed;
		}
		Map<Integer, QuestEligibility.Quest> map = new HashMap<>();
		int withSkills = 0;
		int withPrereqs = 0;
		for (net.runelite.api.Quest q : net.runelite.api.Quest.values())
		{
			int row = q.getId();
			QuestEligibility.Quest r = new QuestEligibility.Quest(row, q.getName(), null);
			try
			{
				for (Object[] t : tuples(row, DBTableID.Quest.COL_REQUIREMENT_STATS))
				{
					if (t.length % 2 != 0)
					{
						r.known = false;
						break;
					}
					for (int i = 0; i < t.length; i += 2)
					{
						Integer stat = asInt(t[i]);
						Integer level = asInt(t[i + 1]);
						if (stat == null || level == null || stat < 0 || stat >= Skill.values().length)
						{
							r.known = false;
							break;
						}
						r.skills.merge(Skill.values()[stat], level, Math::max);
					}
				}
				for (Object[] t : tuples(row, DBTableID.Quest.COL_REQUIREMENT_QUESTS))
				{
					for (Object o : t)
					{
						Integer pre = asInt(o);
						if (pre == null)
						{
							r.known = false;
							break;
						}
						r.prerequisites.add(pre);
					}
				}
				r.questPoints = single(row, DBTableID.Quest.COL_REQUIREMENT_QUESTPOINTS);
				r.combat = single(row, DBTableID.Quest.COL_REQUIREMENT_COMBAT);
				Integer m = singleOrNull(row, DBTableID.Quest.COL_MEMBERS);
				membersOnly.put(row, m == null || m != 0);
			}
			catch (RuntimeException e)
			{
				r.known = false;
			}
			if (!r.skills.isEmpty())
			{
				withSkills++;
			}
			if (!r.prerequisites.isEmpty())
			{
				withPrereqs++;
			}
			map.put(row, r);
		}
		if (withSkills == 0 || withPrereqs == 0)
		{
			// Dozens of quests have skill and quest requirements: none found means the read didn't work.
			log.warn("Random Maxing: quest requirements could not be read from the game; quest bonuses are off this session");
			failed = true;
			return false;
		}
		log.debug("Random Maxing: read requirements of {} quests ({} with skill levels, {} with prerequisites)",
			map.size(), withSkills, withPrereqs);
		requirements = map;
		return true;
	}

	/** Every tuple of a column (stops at the first empty or unreadable index). */
	private List<Object[]> tuples(int row, int column)
	{
		List<Object[]> out = new ArrayList<>();
		for (int i = 0; i < MAX_TUPLES; i++)
		{
			Object[] t;
			try
			{
				t = client.getDBTableField(row, column, i);
			}
			catch (RuntimeException e)
			{
				break;
			}
			if (t == null || t.length == 0 || t[0] == null)
			{
				break;
			}
			out.add(t);
		}
		return out;
	}

	private int single(int row, int column)
	{
		Integer v = singleOrNull(row, column);
		return v == null ? 0 : v;
	}

	private Integer singleOrNull(int row, int column)
	{
		List<Object[]> t = tuples(row, column);
		return t.isEmpty() ? null : asInt(t.get(0)[0]);
	}

	private static Integer asInt(Object o)
	{
		if (o instanceof Integer)
		{
			return (Integer) o;
		}
		if (o instanceof Boolean)
		{
			return (Boolean) o ? 1 : 0;
		}
		return null;
	}
}
