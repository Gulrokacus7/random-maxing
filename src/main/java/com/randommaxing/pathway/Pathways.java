package com.randommaxing.pathway;

import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.PathwayData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * The pathway strategies. Each is a small, stateless class; anything that must survive between
 * objectives lives in {@link PathwayData}. Get one with {@link #of(PathwayId)}.
 */
public final class Pathways
{
	private static final Map<PathwayId, Pathway> REGISTRY = new EnumMap<>(PathwayId.class);

	static
	{
		REGISTRY.put(PathwayId.PURE_CHAOS, new PureChaos());
		REGISTRY.put(PathwayId.HARMONIZED, new Harmonized());
		REGISTRY.put(PathwayId.NEXT_LEVEL, new NextLevel());
		REGISTRY.put(PathwayId.ROTATION, new Rotation());
		REGISTRY.put(PathwayId.MARATHON, new Marathon());
		REGISTRY.put(PathwayId.DEPENDENCY, new Dependency());
		REGISTRY.put(PathwayId.MILESTONE, new MilestonePath());
		REGISTRY.put(PathwayId.ROGUE, new Rogue());
		REGISTRY.put(PathwayId.WEIGHTED, new Weighted());
		REGISTRY.put(PathwayId.REVERSE, new Reverse());
		REGISTRY.put(PathwayId.CATCH_UP, new CatchUp());
		REGISTRY.put(PathwayId.BRACKETS, new Brackets());
		REGISTRY.put(PathwayId.DUOS, new Group(2));
		REGISTRY.put(PathwayId.TRIOS, new Group(3));
		REGISTRY.put(PathwayId.COMPLETIONIST, new Completionist());
		REGISTRY.put(PathwayId.BOSS, new Boss());
		REGISTRY.put(PathwayId.SEASONAL, new Seasonal());
		REGISTRY.put(PathwayId.SKILLING_CLOGS, new SkillingClogs());
		REGISTRY.put(PathwayId.SKILLING_CLOGS_XP, new SkillingClogs());
		REGISTRY.put(PathwayId.MIX_ALL, new MixAll());
	}

	private Pathways()
	{
	}

	public static Pathway of(PathwayId id)
	{
		return REGISTRY.get(id);
	}

	private static Selection sel(List<Skill> skills)
	{
		return skills.isEmpty() ? null : new Selection(skills);
	}

	/** First skills from {@code primary}, topped up from {@code fallback} order if short. */
	private static List<Skill> topUp(List<Skill> picked, List<Skill> fallback, int count)
	{
		Set<Skill> out = new LinkedHashSet<>(picked);
		for (Skill s : fallback)
		{
			if (out.size() >= count)
			{
				break;
			}
			out.add(s);
		}
		return new ArrayList<>(out);
	}

	// ------------------------------------------------------------------ A

	static final class PureChaos implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			return sel(ctx.pickUniform(ctx.eligible, ctx.requestedCount()));
		}
	}

	/** Skills with missing skilling clogs, weighted by the square root of how many are missing. */
	static final class SkillingClogs implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			Map<Skill, Integer> missing = ctx.settings.missingClogs;
			List<Skill> candidates = new ArrayList<>();
			// The goal is a clog, not XP; 99s only when the clog setting allows them.
			for (Skill s : ctx.settings.rules.enabledSkills)
			{
				boolean maxed = com.randommaxing.engine.Skills.isMaxed(ctx.xpOf(s));
				if (missing.getOrDefault(s, 0) > 0 && (!maxed || ctx.settings.clogMaxed.contains(s)))
				{
					candidates.add(s);
				}
			}
			if (candidates.isEmpty() && ctx.settings.clogsAvailable)
			{
				// Done: every pickable skill has its clogs. The plugin offers 99s or another path.
				return null;
			}
			if (candidates.isEmpty())
			{
				Selection fallback = sel(ctx.pickWithRules(ctx.eligible, ctx.requestedCount()));
				if (fallback != null)
				{
					fallback.tag = "No missing skilling clogs known";
				}
				return fallback;
			}
			List<Skill> picked = ctx.pickWeighted(candidates, Math.min(ctx.requestedCount(), candidates.size()),
				s -> Math.sqrt(missing.getOrDefault(s, 0)));
			Selection out = sel(picked);
			if (out != null)
			{
				int n = 0;
				for (Skill s : picked)
				{
					n += missing.getOrDefault(s, 0);
				}
				out.tag = n + " clog" + (n == 1 ? "" : "s") + " missing";
			}
			return out;
		}

		@Override
		public String status(PathwayContext ctx)
		{
			if (!ctx.settings.clogsAvailable)
			{
				return ctx.settings.clogsLoading ? "Loading your Collection Log\u2026"
					: "Turn on Collection Log tracking to find missing skilling clogs";
			}
			int skills = 0;
			int items = 0;
			for (Skill s : ctx.settings.rules.enabledSkills)
			{
				int m = ctx.settings.missingClogs.getOrDefault(s, 0);
				if (m > 0 && (!com.randommaxing.engine.Skills.isMaxed(ctx.xpOf(s)) || ctx.settings.clogMaxed.contains(s)))
				{
					skills++;
					items += m;
				}
			}
			return skills == 0 ? "No missing skilling clogs in your eligible skills"
				: String.format("%d skills with %d missing clogs", skills, items);
		}
	}

	/** Placeholder: Mix of All is run by {@link PathwayEngine}, which hands each turn to another mode. */
	static final class MixAll implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			return null;
		}

		@Override
		public String status(PathwayContext ctx)
		{
			int n = PathwayEngine.mixOptions(ctx.settings).size();
			return "Each new objective uses one of " + n + " mode" + (n == 1 ? "" : "s") + ", picked at random.";
		}
	}

	// ------------------------------------------------------------------ B

	static final class Harmonized implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			List<Skill> sorted = ctx.byProgress();
			if (sorted.isEmpty())
			{
				return null;
			}
			double min = ctx.progress(sorted.get(0));
			double band = ctx.settings.harmonizedThreshold / 100.0;
			List<Skill> pool = new ArrayList<>();
			if (ctx.rng.nextInt(100) < ctx.settings.harmonizedRandomness)
			{
				pool.addAll(sorted.subList(0, Math.max(1, (sorted.size() + 1) / 2)));
			}
			else
			{
				for (Skill s : sorted)
				{
					if (ctx.progress(s) <= min + band + 1e-9)
					{
						pool.add(s);
					}
				}
			}
			int count = ctx.requestedCount();
			return sel(topUp(ctx.pickWithRules(pool, count), sorted, count));
		}

		@Override
		public String status(PathwayContext ctx)
		{
			// No status line: the old "spread" percentages meant little to players.
			return null;
		}
	}

	// ------------------------------------------------------------------ C

	/** The skill with the least XP left to its next level. 99s only once nothing else is left. */
	static final class NextLevel implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			List<Skill> below = new ArrayList<>();
			for (Skill s : ctx.eligible)
			{
				if (!Skills.isMaxed(ctx.xpOf(s)))
				{
					below.add(s);
				}
			}
			if (below.isEmpty())
			{
				return sel(ctx.pickWithRules(ctx.eligible, ctx.requestedCount()));
			}
			// A reroll moves on to the next closest; once all were rerolled it starts over.
			List<Skill> fresh = new ArrayList<>(below);
			fresh.removeIf(s -> ctx.data.getSkipped().contains(s.name()));
			List<Skill> pool = ctx.applyRepeatRules(fresh.isEmpty() ? below : fresh);
			pool.sort(java.util.Comparator.comparingInt(s -> left(ctx, s)));
			below.sort(java.util.Comparator.comparingInt(s -> left(ctx, s)));
			int count = Math.min(ctx.requestedCount(), below.size());
			Selection out = sel(topUp(pool.subList(0, Math.min(count, pool.size())), below, count));
			out.kind(ObjectiveKind.FIXED_LEVELS);
			out.oneLevel = true;
			return out;
		}

		static int left(PathwayContext ctx, Skill s)
		{
			return Skills.xpForLevel(ctx.level(s) + 1) - ctx.xpOf(s);
		}

		@Override
		public String onCompleted(Objective o, PathwayContext ctx)
		{
			ctx.data.getSkipped().clear();
			return null;
		}

		@Override
		public void onSkipped(PathwayContext ctx)
		{
			List<String> skipped = ctx.data.getSkipped();
			if (skipped.size() >= ctx.eligible.size())
			{
				skipped.clear();
			}
			int n = ctx.recent.size();
			for (String s : ctx.recent.subList(Math.max(0, n - ctx.requestedCount()), n))
			{
				if (!skipped.contains(s))
				{
					skipped.add(s);
				}
			}
		}
	}

	static final class Rotation implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			List<Skill> remaining = remaining(ctx);
			if (remaining.isEmpty())
			{
				ctx.data.getRotationRemaining().clear();
				for (Skill s : ctx.eligible)
				{
					ctx.data.getRotationRemaining().add(s.name());
				}
				remaining = new ArrayList<>(ctx.eligible);
			}
			return sel(ctx.pickUniform(remaining, Math.min(ctx.requestedCount(), remaining.size())));
		}

		static List<Skill> remaining(PathwayContext ctx)
		{
			List<Skill> out = new ArrayList<>();
			for (Skill s : ctx.eligible)
			{
				if (ctx.data.getRotationRemaining().contains(s.name()))
				{
					out.add(s);
				}
			}
			return out;
		}

		@Override
		public String onCompleted(Objective o, PathwayContext ctx)
		{
			for (ObjectiveTask t : o.getTasks())
			{
				ctx.data.getRotationRemaining().remove(t.getSkill().name());
			}
			if (remaining(ctx).isEmpty())
			{
				ctx.data.getRotationRemaining().clear();
				ctx.data.setRotationsCompleted(ctx.data.getRotationsCompleted() + 1);
				return "Rotation " + ctx.data.getRotationsCompleted() + " complete! Every skill had its turn.";
			}
			return null;
		}

		@Override
		public String status(PathwayContext ctx)
		{
			int left = remaining(ctx).size();
			int round = ctx.data.getRotationsCompleted() + 1;
			return left == 0 ? "Round " + round + ": every skill gets one turn." : "Round " + round + ": " + left + " skill" + (left == 1 ? "" : "s") + " still to have a turn.";
		}
	}

	// ------------------------------------------------------------------ D

	static final class Marathon implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			Skill current = current(ctx);
			if (current == null)
			{
				List<Skill> pick = ctx.pickUniform(ctx.eligible, 1);
				if (pick.isEmpty())
				{
					return null;
				}
				current = pick.get(0);
				ctx.data.setMarathonSkill(current.name());
			}
			return sel(Collections.singletonList(current));
		}

		static Skill current(PathwayContext ctx)
		{
			String name = ctx.data.getMarathonSkill();
			if (name == null)
			{
				return null;
			}
			for (Skill s : ctx.eligible)
			{
				if (s.name().equals(name))
				{
					return s;
				}
			}
			// Maxed or disabled: the marathon is over.
			return null;
		}

		@Override
		public String onCompleted(Objective o, PathwayContext ctx)
		{
			String name = ctx.data.getMarathonSkill();
			if (name != null)
			{
				Skill s = Skill.valueOf(name);
				if (Skills.isMaxed(ctx.xpOf(s)))
				{
					ctx.data.setMarathonSkill(null);
					ctx.data.setMarathonsCompleted(ctx.data.getMarathonsCompleted() + 1);
					return "Marathon complete: " + s.getName() + " is 99! A new skill will be drawn.";
				}
			}
			return null;
		}

		@Override
		public String status(PathwayContext ctx)
		{
			Skill s = current(ctx);
			return s == null ? "Your next objective picks the skill to stick with." : "Sticking with " + s.getName() + " until 99 (level " + ctx.level(s) + " now).";
		}
	}

	// ------------------------------------------------------------------ E

	static final class Dependency implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			List<List<Skill>> groups = ctx.settings.dependencyGroups;
			int count = ctx.requestedCount();
			String last = ctx.recent.isEmpty() ? null : ctx.recent.get(ctx.recent.size() - 1);

			// 1) Follow a relationship from the last skill.
			if (last != null && ctx.rng.nextInt(100) < ctx.settings.dependencyFollowChance)
			{
				Map<Skill, Double> related = new EnumMap<>(Skill.class);
				for (List<Skill> g : groups)
				{
					int idx = indexOf(g, last);
					if (idx < 0)
					{
						continue;
					}
					for (int i = 0; i < g.size(); i++)
					{
						Skill s = g.get(i);
						if (i != idx && ctx.eligible.contains(s))
						{
							// The next skill in the chain is three times as likely.
							related.merge(s, i == idx + 1 ? 3.0 : 1.0, Math::max);
						}
					}
				}
				if (!related.isEmpty())
				{
					List<Skill> picked = ctx.pickWeighted(new ArrayList<>(related.keySet()), count, related::get);
					Selection s = sel(topUp(picked, ctx.pickUniform(ctx.eligible, ctx.eligible.size()), count));
					return s == null ? null : s.tag("Linked to " + Skill.valueOf(last).getName());
				}
			}

			// 2) Start a random group that still has eligible skills.
			List<List<Skill>> open = new ArrayList<>();
			for (List<Skill> g : groups)
			{
				List<Skill> e = new ArrayList<>();
				for (Skill s : g)
				{
					if (ctx.eligible.contains(s))
					{
						e.add(s);
					}
				}
				if (!e.isEmpty())
				{
					open.add(e);
				}
			}
			if (!open.isEmpty())
			{
				List<Skill> group = open.get(ctx.rng.nextInt(open.size()));
				List<Skill> picked = ctx.pickWithRules(group, count);
				return sel(topUp(picked, ctx.pickUniform(ctx.eligible, ctx.eligible.size()), count));
			}

			// 3) No groups apply: any eligible skill.
			return sel(ctx.pickWithRules(ctx.eligible, count));
		}

		private static int indexOf(List<Skill> g, String name)
		{
			for (int i = 0; i < g.size(); i++)
			{
				if (g.get(i).name().equals(name))
				{
					return i;
				}
			}
			return -1;
		}
	}

	// ------------------------------------------------------------------ F

	static final class MilestonePath implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			Selection s = sel(ctx.pickWithRules(ctx.eligible, ctx.requestedCount()));
			if (s == null)
			{
				return null;
			}
			return s.kind(ctx.settings.kind == ObjectiveKind.RANDOM_MILESTONE ? ObjectiveKind.RANDOM_MILESTONE : ObjectiveKind.NEXT_MILESTONE);
		}
	}

	// ------------------------------------------------------------------ G

	static final class Rogue implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			int count = 1 + ctx.rng.nextInt(3);
			List<String> tags = new ArrayList<>();
			double size = 1.0 + Math.min(0.5, 0.05 * ctx.streak);
			if (ctx.streak > 0)
			{
				tags.add("Streak +" + Math.round(Math.min(0.5, 0.05 * ctx.streak) * 100) + "%");
			}
			if (ctx.rng.nextInt(100) < ctx.settings.rogueEliteChance)
			{
				size *= 2.5;
				tags.add(0, "ELITE");
			}
			if (ctx.settings.rogueModifiers)
			{
				int r = ctx.rng.nextInt(6);
				if (r == 0)
				{
					size *= 1.5;
					tags.add("Overcharged");
				}
				else if (r == 1)
				{
					count++;
					tags.add("Double Down");
				}
				else if (r == 2)
				{
					size *= 0.75;
					tags.add("Lucky");
				}
			}
			int penalty = ctx.data.getRoguePenalty();
			if (penalty > 0)
			{
				size *= 1 + penalty * ctx.settings.rogueSkipPenaltyPercent / 100.0;
				tags.add("Penalty x" + penalty);
			}
			Selection s = sel(ctx.pickWithRules(ctx.eligible, Math.min(count, ctx.eligible.size())));
			if (s == null)
			{
				return null;
			}
			s.size(size);
			return tags.isEmpty() ? s : s.tag(String.join(" · ", tags));
		}

		@Override
		public String onCompleted(Objective o, PathwayContext ctx)
		{
			ctx.data.setRoguePenalty(0);
			return null;
		}

		@Override
		public void onSkipped(PathwayContext ctx)
		{
			if (ctx.settings.rogueSkipPenalty)
			{
				ctx.data.setRoguePenalty(Math.min(3, ctx.data.getRoguePenalty() + 1));
			}
		}

		@Override
		public String status(PathwayContext ctx)
		{
			int p = ctx.data.getRoguePenalty();
			return p > 0 ? "You skipped, so your next objective is " + p * ctx.settings.rogueSkipPenaltyPercent + "% bigger." : "Objectives get bigger as your streak grows.";
		}
	}

	// ------------------------------------------------------------------ H

	static final class Weighted implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			List<Skill> pool = ctx.applyRepeatRules(ctx.eligible);
			double strength = Math.max(0, ctx.settings.weightedStrength);
			return sel(ctx.pickWeighted(pool, ctx.requestedCount(),
				s -> Math.pow(1.0 - ctx.progress(s), strength) + 0.01));
		}
	}

	// ------------------------------------------------------------------ I

	static final class Reverse implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			List<Skill> sorted = ctx.byProgress();
			Collections.reverse(sorted);
			if (sorted.isEmpty())
			{
				return null;
			}
			double max = ctx.progress(sorted.get(0));
			double band = ctx.settings.harmonizedThreshold / 100.0;
			List<Skill> pool = new ArrayList<>();
			for (Skill s : sorted)
			{
				if (ctx.progress(s) >= max - band - 1e-9)
				{
					pool.add(s);
				}
			}
			int count = ctx.requestedCount();
			return sel(topUp(ctx.pickWithRules(pool, count), sorted, count));
		}
	}

	// ------------------------------------------------------------------ J

	static final class CatchUp implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			double avg = ctx.averageProgress();
			List<Skill> behind = new ArrayList<>();
			for (Skill s : ctx.eligible)
			{
				if (ctx.progress(s) < avg - 1e-9)
				{
					behind.add(s);
				}
			}
			int count = ctx.requestedCount();
			if (behind.isEmpty())
			{
				// Perfectly even: nothing to catch up, so any skill.
				return sel(ctx.pickWithRules(ctx.eligible, count));
			}
			List<Skill> picked = ctx.pickWeighted(behind, count, s -> avg - ctx.progress(s) + 0.01);
			return sel(topUp(picked, ctx.byProgress(), count));
		}

		@Override
		public String status(PathwayContext ctx)
		{
			double avg = ctx.averageProgress();
			long behind = ctx.eligible.stream().filter(s -> ctx.progress(s) < avg - 1e-9).count();
			return behind == 0 ? "No skill is behind the rest right now." : behind + " skill" + (behind == 1 ? " is" : "s are") + " behind the rest and get" + (behind == 1 ? "s" : "") + " picked first.";
		}
	}

	// ------------------------------------------------------------------ K

	/** Lowest gate in {@code levels} that some eligible skill hasn't reached; 99 if none. */
	static int currentGate(PathwayContext ctx, List<Integer> levels)
	{
		for (int gate : levels)
		{
			for (Skill s : ctx.eligible)
			{
				if (ctx.level(s) < gate)
				{
					return gate;
				}
			}
		}
		return Skills.MAX_LEVEL;
	}

	static final class Brackets implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			int gate = currentGate(ctx, ctx.settings.brackets);
			PathwayContext sub = ctx.restrictBelow(gate);
			Selection s = sel(sub.pickWithRules(sub.eligible, sub.requestedCount()));
			return s == null ? null : s.cap(gate).tag("Bracket: level " + gate);
		}

		@Override
		public String status(PathwayContext ctx)
		{
			int gate = currentGate(ctx, ctx.settings.brackets);
			int below = ctx.restrictBelow(gate).eligible.size();
			return below + " skill" + (below == 1 ? "" : "s") + " to get to level " + gate + " before the next step up.";
		}
	}

	// ------------------------------------------------------------------ L, M

	static final class Group implements Pathway
	{
		private final int size;

		Group(int size)
		{
			this.size = size;
		}

		@Override
		public Selection select(PathwayContext ctx)
		{
			Selection s = sel(ctx.pickWithRules(ctx.eligible, Math.min(size, ctx.eligible.size())));
			if (s != null && s.getSkills().size() < size)
			{
				s.tag("Only " + s.getSkills().size() + " eligible skill" + (s.getSkills().size() == 1 ? "" : "s") + " left");
			}
			return s;
		}
	}

	// ------------------------------------------------------------------ N

	static final class Completionist implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			int gate = currentGate(ctx, ctx.settings.milestones);
			PathwayContext sub = ctx.restrictBelow(gate);
			if (sub.eligible.isEmpty())
			{
				return null;
			}
			// Laggards first: only the lowest-level third of the skills still below the gate.
			List<Skill> sorted = new ArrayList<>(sub.eligible);
			sorted.sort((a, b) -> Integer.compare(sub.level(a), sub.level(b)));
			List<Skill> laggards = sorted.subList(0, Math.max(1, (sorted.size() + 2) / 3));

			boolean challenge = sorted.size() >= 2 && ctx.rng.nextInt(100) < ctx.settings.completionistChallengeChance;
			int count = challenge ? Math.min(sorted.size(), 2 + ctx.rng.nextInt(2)) : Math.min(sub.requestedCount(), sorted.size());
			List<Skill> picked = topUp(sub.pickWithRules(new ArrayList<>(laggards), count), sorted, count);
			Selection s = sel(picked);
			if (s == null)
			{
				return null;
			}
			s.cap(gate).kind(ObjectiveKind.NEXT_MILESTONE);
			return s.tag(challenge ? "Completionist challenge: all to " + gate : "Gate: level " + gate);
		}

		@Override
		public String status(PathwayContext ctx)
		{
			int gate = currentGate(ctx, ctx.settings.milestones);
			int below = ctx.restrictBelow(gate).eligible.size();
			return below + " skill" + (below == 1 ? "" : "s") + " to get to level " + gate + " before moving on.";
		}
	}

	// ------------------------------------------------------------------ O

	static final class Boss implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			int m = Math.max(2, ctx.settings.bossMultiplier);
			int variant = ctx.eligible.size() >= 2 ? ctx.rng.nextInt(3) : ctx.rng.nextInt(2) * 2;
			Selection s;
			switch (variant)
			{
				case 1:
					s = sel(ctx.pickWithRules(ctx.eligible, 2));
					return s == null ? null : s.size(Math.max(1.0, m / 2.0)).tag("BOSS: twin titans");
				case 2:
					s = sel(ctx.pickWithRules(ctx.eligible, 1));
					return s == null ? null : s.kind(ObjectiveKind.NEXT_MILESTONE).skip(1).tag("BOSS: the far milestone");
				default:
					s = sel(ctx.pickWithRules(ctx.eligible, 1));
					return s == null ? null : s.size(m).tag("BOSS: the giant");
			}
		}

		@Override
		public String onCompleted(Objective o, PathwayContext ctx)
		{
			int chain = ctx.data.getBossChain() + 1;
			if (chain >= Math.max(1, ctx.settings.bossChainLength))
			{
				ctx.data.setBossChain(0);
				ctx.data.setBossDefeats(ctx.data.getBossDefeats() + 1);
				return "BOSS DEFEATED! " + ctx.settings.bossChainLength + " boss objectives in a row. Defeats: " + ctx.data.getBossDefeats();
			}
			ctx.data.setBossChain(chain);
			return null;
		}

		@Override
		public void onSkipped(PathwayContext ctx)
		{
			ctx.data.setBossChain(0);
		}

		@Override
		public String status(PathwayContext ctx)
		{
			return ctx.data.getBossChain() + " of " + ctx.settings.bossChainLength + " boss objectives done in a row · "
				+ ctx.data.getBossDefeats() + " boss" + (ctx.data.getBossDefeats() == 1 ? "" : "es") + " beaten";
		}
	}

	// ------------------------------------------------------------------ P

	/** Seasonal Journey chapters. */
	public static final class Chapter
	{
		public final String name;
		public final int level;
		final PathwayId strategy;
		final double size;

		Chapter(String name, int level, PathwayId strategy, double size)
		{
			this.name = name;
			this.level = level;
			this.strategy = strategy;
			this.size = size;
		}
	}

	public static final List<Chapter> CHAPTERS = Collections.unmodifiableList(java.util.Arrays.asList(
		new Chapter("Establish Your Foundation", 40, PathwayId.CATCH_UP, 0.5),
		new Chapter("Build Your Skills", 60, PathwayId.ROTATION, 1.0),
		new Chapter("Become an Expert", 80, PathwayId.HARMONIZED, 1.0),
		new Chapter("The Final Push", 92, PathwayId.WEIGHTED, 1.5),
		new Chapter("Maxing", 99, PathwayId.REVERSE, 1.5)));

	/** Index of the current chapter (0-based); CHAPTERS.size() when all are done. */
	public static int chapterIndex(PathwayContext ctx)
	{
		for (int i = 0; i < CHAPTERS.size(); i++)
		{
			int lvl = CHAPTERS.get(i).level;
			for (Skill s : ctx.eligible)
			{
				if (ctx.level(s) < lvl)
				{
					return i;
				}
			}
		}
		return CHAPTERS.size();
	}

	static final class Seasonal implements Pathway
	{
		@Override
		public Selection select(PathwayContext ctx)
		{
			int idx = chapterIndex(ctx);
			markCompleted(ctx, idx);
			if (idx >= CHAPTERS.size())
			{
				return null;
			}
			Chapter c = CHAPTERS.get(idx);
			PathwayContext sub = ctx.restrictBelow(c.level);
			Selection s = of(c.strategy).select(sub);
			if (s == null)
			{
				return null;
			}
			return s.cap(c.level).size(c.size).tag("Chapter " + (idx + 1) + ": " + c.name);
		}

		private static void markCompleted(PathwayContext ctx, int upTo)
		{
			List<Long> done = ctx.data.getChapterCompletedAt();
			while (done.size() < CHAPTERS.size())
			{
				done.add(0L);
			}
			for (int i = 0; i < upTo && i < CHAPTERS.size(); i++)
			{
				if (done.get(i) == 0L)
				{
					done.set(i, ctx.now);
				}
			}
		}

		@Override
		public String onCompleted(Objective o, PathwayContext ctx)
		{
			int before = 0;
			List<Long> done = ctx.data.getChapterCompletedAt();
			while (before < done.size() && done.get(before) != 0L)
			{
				before++;
			}
			int idx = chapterIndex(ctx);
			if (idx < CHAPTERS.size())
			{
				// Let the chapter's strategy update its own memory (e.g. rotation).
				of(CHAPTERS.get(idx).strategy).onCompleted(o, ctx.restrictBelow(CHAPTERS.get(idx).level));
			}
			markCompleted(ctx, idx);
			if (idx > before)
			{
				Chapter c = CHAPTERS.get(idx - 1);
				return "Chapter " + idx + " complete: " + c.name + "! Every skill is level " + c.level + "+.";
			}
			return null;
		}

		@Override
		public String status(PathwayContext ctx)
		{
			int idx = chapterIndex(ctx);
			if (idx >= CHAPTERS.size())
			{
				return "Journey complete";
			}
			Chapter c = CHAPTERS.get(idx);
			int below = ctx.restrictBelow(c.level).eligible.size();
			return "Chapter " + (idx + 1) + " of 5: " + below + " skill" + (below == 1 ? "" : "s") + " to get to level " + c.level + ".";
		}
	}
}
