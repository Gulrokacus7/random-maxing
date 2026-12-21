package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.CompletedObjective;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import com.randommaxing.model.ProgressionState;
import com.randommaxing.pathway.BaselineMode;
import com.randommaxing.pathway.ObjectiveKind;
import com.randommaxing.pathway.PathwayContext;
import com.randommaxing.pathway.PathwayDifficulty;
import com.randommaxing.pathway.PathwayEngine;
import com.randommaxing.pathway.PathwayId;
import com.randommaxing.pathway.PathwaySettings;
import com.randommaxing.pathway.Pathways;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Skill;
import org.junit.Test;

public class PathwayTest
{
	private final PathwayEngine engine = new PathwayEngine(new Random(99));

	private static Map<Skill, Integer> xpAllLevel(int level)
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			xp.put(s, Skills.xpForLevel(level));
		}
		return xp;
	}

	private static PathwaySettings settings()
	{
		PathwaySettings s = PathwaySettings.defaults();
		s.rules.avoidConsecutive = false;
		return s;
	}

	private static ProgressionState state(Map<Skill, Integer> xp, PathwayId id)
	{
		ProgressionState st = new ProgressionState();
		st.setActivePathway(id.name());
		ProgressionService.ensureBaseline(st, xp);
		return st;
	}

	private Objective gen(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st)
	{
		Objective o = engine.generate(id, s, xp, st, 0);
		if (o != null)
		{
			ProgressionService.assign(st, o);
		}
		return o;
	}

	/** Finishes the active objective exactly at its targets and runs the pathway hook. */
	private String finish(PathwayId id, PathwaySettings s, Map<Skill, Integer> xp, ProgressionState st)
	{
		Objective o = st.getCurrent();
		for (ObjectiveTask t : o.getTasks())
		{
			xp.put(t.getSkill(), Math.max(xp.get(t.getSkill()), t.getTargetXp()));
		}
		ProgressionService.complete(st, xp, 0);
		return engine.onCompleted(id, o, s, xp, st, 0);
	}

	private static Set<Skill> skillsOf(Objective o)
	{
		Set<Skill> set = EnumSet.noneOf(Skill.class);
		for (ObjectiveTask t : o.getTasks())
		{
			set.add(t.getSkill());
		}
		return set;
	}

	// ================================================================ objective factory

	@Test
	public void fixedXpUsesAmountAndDifficultyScalesIt()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.fixedXp = 40_000;
		Map<Skill, Integer> xp = xpAllLevel(50);
		ProgressionState st = state(xp, PathwayId.PURE_CHAOS);
		assertEquals(40_000, gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getRequiredXp());
		s.difficulty = PathwayDifficulty.EASY;
		assertEquals(20_000, gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getRequiredXp());
		s.difficulty = PathwayDifficulty.HARD;
		assertEquals(80_000, gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getRequiredXp());
		s.difficulty = PathwayDifficulty.EXTREME;
		for (int i = 0; i < 300; i++)
		{
			int req = gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getRequiredXp();
			assertTrue(req >= 20_000 && req <= 160_000);
		}
	}

	@Test
	public void randomXpStaysInRangeAndStartsAtCurrentXp()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.RANDOM_XP;
		s.minXp = 50_000;
		s.maxXp = 250_000;
		Map<Skill, Integer> xp = xpAllLevel(60);
		xp.put(Skill.AGILITY, 5_000_000);
		s.rules.enabledSkills = EnumSet.of(Skill.AGILITY);
		ProgressionState st = state(xp, PathwayId.PURE_CHAOS);
		Set<Integer> seen = new HashSet<>();
		for (int i = 0; i < 500; i++)
		{
			ObjectiveTask t = gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0);
			assertEquals(5_000_000, t.getStartXp());
			assertTrue(t.getRequiredXp() >= 50_000 && t.getRequiredXp() <= 250_000);
			seen.add(t.getRequiredXp());
		}
		assertTrue(seen.size() > 400);
	}

	@Test
	public void levelKindsComputeXpFromOsrsTable()
	{
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(54);
		ProgressionState st = state(xp, PathwayId.PURE_CHAOS);

		s.kind = ObjectiveKind.FIXED_LEVELS;
		s.fixedLevels = 5;
		ObjectiveTask t = gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0);
		assertEquals(59, t.getTargetLevel());
		assertEquals(Skills.xpForLevel(59), t.getTargetXp());

		s.kind = ObjectiveKind.RANDOM_LEVELS;
		s.minLevels = 1;
		s.maxLevels = 3;
		for (int i = 0; i < 200; i++)
		{
			int lvl = gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getTargetLevel();
			assertTrue(lvl >= 55 && lvl <= 57);
		}
	}

	@Test
	public void milestonesNeverGoBelowCurrentLevel()
	{
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(67);
		ProgressionState st = state(xp, PathwayId.PURE_CHAOS);
		s.kind = ObjectiveKind.NEXT_MILESTONE;
		assertEquals(70, gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getTargetLevel());

		s.milestones = PathwaySettings.parseLevels("45, 75, junk", s.milestones);
		assertEquals(java.util.Arrays.asList(45, 75, 99), s.milestones);
		assertEquals(75, gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getTargetLevel());

		s.kind = ObjectiveKind.RANDOM_MILESTONE;
		s.milestones = PathwaySettings.parseLevels("40, 50, 60, 70, 80, 90", s.milestones);
		Set<Integer> seen = new HashSet<>();
		for (int i = 0; i < 300; i++)
		{
			int lvl = gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getTargetLevel();
			assertTrue("never below current: " + lvl, lvl > 67);
			seen.add(lvl);
		}
		assertEquals(new HashSet<>(java.util.Arrays.asList(70, 80, 90, 99)), seen);
	}

	@Test
	public void multiSkillXpGivesEachSkillItsOwnTarget()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.MULTI_SKILL_XP;
		s.multiSkillCount = 3;
		Map<Skill, Integer> xp = xpAllLevel(40);
		ProgressionState st = state(xp, PathwayId.PURE_CHAOS);
		Objective o = gen(PathwayId.PURE_CHAOS, s, xp, st);
		assertEquals(ObjectiveType.MULTI_SKILL, o.getType());
		assertEquals(3, o.getTasks().size());
		assertEquals(3, o.getRequiredCount());
		assertEquals(3, skillsOf(o).size());
		Set<Integer> amounts = new HashSet<>();
		for (ObjectiveTask t : o.getTasks())
		{
			amounts.add(t.getRequiredXp());
		}
		assertTrue("targets differ", amounts.size() > 1);
		// All must be done.
		ObjectiveTask first = o.getTasks().get(0);
		xp.put(first.getSkill(), first.getTargetXp());
		assertFalse(o.isComplete(xp));
	}

	@Test
	public void everyKindRespectsLevel99()
	{
		Map<Skill, Integer> xp = xpAllLevel(1);
		for (Skill sk : Skills.TRAINABLE)
		{
			xp.put(sk, 13_000_000);
		}
		for (ObjectiveKind k : ObjectiveKind.values())
		{
			PathwaySettings s = settings();
			s.kind = k;
			s.difficulty = PathwayDifficulty.HARD;
			s.fixedLevels = 10;
			ProgressionState st = state(xp, PathwayId.PURE_CHAOS);
			for (int i = 0; i < 50; i++)
			{
				for (ObjectiveTask t : gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks())
				{
					assertEquals(k.toString(), Skills.MAX_XP, t.getTargetXp());
				}
			}
		}
	}

	// ================================================================ pathways

	@Test
	public void everyPathwayRespectsExclusionsAndReturnsNullWhenNothingIsLeft()
	{
		for (PathwayId id : PathwayId.values())
		{
			PathwaySettings s = settings();
			s.rules.enabledSkills = EnumSet.of(Skill.MINING, Skill.FISHING, Skill.COOKING);
			Map<Skill, Integer> xp = xpAllLevel(30);
			ProgressionState st = state(xp, id);
			for (int i = 0; i < 40; i++)
			{
				Objective o = gen(id, s, xp, st);
				boolean allMaxed = s.rules.enabledSkills.stream().allMatch(k -> Skills.isMaxed(xp.get(k)));
				if (allMaxed)
				{
					assertNull(id + " must stop once every enabled skill is 99", o);
					break;
				}
				assertNotNull(id + " gave no objective", o);
				for (ObjectiveTask t : o.getTasks())
				{
					assertTrue(id + " picked excluded " + t.getSkill(), s.rules.enabledSkills.contains(t.getSkill()));
					assertTrue(t.getTargetXp() <= Skills.MAX_XP);
					assertTrue(t.getTargetXp() > t.getStartXp());
				}
				if (id != PathwayId.MIX_ALL)
				{
					// Mix of All's objectives belong to the pathway it handed the turn to.
					assertEquals(id.name(), o.getPathway());
				}
				finish(id, s, xp, st);
			}
			Map<Skill, Integer> maxed = xpAllLevel(99);
			assertNull(id + " should give nothing when all maxed", gen(id, s, maxed, state(maxed, id)));
		}
	}

	@Test
	public void pureChaosAllowsRepeats()
	{
		PathwaySettings s = settings();
		s.rules.avoidConsecutive = true;
		s.rules.enabledSkills = EnumSet.of(Skill.MINING, Skill.FISHING);
		Map<Skill, Integer> xp = xpAllLevel(30);
		ProgressionState st = state(xp, PathwayId.PURE_CHAOS);
		Skill prev = null;
		boolean repeat = false;
		for (int i = 0; i < 100; i++)
		{
			Skill k = gen(PathwayId.PURE_CHAOS, s, xp, st).getTasks().get(0).getSkill();
			repeat |= k == prev;
			prev = k;
		}
		assertTrue("Pure Chaos ignores the no-repeat rule", repeat);
	}

	@Test
	public void harmonizedPicksTheLeastProgressedSkills()
	{
		PathwaySettings s = settings();
		s.harmonizedRandomness = 0;
		s.harmonizedThreshold = 2;
		s.baseline = BaselineMode.LEVEL_ONE;
		Map<Skill, Integer> xp = xpAllLevel(80);
		xp.put(Skill.HERBLORE, Skills.xpForLevel(40));
		xp.put(Skill.SLAYER, Skills.xpForLevel(40) + 1000);
		ProgressionState st = state(xp, PathwayId.HARMONIZED);
		for (int i = 0; i < 200; i++)
		{
			Skill k = engine.generate(PathwayId.HARMONIZED, s, xp, st, 0).getTasks().get(0).getSkill();
			assertTrue(k == Skill.HERBLORE || k == Skill.SLAYER);
		}
	}

	@Test
	public void normalizedProgressUsesStartingXp()
	{
		// Level 1 skill halfway in XP terms vs a level 90 skill: compared fairly from each start.
		assertEquals(0.0, PathwayContext.normalized(1_000_000, 1_000_000), 1e-9);
		assertEquals(0.5, PathwayContext.normalized((Skills.MAX_XP + 1_000_000) / 2, 1_000_000), 1e-6);
		assertEquals(1.0, PathwayContext.normalized(Skills.MAX_XP, Skills.MAX_XP), 1e-9);

		PathwaySettings s = settings();
		s.harmonizedRandomness = 0;
		s.harmonizedThreshold = 0;
		Map<Skill, Integer> xp = xpAllLevel(50);
		ProgressionState st = state(xp, PathwayId.HARMONIZED);
		// Every skill gains a lot except Fletching: Fletching is now the least progressed.
		for (Skill sk : Skills.TRAINABLE)
		{
			if (sk != Skill.FLETCHING)
			{
				xp.put(sk, xp.get(sk) + 500_000);
			}
		}
		assertEquals(Skill.FLETCHING, engine.generate(PathwayId.HARMONIZED, s, xp, st, 0).getTasks().get(0).getSkill());
	}

	@Test
	public void rotationGivesEverySkillOneTurnThenRestarts()
	{
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(20);
		xp.put(Skill.ATTACK, Skills.MAX_XP);
		ProgressionState st = state(xp, PathwayId.ROTATION);
		Set<Skill> round = EnumSet.noneOf(Skill.class);
		String news = null;
		for (int i = 0; i < 23; i++)
		{
			Skill k = gen(PathwayId.ROTATION, s, xp, st).getTasks().get(0).getSkill();
			assertTrue("no repeats within a rotation", round.add(k));
			assertFalse("maxed skills are skipped", k == Skill.ATTACK);
			news = finish(PathwayId.ROTATION, s, xp, st);
		}
		assertEquals(23, round.size());
		assertNotNull("rotation completion is announced", news);
		assertEquals(1, st.dataFor("ROTATION").getRotationsCompleted());
		assertNotNull(gen(PathwayId.ROTATION, s, xp, st));
	}

	@Test
	public void rerolledRotationSkillStaysInTheRotation()
	{
		PathwaySettings s = settings();
		s.rules.enabledSkills = EnumSet.of(Skill.MINING, Skill.FISHING);
		Map<Skill, Integer> xp = xpAllLevel(20);
		ProgressionState st = state(xp, PathwayId.ROTATION);
		gen(PathwayId.ROTATION, s, xp, st);
		ProgressionService.reroll(st);
		assertEquals(2, st.dataFor("ROTATION").getRotationRemaining().size());
	}

	@Test
	public void marathonStaysOnOneSkillUntil99()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.fixedXp = 1_000_000;
		Map<Skill, Integer> xp = xpAllLevel(90);
		ProgressionState st = state(xp, PathwayId.MARATHON);
		Skill first = gen(PathwayId.MARATHON, s, xp, st).getTasks().get(0).getSkill();
		String news = null;
		int guard = 0;
		while (!Skills.isMaxed(xp.get(first)) && guard++ < 50)
		{
			assertEquals(first, st.getCurrent().getTasks().get(0).getSkill());
			news = finish(PathwayId.MARATHON, s, xp, st);
			if (!Skills.isMaxed(xp.get(first)))
			{
				gen(PathwayId.MARATHON, s, xp, st);
			}
		}
		assertTrue(Skills.isMaxed(xp.get(first)));
		assertNotNull(news);
		assertEquals(1, st.dataFor("MARATHON").getMarathonsCompleted());
		Skill next = gen(PathwayId.MARATHON, s, xp, st).getTasks().get(0).getSkill();
		assertFalse(next == first);
	}

	@Test
	public void dependencyFollowsRelatedSkills()
	{
		PathwaySettings s = settings();
		s.dependencyFollowChance = 100;
		s.dependencyGroups = PathwaySettings.parseGroups("Mining > Smithing > Crafting; Fishing > Cooking");
		Map<Skill, Integer> xp = xpAllLevel(30);
		int smithing = 0;
		for (int i = 0; i < 400; i++)
		{
			ProgressionState st = state(xp, PathwayId.DEPENDENCY);
			st.getRecentSkills().add("MINING");
			Objective o = engine.generate(PathwayId.DEPENDENCY, s, xp, st, 0);
			Skill k = o.getTasks().get(0).getSkill();
			assertTrue(k == Skill.SMITHING || k == Skill.CRAFTING);
			assertEquals("Linked to Mining", o.getTag());
			smithing += k == Skill.SMITHING ? 1 : 0;
		}
		assertTrue("next in chain is favored: " + smithing, smithing > 240);
	}

	@Test
	public void milestonePathwayAssignsMilestones()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.RANDOM_XP;
		Map<Skill, Integer> xp = xpAllLevel(43);
		ProgressionState st = state(xp, PathwayId.MILESTONE);
		Objective o = gen(PathwayId.MILESTONE, s, xp, st);
		assertEquals(ObjectiveType.MILESTONE, o.getType());
		assertEquals(50, o.getTasks().get(0).getTargetLevel());
	}

	@Test
	public void rogueSkipPenaltyGrowsAndClears()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.fixedXp = 10_000;
		s.rogueModifiers = false;
		s.rogueEliteChance = 0;
		s.rogueSkipPenaltyPercent = 50;
		s.rules.enabledSkills = EnumSet.of(Skill.MINING);
		Map<Skill, Integer> xp = xpAllLevel(30);
		ProgressionState st = state(xp, PathwayId.ROGUE);
		assertEquals(10_000, gen(PathwayId.ROGUE, s, xp, st).getTasks().get(0).getRequiredXp());
		engine.onSkipped(PathwayId.ROGUE, s, xp, st, 0);
		ProgressionService.reroll(st);
		Objective penalized = gen(PathwayId.ROGUE, s, xp, st);
		assertEquals(15_000, penalized.getTasks().get(0).getRequiredXp());
		assertTrue(penalized.getTag().contains("Penalty x1"));
		finish(PathwayId.ROGUE, s, xp, st);
		assertEquals(0, st.dataFor("ROGUE").getRoguePenalty());
	}

	@Test
	public void rogueMixesSkillCountsAndModifiers()
	{
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(30);
		ProgressionState st = state(xp, PathwayId.ROGUE);
		Set<Integer> counts = new HashSet<>();
		Set<String> tags = new HashSet<>();
		for (int i = 0; i < 400; i++)
		{
			Objective o = gen(PathwayId.ROGUE, s, xp, st);
			counts.add(o.getTasks().size());
			if (o.getTag() != null)
			{
				for (String t : o.getTag().split(" · "))
				{
					tags.add(t.replaceAll("[0-9+%x]", "").trim());
				}
			}
		}
		assertTrue(counts.containsAll(java.util.Arrays.asList(1, 2, 3, 4)));
		assertTrue(tags.toString(), tags.containsAll(java.util.Arrays.asList("ELITE", "Overcharged", "Double Down", "Lucky")));
	}

	@Test
	public void weightedFavorsLaggingSkills()
	{
		PathwaySettings s = settings();
		s.weightedStrength = 8;
		s.baseline = BaselineMode.LEVEL_ONE;
		Map<Skill, Integer> xp = xpAllLevel(92);
		xp.put(Skill.RUNECRAFT, Skills.xpForLevel(20));
		ProgressionState st = state(xp, PathwayId.WEIGHTED);
		int rc = 0;
		for (int i = 0; i < 500; i++)
		{
			rc += engine.generate(PathwayId.WEIGHTED, s, xp, st, 0).getTasks().get(0).getSkill() == Skill.RUNECRAFT ? 1 : 0;
		}
		assertTrue("runecraft " + rc, rc > 300);
		// Strength 0 = equal chances.
		s.weightedStrength = 0;
		rc = 0;
		for (int i = 0; i < 2400; i++)
		{
			rc += engine.generate(PathwayId.WEIGHTED, s, xp, st, 0).getTasks().get(0).getSkill() == Skill.RUNECRAFT ? 1 : 0;
		}
		assertTrue("runecraft " + rc, rc > 50 && rc < 160);
	}

	@Test
	public void nextLevelTakesTheLeastXpToALevel()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.difficulty = PathwayDifficulty.HARD;
		s.rules.maxedAllowed = EnumSet.allOf(Skill.class);
		Map<Skill, Integer> xp = xpAllLevel(70);
		xp.put(Skill.MAGIC, Skills.xpForLevel(91) - 50); // high, but nearly there
		xp.put(Skill.COOKING, Skills.xpForLevel(10)); // low: 204 XP to go
		xp.put(Skill.FISHING, Skills.MAX_XP);
		ProgressionState st = state(xp, PathwayId.NEXT_LEVEL);
		ObjectiveTask t = gen(PathwayId.NEXT_LEVEL, s, xp, st).getTasks().get(0);
		assertEquals(Skill.MAGIC, t.getSkill());
		assertEquals(50, t.getRequiredXp());
		assertEquals(91, t.getTargetLevel());
		assertEquals("Gain 1 level (90 \u2192 91)", st.getCurrent().getTitle());
		finish(PathwayId.NEXT_LEVEL, s, xp, st);
		for (int level = 11; level <= 13; level++)
		{
			t = gen(PathwayId.NEXT_LEVEL, s, xp, st).getTasks().get(0);
			assertEquals("the low skill keeps coming up", Skill.COOKING, t.getSkill());
			assertEquals(level, t.getTargetLevel());
			finish(PathwayId.NEXT_LEVEL, s, xp, st);
		}
		// "Not the same skill twice in a row" still counts.
		s.rules.avoidConsecutive = true;
		assertTrue(gen(PathwayId.NEXT_LEVEL, s, xp, st).getTasks().get(0).getSkill() != Skill.COOKING);
	}

	@Test
	public void nextLevelRerollMovesToTheNextClosest()
	{
		PathwaySettings s = settings();
		s.rules.enabledSkills = EnumSet.of(Skill.MINING, Skill.COOKING, Skill.MAGIC);
		Map<Skill, Integer> xp = xpAllLevel(50);
		xp.put(Skill.MINING, Skills.xpForLevel(51) - 10);
		xp.put(Skill.COOKING, Skills.xpForLevel(51) - 20);
		xp.put(Skill.MAGIC, Skills.xpForLevel(51) - 30);
		ProgressionState st = state(xp, PathwayId.NEXT_LEVEL);
		for (Skill want : new Skill[]{Skill.MINING, Skill.COOKING, Skill.MAGIC, Skill.MINING})
		{
			assertEquals(want, gen(PathwayId.NEXT_LEVEL, s, xp, st).getTasks().get(0).getSkill());
			engine.onSkipped(PathwayId.NEXT_LEVEL, s, xp, st, 0);
			ProgressionService.reroll(st);
		}
		gen(PathwayId.NEXT_LEVEL, s, xp, st);
		finish(PathwayId.NEXT_LEVEL, s, xp, st);
		assertTrue("finishing one forgets the rerolls", st.dataFor(PathwayId.NEXT_LEVEL.name()).getSkipped().isEmpty());
	}

	@Test
	public void reversePicksClosestToMax()
	{
		PathwaySettings s = settings();
		s.harmonizedThreshold = 1;
		s.baseline = BaselineMode.LEVEL_ONE;
		Map<Skill, Integer> xp = xpAllLevel(50);
		xp.put(Skill.COOKING, Skills.xpForLevel(97));
		ProgressionState st = state(xp, PathwayId.REVERSE);
		for (int i = 0; i < 50; i++)
		{
			assertEquals(Skill.COOKING, engine.generate(PathwayId.REVERSE, s, xp, st, 0).getTasks().get(0).getSkill());
		}
	}

	@Test
	public void catchUpOnlyPicksSkillsBelowAverage()
	{
		PathwaySettings s = settings();
		s.baseline = BaselineMode.LEVEL_ONE;
		Map<Skill, Integer> xp = xpAllLevel(80);
		xp.put(Skill.THIEVING, Skills.xpForLevel(50));
		xp.put(Skill.HUNTER, Skills.xpForLevel(60));
		ProgressionState st = state(xp, PathwayId.CATCH_UP);
		for (int i = 0; i < 200; i++)
		{
			Skill k = engine.generate(PathwayId.CATCH_UP, s, xp, st, 0).getTasks().get(0).getSkill();
			assertTrue(k == Skill.THIEVING || k == Skill.HUNTER);
		}
	}

	@Test
	public void bracketsGateAndCapTargets()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.fixedXp = 5_000_000;
		Map<Skill, Integer> xp = xpAllLevel(55);
		xp.put(Skill.AGILITY, Skills.xpForLevel(45));
		xp.put(Skill.PRAYER, Skills.xpForLevel(48));
		ProgressionState st = state(xp, PathwayId.BRACKETS);
		for (int i = 0; i < 100; i++)
		{
			ObjectiveTask t = engine.generate(PathwayId.BRACKETS, s, xp, st, 0).getTasks().get(0);
			assertTrue(t.getSkill() == Skill.AGILITY || t.getSkill() == Skill.PRAYER);
			assertEquals("capped at the bracket", Skills.xpForLevel(50), t.getTargetXp());
		}
		xp.put(Skill.AGILITY, Skills.xpForLevel(50));
		xp.put(Skill.PRAYER, Skills.xpForLevel(50));
		ObjectiveTask t = engine.generate(PathwayId.BRACKETS, s, xp, st, 0).getTasks().get(0);
		assertTrue(t.getTargetXp() <= Skills.xpForLevel(60));
	}

	@Test
	public void duosAndTriosUseDistinctSkillsAndHandleShortPools()
	{
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(40);
		for (int i = 0; i < 100; i++)
		{
			assertEquals(2, skillsOf(engine.generate(PathwayId.DUOS, s, xp, state(xp, PathwayId.DUOS), 0)).size());
			assertEquals(3, skillsOf(engine.generate(PathwayId.TRIOS, s, xp, state(xp, PathwayId.TRIOS), 0)).size());
		}
		s.rules.enabledSkills = EnumSet.of(Skill.MINING, Skill.SMITHING);
		Objective o = engine.generate(PathwayId.TRIOS, s, xp, state(xp, PathwayId.TRIOS), 0);
		assertEquals(2, o.getTasks().size());
		assertEquals(2, o.getRequiredCount());
		assertTrue(o.getTag().startsWith("Only 2"));
	}

	@Test
	public void completionistSendsLaggardsToTheGate()
	{
		PathwaySettings s = settings();
		s.completionistChallengeChance = 0;
		Map<Skill, Integer> xp = xpAllLevel(65);
		xp.put(Skill.FARMING, Skills.xpForLevel(52));
		xp.put(Skill.MAGIC, Skills.xpForLevel(58));
		ProgressionState st = state(xp, PathwayId.COMPLETIONIST);
		for (int i = 0; i < 50; i++)
		{
			ObjectiveTask t = engine.generate(PathwayId.COMPLETIONIST, s, xp, st, 0).getTasks().get(0);
			assertEquals("lowest skill first", Skill.FARMING, t.getSkill());
			assertEquals(60, t.getTargetLevel());
		}
		s.completionistChallengeChance = 100;
		Objective o = engine.generate(PathwayId.COMPLETIONIST, s, xp, st, 0);
		assertEquals(2, o.getTasks().size());
		for (ObjectiveTask t : o.getTasks())
		{
			assertEquals(60, t.getTargetLevel());
		}
	}

	@Test
	public void bossObjectivesAreBigAndChainsDefeatBosses()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.fixedXp = 50_000;
		s.bossMultiplier = 4;
		s.bossChainLength = 3;
		Map<Skill, Integer> xp = xpAllLevel(40);
		ProgressionState st = state(xp, PathwayId.BOSS);
		Set<String> tags = new HashSet<>();
		for (int i = 0; i < 200; i++)
		{
			Objective o = engine.generate(PathwayId.BOSS, s, xp, st, 0);
			tags.add(o.getTag());
			if (o.getTag().contains("giant"))
			{
				assertEquals(200_000, o.getTasks().get(0).getRequiredXp());
			}
			if (o.getTag().contains("twin"))
			{
				assertEquals(2, o.getTasks().size());
				assertEquals(100_000, o.getTasks().get(0).getRequiredXp());
			}
			if (o.getTag().contains("far milestone"))
			{
				assertEquals(60, o.getTasks().get(0).getTargetLevel());
			}
		}
		assertEquals(3, tags.size());

		String news = null;
		for (int i = 0; i < 3; i++)
		{
			gen(PathwayId.BOSS, s, xp, st);
			news = finish(PathwayId.BOSS, s, xp, st);
		}
		assertNotNull(news);
		assertTrue(news.startsWith("BOSS DEFEATED"));
		assertEquals(1, st.dataFor("BOSS").getBossDefeats());
		gen(PathwayId.BOSS, s, xp, st);
		finish(PathwayId.BOSS, s, xp, st);
		engine.onSkipped(PathwayId.BOSS, s, xp, st, 0);
		assertEquals("skip breaks the chain", 0, st.dataFor("BOSS").getBossChain());
	}

	@Test
	public void seasonalJourneyMovesThroughChapters()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.fixedXp = 10_000_000;
		Map<Skill, Integer> xp = xpAllLevel(35);
		ProgressionState st = state(xp, PathwayId.SEASONAL);
		Objective o = gen(PathwayId.SEASONAL, s, xp, st);
		assertTrue(o.getTag().startsWith("Chapter 1"));
		assertEquals("chapter cap", Skills.xpForLevel(40), o.getTasks().get(0).getTargetXp());

		String news = null;
		int guard = 0;
		while (news == null && guard++ < 30)
		{
			news = finish(PathwayId.SEASONAL, s, xp, st);
			if (news == null)
			{
				gen(PathwayId.SEASONAL, s, xp, st);
			}
		}
		assertNotNull(news);
		assertTrue(news, news.startsWith("Chapter 1 complete"));
		assertTrue(st.dataFor("SEASONAL").getChapterCompletedAt().get(0) >= 0);
		Objective next = gen(PathwayId.SEASONAL, s, xp, st);
		assertTrue(next.getTag().startsWith("Chapter 2"));
		assertEquals(1, Pathways.chapterIndex(new PathwayContext(s, xp, st.getBaselineXp(), st.getRecentSkills(),
			st.dataFor("SEASONAL"), new Random(), 0, 0)));
	}

	// ================================================================ switching, stats, persistence

	@Test
	public void switchingKeepsHistoryStatsAndPerPathwayMemory()
	{
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(30);
		ProgressionState st = state(xp, PathwayId.ROTATION);
		for (int i = 0; i < 3; i++)
		{
			gen(PathwayId.ROTATION, s, xp, st);
			finish(PathwayId.ROTATION, s, xp, st);
		}
		int rotationLeft = st.dataFor("ROTATION").getRotationRemaining().size();
		gen(PathwayId.ROTATION, s, xp, st);
		st.setCurrentStreak(3);

		// Replace: switch to Marathon, no streak penalty, history intact.
		st.setActivePathway("MARATHON");
		ProgressionService.replace(st);
		assertEquals(3, st.getCurrentStreak());
		assertEquals(1, st.getReplaced());
		gen(PathwayId.MARATHON, s, xp, st);
		finish(PathwayId.MARATHON, s, xp, st);

		assertEquals(4, st.getHistory().size());
		assertEquals(Integer.valueOf(3), st.getPathwayCompleted().get("ROTATION"));
		assertEquals(Integer.valueOf(1), st.getPathwayCompleted().get("MARATHON"));
		assertEquals("rotation memory survives the switch", rotationLeft, st.dataFor("ROTATION").getRotationRemaining().size());
		assertEquals("MARATHON", st.getHistory().get(3).getPathway());
		assertNull("back to Random Roll is just null", PathwayId.fromId(null));
	}

	@Test
	public void historyRecordsStartTargetEndAndDifficulty()
	{
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.FIXED_XP;
		s.fixedXp = 30_000;
		s.difficulty = PathwayDifficulty.HARD;
		Map<Skill, Integer> xp = xpAllLevel(30);
		ProgressionState st = state(xp, PathwayId.DUOS);
		gen(PathwayId.DUOS, s, xp, st);
		finish(PathwayId.DUOS, s, xp, st);
		CompletedObjective c = st.getHistory().get(0);
		assertEquals("DUOS", c.getPathway());
		assertEquals("Hard", c.getDifficulty());
		assertEquals(2, c.getTasks().size());
		assertEquals(60_000, c.getTasks().get(0).getTargetXp() - c.getTasks().get(0).getStartXp());
		assertEquals(c.getTasks().get(0).getTargetXp(), c.getTasks().get(0).getEndXp());
		assertEquals(120_000, c.getXpGained());
	}

	@Test
	public void pathwayStateSurvivesJsonAndOldSavesLoadAsRandomRoll()
	{
		Gson gson = new Gson();
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(30);
		ProgressionState st = state(xp, PathwayId.ROTATION);
		gen(PathwayId.ROTATION, s, xp, st);
		finish(PathwayId.ROTATION, s, xp, st);
		gen(PathwayId.ROTATION, s, xp, st);
		ProgressionState back = gson.fromJson(gson.toJson(st), ProgressionState.class);
		assertEquals("ROTATION", back.getActivePathway());
		assertEquals("ROTATION", back.getCurrent().getPathway());
		assertEquals(st.dataFor("ROTATION").getRotationRemaining(), back.dataFor("ROTATION").getRotationRemaining());
		assertEquals(st.getBaselineXp(), back.getBaselineXp());
		assertEquals("ROTATION", back.getHistory().get(0).getPathway());

		// A save from before pathways existed.
		String old = "{\"current\":{\"type\":\"XP_RANGE\",\"title\":\"Gain 87,432 XP\",\"tasks\":[{\"skill\":\"MINING\",\"startXp\":100,"
			+ "\"targetXp\":87532,\"targetLevel\":0}],\"requiredCount\":1,\"anyOf\":false,\"assignedAt\":5,\"activeMillis\":0},"
			+ "\"history\":[{\"type\":\"FIXED_XP\",\"title\":\"Gain 50,000 XP\",\"skills\":[\"COOKING\"],\"xpGained\":50000}],"
			+ "\"totalCompleted\":1,\"currentStreak\":1}";
		ProgressionState legacy = gson.fromJson(old, ProgressionState.class);
		assertNull(legacy.getActivePathway());
		assertNull(legacy.getCurrent().getPathway());
		assertEquals(87_432, legacy.getCurrent().getTasks().get(0).getRequiredXp());
		assertTrue(legacy.getHistory().get(0).getTasks().isEmpty());
		assertTrue(legacy.getPathwayData().isEmpty());
	}

	@Test
	public void previewDoesNotTouchRealState()
	{
		PathwaySettings s = settings();
		Map<Skill, Integer> xp = xpAllLevel(30);
		ProgressionState st = state(xp, PathwayId.ROTATION);
		gen(PathwayId.ROTATION, s, xp, st);
		finish(PathwayId.ROTATION, s, xp, st);
		String before = new Gson().toJson(st);
		Map<Skill, Integer> xpBefore = new EnumMap<>(xp);
		for (PathwayId id : PathwayId.values())
		{
			List<List<Skill>> p = PathwayEngine.preview(id, s, xp, st, 6, 1);
			assertEquals(id.name(), 6, p.size());
		}
		assertEquals(before, new Gson().toJson(st));
		assertEquals(xpBefore, xp);
		// Marathon preview repeats one skill; Rotation preview never repeats.
		List<List<Skill>> marathon = PathwayEngine.preview(PathwayId.MARATHON, s, xp, st, 6, 1);
		assertEquals(1, new HashSet<>(flatten(marathon)).size());
		List<List<Skill>> rot = PathwayEngine.preview(PathwayId.ROTATION, s, xp, st, 6, 1);
		assertEquals(6, new HashSet<>(flatten(rot)).size());
	}

	private static List<Skill> flatten(List<List<Skill>> l)
	{
		List<Skill> out = new ArrayList<>();
		l.forEach(out::addAll);
		return out;
	}

	@Test
	public void groupParsingIgnoresJunk()
	{
		List<List<Skill>> g = PathwaySettings.parseGroups("Mining > Smithing > Bogus; Lonely; fishing>cooking");
		assertEquals(2, g.size());
		assertEquals(java.util.Arrays.asList(Skill.MINING, Skill.SMITHING), g.get(0));
		assertEquals(java.util.Arrays.asList(Skill.FISHING, Skill.COOKING), g.get(1));
		assertTrue(PathwaySettings.parseGroups(PathwaySettings.DEFAULT_GROUPS).size() >= 10);
		assertEquals(Collections.singletonList(99), PathwaySettings.parseLevels("abc", Collections.singletonList(99)));
	}

	@Test
	public void maxedSkillsOnlyAssignedWhenAllowedAndCountTowards200m()
	{
		Map<Skill, Integer> xp = xpAllLevel(99);
		xp.put(Skill.MINING, Skills.xpForLevel(50));
		PathwaySettings s = settings();
		s.kind = ObjectiveKind.RANDOM_LEVELS;
		ProgressionState st = state(xp, PathwayId.PURE_CHAOS);
		for (int i = 0; i < 20; i++)
		{
			assertEquals("off: only the skill below 99", Skill.MINING, engine.generate(PathwayId.PURE_CHAOS, s, xp, st, 0).getTasks().get(0).getSkill());
		}
		s.rules.maxedAllowed = java.util.EnumSet.of(Skill.FISHING);
		xp.put(Skill.FISHING, Skills.XP_CAP - 1_000);
		boolean sawFishing = false;
		for (int i = 0; i < 60; i++)
		{
			Objective o = engine.generate(PathwayId.PURE_CHAOS, s, xp, st, 0);
			com.randommaxing.model.ObjectiveTask t = o.getTasks().get(0);
			assertTrue(t.getSkill() == Skill.MINING || t.getSkill() == Skill.FISHING);
			if (t.getSkill() == Skill.FISHING)
			{
				sawFishing = true;
				assertEquals("XP objective past 99, capped at 200M", Skills.XP_CAP, t.getTargetXp());
				assertEquals(0, t.getTargetLevel());
				assertTrue(o.getTitle().startsWith("Gain "));
			}
		}
		assertTrue(sawFishing);
		xp.put(Skill.FISHING, Skills.XP_CAP);
		assertFalse("200M skills drop out", s.rules.canAssign(Skill.FISHING, Skills.XP_CAP));

		// Random Roll level objectives on a maxed skill become XP ones too.
		com.randommaxing.engine.GeneratorSettings g = com.randommaxing.engine.GeneratorSettings.allSkills();
		g.mode = com.randommaxing.engine.RandomizationMode.LEVELS;
		g.challengesEnabled = false;
		g.enabledSkills = java.util.EnumSet.of(Skill.COOKING);
		g.maxedAllowed = java.util.EnumSet.of(Skill.COOKING);
		Map<Skill, Integer> all99 = xpAllLevel(99);
		Objective rr = new com.randommaxing.engine.ObjectiveGenerator(new Random(3)).generate(g, all99, new java.util.ArrayList<>(), 0);
		assertTrue(rr.getTasks().get(0).getTargetXp() > Skills.MAX_XP);
		assertEquals(0, rr.getTasks().get(0).getTargetLevel());
	}

	@Test
	public void mixOfAllHandsEachTurnToAnotherModeAndKeepsItsOwner()
	{
		Map<Skill, Integer> xp = xpAllLevel(40);
		PathwaySettings s = settings();
		s.randomRoll = com.randommaxing.engine.GeneratorSettings.allSkills();
		ProgressionState st = state(xp, PathwayId.MIX_ALL);
		java.util.Set<String> owners = new java.util.HashSet<>();
		for (int i = 0; i < 80; i++)
		{
			Objective o = engine.generate(PathwayId.MIX_ALL, s, xp, st, 0);
			assertNotNull(o);
			assertTrue(o.getTag().startsWith("Mix: "));
			assertFalse("never itself", PathwayId.MIX_ALL.name().equals(o.getPathway()));
			owners.add(String.valueOf(o.getPathway()));
		}
		assertTrue("Random Roll included", owners.contains("null"));
		assertTrue("many modes used", owners.size() > 8);

		s.mixPathways = java.util.EnumSet.of(PathwayId.ROTATION, PathwayId.DUOS);
		s.mixRandomRoll = false;
		for (int i = 0; i < 40; i++)
		{
			String owner = engine.generate(PathwayId.MIX_ALL, s, xp, st, 0).getPathway();
			assertTrue(owner, "ROTATION".equals(owner) || "DUOS".equals(owner));
		}
		assertEquals(5, PathwayEngine.preview(PathwayId.MIX_ALL, s, xp, st, 5, 1).size());
	}

	@Test
	public void skillingClogsPathwayFavorsSkillsWithMissingItems()
	{
		Map<Skill, Integer> xp = xpAllLevel(40);
		PathwaySettings s = settings();
		ProgressionState st = state(xp, PathwayId.SKILLING_CLOGS);
		Objective none = engine.generate(PathwayId.SKILLING_CLOGS, s, xp, st, 0);
		assertEquals("falls back without data", "No missing skilling clogs known", none.getTag());

		s.clogsAvailable = true;
		s.missingClogs.put(Skill.CRAFTING, 1);
		s.missingClogs.put(Skill.SAILING, 30);
		int sailing = 0;
		for (int i = 0; i < 200; i++)
		{
			Objective o = engine.generate(PathwayId.SKILLING_CLOGS, s, xp, st, 0);
			Skill k = o.getTasks().get(0).getSkill();
			assertTrue(k == Skill.CRAFTING || k == Skill.SAILING);
			sailing += k == Skill.SAILING ? 1 : 0;
		}
		assertTrue("more missing = more likely", sailing > 120 && sailing < 200);
	}

	@Test
	public void skillingClogsStopsWhenNoRequiredClogsAreLeft()
	{
		Map<Skill, Integer> xp = xpAllLevel(40);
		PathwaySettings s = settings();
		ProgressionState st = state(xp, PathwayId.SKILLING_CLOGS);
		s.clogsAvailable = true;
		assertNull("done: no fallback XP objective", engine.generate(PathwayId.SKILLING_CLOGS, s, xp, st, 0));
	}

	@Test
	public void skillingClogsSkipsMaxedSkillsUnlessAllowed()
	{
		Map<Skill, Integer> xp = xpAllLevel(40);
		xp.put(Skill.SAILING, com.randommaxing.engine.Skills.MAX_XP);
		PathwaySettings s = settings();
		ProgressionState st = state(xp, PathwayId.SKILLING_CLOGS);
		s.clogsAvailable = true;
		s.missingClogs.put(Skill.CRAFTING, 1);
		s.missingClogs.put(Skill.SAILING, 30);
		for (int i = 0; i < 50; i++)
		{
			assertEquals(Skill.CRAFTING, engine.generate(PathwayId.SKILLING_CLOGS, s, xp, st, 0).getTasks().get(0).getSkill());
		}
		s.clogMaxed.add(Skill.SAILING);
		boolean sawSailing = false;
		for (int i = 0; i < 100 && !sawSailing; i++)
		{
			sawSailing = engine.generate(PathwayId.SKILLING_CLOGS, s, xp, st, 0).getTasks().get(0).getSkill() == Skill.SAILING;
		}
		assertTrue("allowed 99s can be picked", sawSailing);
	}

	@Test
	public void xpBackupClogPathIsAClogPathAndRecommended()
	{
		assertTrue(PathwayId.SKILLING_CLOGS_XP.isClogPath());
		assertTrue(PathwayId.isClogPath("SKILLING_CLOGS_XP"));
		assertTrue(PathwayId.isClogPath("SKILLING_CLOGS"));
		assertFalse(PathwayId.isClogPath("HARMONIZED"));
		assertFalse(PathwayId.isClogPath(null));
		assertTrue(PathwayId.recommended().contains(PathwayId.SKILLING_CLOGS_XP));
		com.randommaxing.clog.LogObjective o = new com.randommaxing.clog.LogObjective();
		assertFalse("no backup until one is set", o.hasXpBackup());
	}

	@Test
	public void mergedPathwaysAreHiddenAndPointAtTheirReplacement()
	{
		assertEquals("Random Roll + 14 pathways", 14, PathwayId.selectable().size());
		for (PathwayId id : PathwayId.selectable())
		{
			assertFalse(id.isRetired());
			assertEquals(id, id.replacement());
		}
		assertEquals(PathwayId.HARMONIZED, PathwayId.CATCH_UP.replacement());
		assertEquals(PathwayId.BRACKETS, PathwayId.COMPLETIONIST.replacement());
		assertNull(PathwayId.PURE_CHAOS.replacement());
		assertNull(PathwayId.DUOS.replacement());
		assertEquals("old saves still parse", PathwayId.TRIOS, PathwayId.fromId("TRIOS"));
		PathwaySettings s = settings();
		s.randomRoll = com.randommaxing.engine.GeneratorSettings.allSkills();
		for (PathwayId id : PathwayEngine.mixOptions(s))
		{
			assertTrue("Mix of All never uses a merged pathway", id == null || !id.isRetired());
		}
		assertEquals(13, PathwayEngine.mixOptions(s).size());
	}
}
