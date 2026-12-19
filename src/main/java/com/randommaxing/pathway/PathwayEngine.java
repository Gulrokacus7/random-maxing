package com.randommaxing.pathway;

import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.PathwayData;
import com.randommaxing.model.ProgressionState;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Skill;

/**
 * Runs a pathway: builds its context, asks it for a selection, and hands that to the objective
 * factory. Also forwards completion/skip events and produces behavior previews.
 */
public class PathwayEngine
{
	private final Random rng;
	private final ObjectiveFactory factory;

	public PathwayEngine(Random rng)
	{
		this.rng = rng;
		this.factory = new ObjectiveFactory(rng);
	}

	private PathwayContext context(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st, Random r, long now)
	{
		return new PathwayContext(s, xp, st.getBaselineXp(), st.getRecentSkills(), st.dataFor(id.name()), r,
			st.getCurrentStreak(), now);
	}

	/** @return a new objective, or null when no enabled skill below 99 fits the pathway */
	public Objective generate(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st, long now)
	{
		return generate(id, s, xp, st, now, rng, factory);
	}

	/** The modes Mix of All draws from; null stands for Random Roll. */
	public static List<PathwayId> mixOptions(PathwaySettings s)
	{
		List<PathwayId> out = new ArrayList<>();
		if (s.mixRandomRoll && s.randomRoll != null)
		{
			out.add(null);
		}
		for (PathwayId p : PathwayId.values())
		{
			if (p != PathwayId.MIX_ALL && p != PathwayId.SKILLING_CLOGS_XP && !p.isRetired() && (s.mixPathways == null || s.mixPathways.isEmpty() || s.mixPathways.contains(p)))
			{
				out.add(p);
			}
		}
		return out;
	}

	private static Objective mix(PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st, long now, Random r, ObjectiveFactory f)
	{
		List<PathwayId> options = mixOptions(s);
		while (!options.isEmpty())
		{
			PathwayId pick = options.remove(r.nextInt(options.size()));
			Objective o;
			String name;
			if (pick == null)
			{
				o = new com.randommaxing.engine.ObjectiveGenerator(r).generate(s.randomRoll, xp, st.getRecentSkills(), now);
				o = com.randommaxing.engine.RandomRollSizes.apply(o, s.randomRoll, new com.randommaxing.engine.XpScaling(r));
				name = "Random Roll";
			}
			else
			{
				o = generate(pick, s, xp, st, now, r, f);
				name = pick.getDisplayName();
			}
			if (o != null)
			{
				// The objective keeps its own pathway, so completions and skips go to that pathway's memory.
				o.setTag("Mix: " + name + (o.getTag() == null ? "" : " \u00b7 " + o.getTag()));
				return o;
			}
		}
		return null;
	}

	private static Objective generate(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st, long now,
		Random r, ObjectiveFactory f)
	{
		if (id == PathwayId.MIX_ALL)
		{
			return mix(s, xp, st, now, r, f);
		}
		PathwayContext ctx = new PathwayContext(s, xp, st.getBaselineXp(), st.getRecentSkills(), st.dataFor(id.name()), r,
			st.getCurrentStreak(), now);
		if (ctx.eligible.isEmpty())
		{
			return null;
		}
		Selection sel = Pathways.of(id).select(ctx);
		if (sel == null || sel.skills.isEmpty())
		{
			return null;
		}
		Objective o = f.build(sel, s, xp, now);
		o.setPathway(id.name());
		o.setDifficulty(s.difficulty.shortName());
		o.setTag(sel.tag);
		return o;
	}

	/** Lets the pathway update its memory; returns an announcement or null. */
	public String onCompleted(PathwayId id, Objective o, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st, long now)
	{
		return Pathways.of(id).onCompleted(o, context(id, s, xp, st, rng, now));
	}

	public void onSkipped(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st, long now)
	{
		Pathways.of(id).onSkipped(context(id, s, xp, st, rng, now));
	}

	public String status(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st, long now)
	{
		return Pathways.of(id).status(context(id, s, xp, st, rng, now));
	}

	/**
	 * Simulates the next {@code n} assignments on copies of the state (each finished exactly at its
	 * target), so the Pathways tab can show how a pathway behaves. Never touches real state.
	 */
	public static List<List<Skill>> preview(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st,
		int n, long seed)
	{
		Map<Skill, Integer> simXp = new EnumMap<>(Skill.class);
		simXp.putAll(xp);
		ProgressionState sim = new ProgressionState();
		sim.getBaselineXp().putAll(st.getBaselineXp());
		sim.getRecentSkills().addAll(st.getRecentSkills());
		sim.setCurrentStreak(st.getCurrentStreak());
		for (Map.Entry<String, PathwayData> e : st.getPathwayData().entrySet())
		{
			sim.getPathwayData().put(e.getKey(), e.getValue().copy());
		}
		Random r = new Random(seed);
		ObjectiveFactory f = new ObjectiveFactory(r);
		List<List<Skill>> out = new ArrayList<>();
		for (int i = 0; i < n; i++)
		{
			Objective o = generate(id, s, simXp, sim, 0, r, f);
			if (o == null)
			{
				break;
			}
			List<Skill> skills = new ArrayList<>();
			for (ObjectiveTask t : o.getTasks())
			{
				skills.add(t.getSkill());
				simXp.put(t.getSkill(), Math.max(simXp.get(t.getSkill()) == null ? 0 : simXp.get(t.getSkill()), t.getTargetXp()));
				sim.getRecentSkills().add(t.getSkill().name());
			}
			out.add(skills);
			PathwayId owner = PathwayId.fromId(o.getPathway());
			if (owner != null)
			{
				Pathways.of(owner).onCompleted(o, new PathwayContext(s, simXp, sim.getBaselineXp(), sim.getRecentSkills(),
					sim.dataFor(owner.name()), r, sim.getCurrentStreak(), 0));
			}
			sim.setCurrentStreak(sim.getCurrentStreak() + 1);
		}
		return out;
	}
}
