package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.randommaxing.engine.Difficulty;
import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.ObjectiveGenerator;
import com.randommaxing.engine.RandomizationMode;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import java.util.ArrayList;
import java.util.Arrays;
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

public class ObjectiveGeneratorTest
{
	private static final int RUNS = 2000;

	private final ObjectiveGenerator gen = new ObjectiveGenerator(new Random(42));

	private static Map<Skill, Integer> xpAll(int value)
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			xp.put(s, value);
		}
		return xp;
	}

	private static GeneratorSettings noChallenges(RandomizationMode mode)
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = mode;
		s.challengesEnabled = false;
		s.avoidConsecutive = false;
		return s;
	}

	@Test
	public void skillListHasEveryTrainableSkillAndNoOverall()
	{
		assertEquals(24, Skills.TRAINABLE.size());
		assertFalse(Skills.TRAINABLE.stream().anyMatch(s -> s.name().equals("OVERALL")));
		assertEquals(13_034_431, Skills.MAX_XP);
	}

	@Test
	public void randomRangeStaysWithinBoundsAndStartsAtCurrentXp()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.minXp = 50_000;
		s.maxXp = 250_000;
		Map<Skill, Integer> xp = xpAll(1_000_000);
		Set<Integer> distinct = new HashSet<>();
		for (int i = 0; i < RUNS; i++)
		{
			Objective o = gen.generate(s, xp, Collections.emptyList(), 0);
			assertEquals(ObjectiveType.XP_RANGE, o.getType());
			ObjectiveTask t = o.getTasks().get(0);
			assertEquals(1_000_000, t.getStartXp());
			assertTrue(t.getRequiredXp() >= 50_000 && t.getRequiredXp() <= 250_000);
			distinct.add(t.getRequiredXp());
		}
		assertTrue("amounts should vary", distinct.size() > RUNS / 2);
	}

	@Test
	public void fixedModeUsesExactIncrement()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.FIXED_XP);
		s.fixedXp = 25_000;
		Objective o = gen.generate(s, xpAll(0), Collections.emptyList(), 0);
		assertEquals(25_000, o.getTasks().get(0).getRequiredXp());
		assertEquals("Gain 25,000 XP", o.getTitle());
	}

	@Test
	public void neverTargetsBeyondLevel99()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.minXp = 100_000;
		s.maxXp = 1_000_000;
		Map<Skill, Integer> xp = xpAll(13_000_000);
		for (int i = 0; i < RUNS; i++)
		{
			ObjectiveTask t = gen.generate(s, xp, Collections.emptyList(), 0).getTasks().get(0);
			assertEquals(Skills.MAX_XP, t.getTargetXp());
			assertEquals(99, t.getTargetLevel());
		}
	}

	@Test
	public void maxedSkillsAreRemovedFromThePool()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		Map<Skill, Integer> xp = xpAll(Skills.MAX_XP);
		xp.put(Skill.AGILITY, 500_000);
		for (int i = 0; i < 200; i++)
		{
			assertEquals(Skill.AGILITY, gen.generate(s, xp, Collections.emptyList(), 0).getTasks().get(0).getSkill());
		}
		xp.put(Skill.AGILITY, Skills.MAX_XP);
		assertNull("everything maxed means no objective", gen.generate(s, xp, Collections.emptyList(), 0));
	}

	@Test
	public void disabledSkillsAreNeverPicked()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.enabledSkills = EnumSet.of(Skill.MINING, Skill.FISHING);
		for (int i = 0; i < 500; i++)
		{
			Skill picked = gen.generate(s, xpAll(0), Collections.emptyList(), 0).getTasks().get(0).getSkill();
			assertTrue(picked == Skill.MINING || picked == Skill.FISHING);
		}
	}

	@Test
	public void levelsModeGainsConfiguredLevelsAndCapsAt99()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.LEVELS);
		s.minLevels = 2;
		s.maxLevels = 4;
		int start = Skills.xpForLevel(50) + 10;
		for (int i = 0; i < 500; i++)
		{
			ObjectiveTask t = gen.generate(s, xpAll(start), Collections.emptyList(), 0).getTasks().get(0);
			assertTrue(t.getTargetLevel() >= 52 && t.getTargetLevel() <= 54);
			assertEquals(Skills.xpForLevel(t.getTargetLevel()), t.getTargetXp());
		}
		ObjectiveTask capped = gen.generate(s, xpAll(Skills.xpForLevel(98)), Collections.emptyList(), 0).getTasks().get(0);
		assertEquals(99, capped.getTargetLevel());
		assertEquals(Skills.MAX_XP, capped.getTargetXp());
	}

	@Test
	public void milestoneModeTargetsNextMilestone()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.MILESTONE);
		Objective o = gen.generate(s, xpAll(Skills.xpForLevel(54)), Collections.emptyList(), 0);
		assertEquals(60, o.getTasks().get(0).getTargetLevel());
		assertEquals("Reach level 60", o.getTitle());
		o = gen.generate(s, xpAll(Skills.xpForLevel(92)), Collections.emptyList(), 0);
		assertEquals(99, o.getTasks().get(0).getTargetLevel());
		// Exactly on a milestone moves to the next one.
		o = gen.generate(s, xpAll(Skills.xpForLevel(70)), Collections.emptyList(), 0);
		assertEquals(80, o.getTasks().get(0).getTargetLevel());
	}

	@Test
	public void avoidsConsecutiveRepeat()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.avoidConsecutive = true;
		List<String> recent = Collections.singletonList("AGILITY");
		for (int i = 0; i < RUNS; i++)
		{
			assertFalse(gen.generate(s, xpAll(0), recent, 0).getTasks().get(0).getSkill() == Skill.AGILITY);
		}
	}

	@Test
	public void repeatCooldownBlocksRecentSkills()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.recentExclusion = 5;
		List<String> recent = Arrays.asList("ATTACK", "MINING", "FISHING", "COOKING", "AGILITY", "SLAYER");
		Set<String> blocked = new HashSet<>(recent.subList(1, 6));
		boolean sawAttack = false;
		for (int i = 0; i < RUNS; i++)
		{
			Skill picked = gen.generate(s, xpAll(0), recent, 0).getTasks().get(0).getSkill();
			assertFalse(blocked.contains(picked.name()));
			sawAttack |= picked == Skill.ATTACK;
		}
		assertTrue("a skill outside the cooldown window can come back", sawAttack);
	}

	@Test
	public void rulesRelaxWhenOnlyOneSkillIsLeft()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.avoidConsecutive = true;
		s.recentExclusion = 10;
		s.enabledSkills = EnumSet.of(Skill.HUNTER);
		Objective o = gen.generate(s, xpAll(0), Collections.singletonList("HUNTER"), 0);
		assertNotNull(o);
		assertEquals(Skill.HUNTER, o.getTasks().get(0).getSkill());
	}

	@Test
	public void weightsChangeHowOftenSkillsAppear()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.skillWeights = GeneratorSettings.parseWeights("Agility:0, Runecraft: 20, nonsense:5, Mining=abc");
		assertEquals(2, s.skillWeights.size());
		int rc = 0;
		for (int i = 0; i < RUNS; i++)
		{
			Skill picked = gen.generate(s, xpAll(0), Collections.emptyList(), 0).getTasks().get(0).getSkill();
			assertFalse(picked == Skill.AGILITY);
			if (picked == Skill.RUNECRAFT)
			{
				rc++;
			}
		}
		// Runecraft weighs 20 of a 42 total (22 others at 1): expect ~48%.
		assertTrue("runecraft share " + rc, rc > RUNS * 0.40 && rc < RUNS * 0.56);
	}

	@Test
	public void mixedModeFollowsWeights()
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = RandomizationMode.MIXED;
		s.avoidConsecutive = false;
		s.xpWeight = 40;
		s.levelWeight = 30;
		s.milestoneWeight = 20;
		s.challengeWeight = 10;
		Map<ObjectiveType, Integer> counts = new EnumMap<>(ObjectiveType.class);
		int n = 10_000;
		for (int i = 0; i < n; i++)
		{
			counts.merge(gen.generate(s, xpAll(100_000), Collections.emptyList(), 0).getType(), 1, Integer::sum);
		}
		assertNear(counts.get(ObjectiveType.XP_RANGE), n * 0.40);
		assertNear(counts.get(ObjectiveType.LEVELS), n * 0.30);
		assertNear(counts.get(ObjectiveType.MILESTONE), n * 0.20);
		assertNear(counts.get(ObjectiveType.CHALLENGE), n * 0.10);
	}

	private static void assertNear(Integer actual, double expected)
	{
		assertNotNull(actual);
		assertTrue(actual + " vs " + expected, Math.abs(actual - expected) < expected * 0.12);
	}

	@Test
	public void challengesAreWellFormed()
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = RandomizationMode.MIXED;
		s.xpWeight = 0;
		s.levelWeight = 0;
		s.milestoneWeight = 0;
		s.challengeWeight = 1;
		Map<Skill, Integer> xp = xpAll(2_000_000);
		xp.put(Skill.SAILING, 12_900_000);
		Set<String> titles = new HashSet<>();
		for (int i = 0; i < RUNS; i++)
		{
			Objective o = gen.generate(s, xp, new ArrayList<>(), 0);
			assertEquals(ObjectiveType.CHALLENGE, o.getType());
			titles.add(o.isAnyOf() ? "any-two-levels" : o.getTasks().size() + "-tasks-" + o.getTitle().startsWith("Milestone"));
			Set<Skill> seen = EnumSet.noneOf(Skill.class);
			for (ObjectiveTask t : o.getTasks())
			{
				assertTrue("distinct skills", seen.add(t.getSkill()));
				assertTrue(t.getTargetXp() <= Skills.MAX_XP);
				assertTrue(t.getTargetXp() > t.getStartXp());
			}
			if (o.isAnyOf())
			{
				assertEquals(2, o.getRequiredCount());
				assertEquals(24, o.getTasks().size());
			}
			else
			{
				assertEquals(o.getTasks().size(), o.getRequiredCount());
			}
		}
		assertEquals("all four challenge kinds appear: " + titles, 4, titles.size());
	}

	@Test
	public void challengeFallsBackWithOneSkill()
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = RandomizationMode.MIXED;
		s.xpWeight = 0;
		s.levelWeight = 0;
		s.milestoneWeight = 0;
		s.challengeWeight = 1;
		s.enabledSkills = EnumSet.of(Skill.FARMING);
		for (int i = 0; i < 200; i++)
		{
			Objective o = gen.generate(s, xpAll(0), Collections.emptyList(), 0);
			assertEquals(1, o.getTasks().size());
			assertEquals(Skill.FARMING, o.getTasks().get(0).getSkill());
		}
	}

	@Test
	public void difficultyPresetsOverrideCustomValues()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.minXp = 1;
		s.maxXp = 2;
		s.difficulty = Difficulty.EASY;
		for (int i = 0; i < 500; i++)
		{
			int req = gen.generate(s, xpAll(0), Collections.emptyList(), 0).getTasks().get(0).getRequiredXp();
			assertTrue(req >= 10_000 && req <= 50_000);
		}
		s.difficulty = Difficulty.EXTREME;
		int small = 0;
		int big = 0;
		for (int i = 0; i < RUNS; i++)
		{
			int req = gen.generate(s, xpAll(0), Collections.emptyList(), 0).getTasks().get(0).getRequiredXp();
			assertTrue(req >= 25_000 && req <= 2_000_000);
			small += req < 100_000 ? 1 : 0;
			big += req > 1_000_000 ? 1 : 0;
		}
		assertTrue("log scale gives both small and big objectives", small > 100 && big > 100);
	}

	@Test
	public void swappedMinMaxStillWorks()
	{
		GeneratorSettings s = noChallenges(RandomizationMode.XP_RANGE);
		s.minXp = 300_000;
		s.maxXp = 100_000;
		for (int i = 0; i < 300; i++)
		{
			int req = gen.generate(s, xpAll(0), Collections.emptyList(), 0).getTasks().get(0).getRequiredXp();
			assertTrue(req >= 100_000 && req <= 300_000);
		}
	}
}
