package com.randommaxing.loadout;

import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.BonusObjective;
import com.randommaxing.bonus.RunType;
import com.randommaxing.engine.Skills;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * Which loadouts go with which objective. A link is a fixed key, never a display name. The most
 * specific match wins: this exact objective, then the kind of bonus, then the runs it is made of, then
 * the skill. The skill only counts for XP bursts, so a general Farming loadout never stands in for a run.
 */
public final class LoadoutLinks
{
	private static final String OBJECTIVE = "OBJECTIVE:";
	private static final String BONUS = "BONUS:";
	private static final String ACTIVITY = "ACTIVITY:";
	private static final String SKILL = "SKILL:";

	private LoadoutLinks()
	{
	}

	public static String skill(Skill s)
	{
		return SKILL + s.name();
	}

	public static String bonus(BonusKind k)
	{
		return BONUS + k.name();
	}

	/** The merged contracts + patches box. */
	public static final String GUILD_BOX = "Farming Guild";

	public static String activity(RunType r)
	{
		return ACTIVITY + r.name();
	}

	public static String quest(int questId)
	{
		return OBJECTIVE + "QUEST:" + questId;
	}

	/** The link "use this loadout for the current bonus" makes. */
	public static String forThis(BonusObjective b)
	{
		if (b.getKind() == BonusKind.QUEST && b.getQuestId() >= 0)
		{
			return quest(b.getQuestId());
		}
		Skill s = b.getKind() == BonusKind.SKILL_BURST ? skillOf(b.getSkill()) : null;
		return s == null ? bonus(shared(b.getKind())) : skill(s);
	}

	/** Loadouts for the bonus on show, in their saved order; empty if there is no bonus or nothing fits. */
	public static List<Loadout> forBonus(LoadoutState st, BonusObjective b)
	{
		if (st == null || b == null || b.getKind() == null)
		{
			return Collections.emptyList();
		}
		List<Loadout> out = new ArrayList<>();
		if (b.getQuestId() >= 0)
		{
			out = linked(st, Collections.singleton(quest(b.getQuestId())));
		}
		if (out.isEmpty())
		{
			Set<String> keys = new LinkedHashSet<>();
			keys.add(bonus(shared(b.getKind())));
			// Loadouts saved before the two Farming Guild boxes were merged.
			keys.add(bonus(b.getKind()));
			out = linked(st, keys);
		}
		if (out.isEmpty())
		{
			// Each run has its own pick, so a herb + birdhouse run shows both.
			Set<Loadout> each = new LinkedHashSet<>();
			for (RunType r : b.getKind().runs())
			{
				Set<String> keys = new LinkedHashSet<>();
				keys.add(activity(r));
				BonusKind k = BonusKind.forRun(r);
				if (k != null)
				{
					keys.add(bonus(k));
				}
				each.addAll(linked(st, keys));
			}
			out = new ArrayList<>(each);
		}
		Skill s = b.getKind() == BonusKind.SKILL_BURST ? skillOf(b.getSkill()) : null;
		if (out.isEmpty() && s != null)
		{
			out = linked(st, Collections.singleton(skill(s)));
		}
		return out;
	}

	/** Loadouts for the skills of the main objective. */
	public static List<Loadout> forSkills(LoadoutState st, Collection<Skill> skills)
	{
		Set<Loadout> out = new LinkedHashSet<>();
		for (Skill s : skills)
		{
			out.addAll(linked(st, Collections.singleton(skill(s))));
		}
		return new ArrayList<>(out);
	}

	private static List<Loadout> linked(LoadoutState st, Set<String> keys)
	{
		List<Loadout> all = new ArrayList<>();
		List<Loadout> preferred = new ArrayList<>();
		for (Loadout l : st.getLoadouts())
		{
			if (!l.isDisabled() && !Collections.disjoint(l.getLinks(), keys))
			{
				all.add(l);
				if (l.isPreferred())
				{
					preferred.add(l);
				}
			}
		}
		return preferred.isEmpty() ? all : preferred;
	}

	/** Farming Guild contracts and patches share one loadout box. */
	private static BonusKind shared(BonusKind k)
	{
		return k == BonusKind.GUILD_PATCHES ? BonusKind.FARM_CONTRACT : k;
	}

	/** Bonuses a loadout can be for. XP bursts use the skill's loadout instead; the Guild's two share one. */
	public static List<BonusKind> offered()
	{
		List<BonusKind> out = new ArrayList<>();
		for (BonusKind k : BonusKind.values())
		{
			if (k != BonusKind.SKILL_BURST && k != BonusKind.GUILD_PATCHES)
			{
				out.add(k);
			}
		}
		return out;
	}

	/** Plain words for a link. */
	public static String describe(String link)
	{
		try
		{
			if (link.startsWith(SKILL))
			{
				return Skill.valueOf(link.substring(SKILL.length())).getName();
			}
			if (link.startsWith(BONUS))
			{
				BonusKind k = BonusKind.valueOf(link.substring(BONUS.length()));
				return k == BonusKind.FARM_CONTRACT || k == BonusKind.GUILD_PATCHES ? GUILD_BOX : k.getLabel();
			}
			if (link.startsWith(ACTIVITY))
			{
				return RunType.valueOf(link.substring(ACTIVITY.length())).name().toLowerCase(Locale.ROOT).replace('_', ' ');
			}
		}
		catch (IllegalArgumentException e)
		{
			return "Something no longer in the plugin";
		}
		return "One quest";
	}

	private static Skill skillOf(String name)
	{
		for (Skill s : Skills.TRAINABLE)
		{
			if (s.name().equalsIgnoreCase(name) || s.getName().equalsIgnoreCase(name))
			{
				return s;
			}
		}
		return null;
	}
}
