package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.randommaxing.bonus.BonusEngine;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.BonusObjective;
import com.randommaxing.bonus.BonusSettings;
import com.randommaxing.bonus.BonusState;
import com.randommaxing.bonus.BonusTrigger;
import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.Skills;
import com.randommaxing.engine.XpScaling;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ProgressionState;
import com.randommaxing.pathway.ObjectiveKind;
import com.randommaxing.pathway.PathwayDifficulty;
import com.randommaxing.pathway.PathwayEngine;
import com.randommaxing.pathway.PathwayId;
import com.randommaxing.pathway.PathwaySettings;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

/** The shared XP objective sizes: level table, post-99 table, caps, spread, and who uses it. */
public class XpScalingTest
{
	private static void range(int level, int min, int max)
	{
		XpScaling.Range r = XpScaling.rangeForLevel(level);
		assertEquals("min at level " + level, min, r.min);
		assertEquals("max at level " + level, max, r.max);
	}

	// ------------------------------------------------------------ level brackets

	@Test
	public void bracketBoundaries()
	{
		range(1, 250, 1_500);
		range(9, 250, 1_500);
		range(10, 500, 3_000);
		range(19, 500, 3_000);
		range(20, 1_000, 5_000);
		range(29, 1_000, 5_000);
		range(30, 1_500, 10_000);
		range(39, 1_500, 10_000);
		range(40, 2_500, 20_000);
		range(49, 2_500, 20_000);
		range(50, 4_000, 35_000);
		range(59, 4_000, 35_000);
		range(60, 6_000, 60_000);
		range(69, 6_000, 60_000);
		range(70, 8_000, 85_000);
		range(74, 8_000, 85_000);
		range(75, 10_000, 110_000);
		range(79, 10_000, 110_000);
		range(80, 12_500, 140_000);
		range(84, 12_500, 140_000);
		range(85, 15_000, 175_000);
		range(89, 15_000, 175_000);
		range(90, 20_000, 215_000);
		range(94, 20_000, 215_000);
		range(95, 25_000, 250_000);
		range(98, 25_000, 250_000);
		range(99, 25_000, 300_000); // first post-99 band
	}

	// ------------------------------------------------------------ XP and levels

	@Test
	public void bandComesFromActualXp()
	{
		int start50 = Skills.xpForLevel(50);
		int half50 = (start50 + Skills.xpForLevel(51)) / 2;
		assertEquals("start of level 50", 4_000, XpScaling.rangeFor(start50).min);
		assertEquals("halfway through 50", 4_000, XpScaling.rangeFor(half50).min);
		assertEquals("one XP short of 50 is still the 40s band", 2_500, XpScaling.rangeFor(start50 - 1).min);
		assertEquals("one XP short of 60", 35_000, XpScaling.rangeFor(Skills.xpForLevel(60) - 1).max);
	}

	@Test
	public void objectivesMayCrossLevels()
	{
		int nearly86 = Skills.xpForLevel(86) - 1_000;
		int amount = XpScaling.capped(nearly86, 175_000);
		assertEquals("not stopped at the next level", 175_000, amount);
		assertEquals(86, Skills.level(nearly86 + amount));

		int lvl30 = Skills.xpForLevel(30);
		int many = XpScaling.capped(lvl30, 10_000);
		assertTrue("crosses several levels", Skills.level(lvl30 + many) >= 33);
	}

	@Test
	public void level99Cap()
	{
		int short5k = Skills.MAX_XP - 5_000;
		assertEquals("exactly reaches 99", Skills.MAX_XP, short5k + XpScaling.capped(short5k, 5_000));
		int short10k = Skills.MAX_XP - 10_000;
		assertEquals("would pass 99: capped at the rest", 10_000, XpScaling.capped(short10k, 250_000));
		XpScaling s = new XpScaling(new Random(1));
		int short100 = Skills.MAX_XP - 100;
		assertEquals("remaining below the minimum: the remaining XP", 100, s.target(short100, 1.0));
	}

	@Test
	public void neverZeroOrNegative()
	{
		int lvl10 = Skills.xpForLevel(10);
		assertEquals(1, XpScaling.capped(lvl10, 0));
		assertEquals(1, XpScaling.capped(lvl10, -500));
		XpScaling s = new XpScaling(new Random(7));
		Random r = new Random(8);
		for (int i = 0; i < 5_000; i++)
		{
			int xp = r.nextInt(Skills.XP_CAP);
			int t = s.target(xp, 1.0);
			assertTrue("positive at " + xp, t > 0);
			long end = (long) xp + t;
			assertTrue("never past 99 from below", xp >= Skills.MAX_XP || end <= Skills.MAX_XP);
			assertTrue("never past 200M", end <= Skills.XP_CAP);
		}
	}

