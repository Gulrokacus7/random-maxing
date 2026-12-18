package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.LevelScaling;
import com.randommaxing.engine.ObjectiveGenerator;
import com.randommaxing.engine.RandomizationMode;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Skill;
import org.junit.Test;

/** Smaller XP objectives for low-level skills. */
public class LevelScalingTest
{
	@Test
	public void bandsScaleTheDefaultRange()
	{
		assertEquals(2_000, LevelScaling.scale(50_000, 1));
		assertEquals(10_000, LevelScaling.scale(250_000, 19));
		assertEquals(5_000, LevelScaling.scale(50_000, 20));
		assertEquals(25_000, LevelScaling.scale(250_000, 34));
		assertEquals(12_500, LevelScaling.scale(50_000, 35));
		assertEquals(62_500, LevelScaling.scale(250_000, 49));
		assertEquals(125_000, LevelScaling.scale(250_000, 64));
		assertEquals("full range from 65", 250_000, LevelScaling.scale(250_000, 65));
		assertEquals(250_000, LevelScaling.scale(250_000, 99));
		assertEquals("never below 500", 500, LevelScaling.scale(1_000, 1));
		assertEquals("level 1-19: 2k-10k, level 20-34: 5k-25k, level 35-49: 12.5k-62.5k, level 50-64: 25k-125k, level 65+: 50k-250k",
			LevelScaling.describe(50_000, 250_000));
	}

	private static Map<Skill, Integer> allAt(int level)
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			xp.put(s, Skills.xpForLevel(level));
		}
		return xp;
	}

	@Test
	public void randomRollGivesLowLevelsSmallerObjectivesWhenOn()
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = RandomizationMode.XP_RANGE;
		s.challengesEnabled = false;
		s.levelScaling = true;
		ObjectiveGenerator g = new ObjectiveGenerator(new Random(11));
		for (int i = 0; i < 200; i++)
		{
			Objective o = g.generate(s, allAt(10), new java.util.ArrayList<>(), 0);
			int need = o.getTasks().get(0).getRequiredXp();
			assertTrue("level 10: 2k-10k, got " + need, need >= 2_000 && need <= 10_000);
		}
		for (int i = 0; i < 200; i++)
		{
			Objective o = g.generate(s, allAt(70), new java.util.ArrayList<>(), 0);
			int need = o.getTasks().get(0).getRequiredXp();
			assertTrue("level 70: the full range, got " + need, need >= 50_000 && need <= 250_000);
		}
	}

	@Test
	public void offItChangesNothingAndTheSkillPicksMatch()
	{
		GeneratorSettings on = GeneratorSettings.allSkills();
		on.challengesEnabled = false;
		on.levelScaling = true;
		GeneratorSettings off = GeneratorSettings.allSkills();
		off.challengesEnabled = false;
		ObjectiveGenerator a = new ObjectiveGenerator(new Random(12));
		ObjectiveGenerator b = new ObjectiveGenerator(new Random(12));
		for (int i = 0; i < 100; i++)
		{
			Objective x = a.generate(on, allAt(10), new java.util.ArrayList<>(), 0);
			Objective y = b.generate(off, allAt(10), new java.util.ArrayList<>(), 0);
			assertEquals("same skill either way", y.getTasks().get(0).getSkill(), x.getTasks().get(0).getSkill());
			int big = y.getTasks().get(0).getRequiredXp();
			assertTrue("off: the full range", big >= 50_000 && big <= 250_000);
			assertEquals(LevelScaling.scale(big, 10), x.getTasks().get(0).getRequiredXp());
		}
	}
}