	// ------------------------------------------------------------ post-99

	@Test
	public void post99Bands()
	{
		XpScaling.Range at99 = XpScaling.rangeFor(Skills.MAX_XP);
		assertEquals(25_000, at99.min);
		assertEquals(300_000, at99.max);
		assertEquals(300_000, XpScaling.rangeFor(Experience.getXpForLevel(100)).max);
		assertEquals(650_000, XpScaling.rangeFor(Experience.getXpForLevel(110)).max);
		assertEquals(1_000_000, XpScaling.rangeFor(Experience.getXpForLevel(120)).max);
		assertEquals(1_000_000, XpScaling.rangeFor(Experience.getXpForLevel(126)).max);
		assertTrue("maximums grow with virtual level", XpScaling.rangeFor(Experience.getXpForLevel(110)).max
			> XpScaling.rangeFor(Experience.getXpForLevel(100)).max);
		assertTrue("minimums stay modest", XpScaling.rangeFor(Experience.getXpForLevel(126)).min <= 75_000);
	}

	@Test
	public void post99TargetsGrowPast250k()
	{
		XpScaling s = new XpScaling(new Random(3));
		int biggest = 0;
		for (int i = 0; i < 500; i++)
		{
			biggest = Math.max(biggest, s.target(Experience.getXpForLevel(120), 1.0));
		}
		assertTrue("no fixed 250k cap past 99: " + biggest, biggest > 250_000);
	}

	@Test
	public void near200M()
	{
		XpScaling s = new XpScaling(new Random(4));
		assertEquals("only what is left", 1_000, s.target(Skills.XP_CAP - 1_000, 1.0));
		assertEquals("nothing at 200M", 0, s.target(Skills.XP_CAP, 1.0));
		for (int i = 0; i < 1_000; i++)
		{
			int xp = Skills.XP_CAP - 1 - i * 1_000;
			assertTrue(xp + (long) s.target(xp, 1.0) <= Skills.XP_CAP);
		}
	}

	// ------------------------------------------------------------ spread

	@Test
	public void spreadStaysInRangeAndReachesBothEnds()
	{
		assertEquals(4_000.0, edge(0.0), 0.001);
		assertEquals(35_000.0, edge(1.0), 0.001);
		XpScaling s = new XpScaling(new Random(5));
		int xp = Skills.xpForLevel(55);
		int lo = Integer.MAX_VALUE;
		int hi = 0;
		Set<Integer> seen = new HashSet<>();
		int small = 0;
		int large = 0;
		for (int i = 0; i < 5_000; i++)
		{
			int t = s.target(xp, 1.0);
			assertTrue(t >= 4_000 && t <= 35_000);
			lo = Math.min(lo, t);
			hi = Math.max(hi, t);
			seen.add(t);
			small += t < 10_000 ? 1 : 0;
			large += t > 28_000 ? 1 : 0;
		}
		assertTrue("reaches near the minimum: " + lo, lo <= 4_250);
		assertTrue("reaches near the maximum: " + hi, hi >= 34_000);
		assertTrue("lots of different targets", seen.size() > 100);
		assertTrue("small ones happen", small > 250);
		assertTrue("large ones happen", large > 100);
		assertTrue("not mostly small", small < 2_500);
	}

	private static double edge(double u)
	{
		return XpScaling.fromUniform(4_000, 35_000, u);
	}

	@Test
	public void repeatsDifferAndSeedsRepeat()
	{
		XpScaling a = new XpScaling(new Random(42));
		XpScaling b = new XpScaling(new Random(42));
		int xp = Skills.xpForLevel(70);
		int prev = -1;
		int same = 0;
		for (int i = 0; i < 200; i++)
		{
			int x = a.target(xp, 1.0);
			assertEquals("same seed, same targets", x, b.target(xp, 1.0));
			same += x == prev ? 1 : 0;
			prev = x;
		}
		assertTrue("back-to-back repeats are rare: " + same, same <= 2);
	}

	// ------------------------------------------------------------ who uses it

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
	public void everyXpPathwayUsesTheTable()
	{
		PathwaySettings s = PathwaySettings.defaults();
		s.levelScaling = true;
		s.kind = ObjectiveKind.RANDOM_XP;
		s.difficulty = PathwayDifficulty.CUSTOM;
		s.rules.avoidConsecutive = false;
		Map<Skill, Integer> xp = allAt(40);
		for (PathwayId id : PathwayId.values())
		{
			if (id.isClogPath() || id == PathwayId.MILESTONE || id == PathwayId.COMPLETIONIST || id == PathwayId.MIX_ALL)
			{
				continue; // their own objective types (Mix of All may hand off to Random Roll)
			}
			PathwayEngine engine = new PathwayEngine(new Random(11));
			ProgressionState st = new ProgressionState();
			st.setActivePathway(id.name());
			ProgressionService.ensureBaseline(st, xp);
			Objective o = engine.generate(id, s, xp, st, 0);
			assertNotNull(id.name(), o);
			// Boss and Rogue make objectives bigger on purpose; the rest use the level 40 range as is.
			int max = id == PathwayId.BOSS || id == PathwayId.ROGUE ? 20_000 * 6 : 20_000;
			for (ObjectiveTask t : o.getTasks())
			{
				int need = t.getRequiredXp();
				assertTrue(id + " got " + need, need >= 1 && need <= max);
			}
		}
	}

	@Test
	public void levelScalingOffKeepsYourRange()
	{
		PathwaySettings s = PathwaySettings.defaults();
		s.levelScaling = false;
		s.kind = ObjectiveKind.RANDOM_XP;
		s.difficulty = PathwayDifficulty.CUSTOM;
		Map<Skill, Integer> xp = allAt(40);
		ProgressionState st = new ProgressionState();
		st.setActivePathway(PathwayId.PURE_CHAOS.name());
		ProgressionService.ensureBaseline(st, xp);
		Objective o = new PathwayEngine(new Random(2)).generate(PathwayId.PURE_CHAOS, s, xp, st, 0);
		int need = o.getTasks().get(0).getRequiredXp();
		assertTrue("your Minimum/Maximum XP: " + need, need >= s.minXp && need <= s.maxXp);
	}

	@Test
	public void burstsAreSmallerThanMainObjectives()
	{
		XpScaling s = new XpScaling(new Random(6));
		int xp = Skills.xpForLevel(95);
		for (int i = 0; i < 1_000; i++)
		{
			int b = s.burst(xp, 0.25);
			assertTrue("burst " + b, b >= 25_000 && b <= 62_500);
		}
		assertEquals("respects the 99 cap", 300, s.burst(Skills.MAX_XP - 300, 0.25));
		assertEquals("none at 200M", 0, s.burst(Skills.XP_CAP, 0.25));
		assertTrue("never trivial at level 1", s.burst(0, 0.25) >= 250);
	}

	@Test
	public void bonusEngineBurstsUseTheirScaling()
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		xp.put(Skill.MINING, Skills.xpForLevel(50));
		for (int seed = 0; seed < 50; seed++)
		{
			BonusSettings bs = new BonusSettings();
			bs.timed = false;
			bs.challenges = true;
			bs.chance = 100;
			bs.cooldownMinutes = 0;
			bs.kinds = EnumSet.of(BonusKind.SKILL_BURST);
			BonusState st = new BonusState();
			BonusObjective b = new BonusEngine(new Random(seed)).rollChallenge(BonusTrigger.BETWEEN, bs, st, xp,
				Arrays.asList(Skill.MINING), Collections::emptyList, 0, 1, new HashSet<>());
			assertNotNull(b);
			int amount = b.getBurstXp();
			assertTrue("level 50 burst at 25%: 4k-8.75k, got " + amount, amount >= 4_000 && amount <= 8_750);
		}
	}

	@Test
	public void maxedSkillsOnlyWhenAllowed()
	{
		GeneratorSettings g = GeneratorSettings.allSkills();
		assertFalse("99s left out by default", g.canAssign(Skill.MINING, Skills.MAX_XP));
		g.maxedAllowed = EnumSet.of(Skill.MINING);
		assertTrue("included when allowed", g.canAssign(Skill.MINING, Skills.MAX_XP + 1_000));
		assertFalse("never at 200M", g.canAssign(Skill.MINING, Skills.XP_CAP));
	}

	@Test
	public void savedObjectivesKeepTheirTargets()
	{
		// Targets are saved as absolute XP, so an objective made under the old sizes loads unchanged.
		ProgressionState st = new ProgressionState();
		ObjectiveTask old = new ObjectiveTask(Skill.MINING, 1_000, 251_000, 0);
		st.setCurrent(new Objective(com.randommaxing.model.ObjectiveType.XP_RANGE, "Gain 250,000 XP",
			Collections.singletonList(old), 1, false, 0));
		com.google.gson.Gson gson = new com.google.gson.Gson();
		ProgressionState loaded = gson.fromJson(gson.toJson(st), ProgressionState.class);
		assertEquals(251_000, loaded.getCurrent().getTasks().get(0).getTargetXp());
		assertEquals(250_000, loaded.getCurrent().getTasks().get(0).getRequiredXp());
	}
}
