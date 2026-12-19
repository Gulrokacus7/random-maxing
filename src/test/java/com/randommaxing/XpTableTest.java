package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.ObjectiveGenerator;
import com.randommaxing.engine.RandomRollSizes;
import com.randommaxing.engine.RandomizationMode;
import com.randommaxing.engine.Skills;
import com.randommaxing.engine.XpScaling;
import com.randommaxing.engine.XpTable;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Skill;
import org.junit.Test;

public class XpTableTest
{
	private static final String SMALL = "Level  Min  Max\n1-49: 100-200\n50 to 98\t1.5k\t2,000\n99+: 1m - 2m xp\n";

	private static void rejected(String text, String message)
	{
		try
		{
			XpTable.parse(text);
		}
		catch (IllegalArgumentException e)
		{
			assertEquals(message, e.getMessage());
			return;
		}
		fail("accepted: " + text);
	}

	private static void between(int min, int max, int v)
	{
		assertTrue(min + " <= " + v + " <= " + max, v >= min && v <= max);
	}

	@Test
	public void copiedTextReadsBackTheSame()
	{
		String text = XpTable.DEFAULT.format();
		assertTrue(text.startsWith("1-9: 250-1500\n10-19: 500-3000\n"));
		assertTrue(text.endsWith("\n120-126: 75000-1000000"));
		assertEquals(text, XpTable.parse(text).format());
		assertEquals("1-49: 100-200\n50-98: 1500-2000\n99-126: 1000000-2000000", XpTable.parse(SMALL).format());
	}

	@Test
	public void mistakesAreExplained()
	{
		rejected("", "No XP table found in that text.");
		rejected("hello 5", "Can't read this line: hello 5");
		rejected("1-49: 100-200\n60-126: 1-2", "Nothing set for level 50 to 59.");
		rejected("1-49: 100-200\n49-126: 1-2", "Level 49 is in there twice, or out of order.");
		rejected("1-98: 100-200", "Nothing set for level 99 to 126.");
		rejected("1-126: 300-200", "Levels 1-126: the minimum is above the maximum.");
		rejected("1-126: 1-300m", "Levels 1-126: XP must be between 1 and 200M.");
		rejected("1-130: 1-2", "Levels 1-130: levels go from 1 to 126.");
		assertSame("a broken save falls back", XpTable.DEFAULT, XpTable.saved("junk 1"));
		assertSame(XpTable.DEFAULT, XpTable.saved(""));
	}

	@Test
	public void theBuiltInTableGivesTheSameDrawsWhenReadBack()
	{
		XpScaling plain = new XpScaling(new Random(5));
		XpScaling read = new XpScaling(new Random(5));
		read.setTable(XpTable.parse(XpTable.DEFAULT.format()));
		for (int level = 1; level <= 98; level++)
		{
			int xp = Skills.xpForLevel(level);
			assertEquals(plain.target(xp, 1), read.target(xp, 1));
			assertEquals(plain.burst(xp, 0.25), read.burst(xp, 0.25));
		}
	}

	@Test
	public void anEditedTableSetsTheSizes()
	{
		XpScaling s = new XpScaling(new Random(5));
		s.setTable(XpTable.parse(SMALL));
		for (int i = 0; i < 200; i++)
		{
			between(100, 200, s.target(Skills.xpForLevel(30), 1));
			between(1_500, 2_000, s.target(Skills.xpForLevel(98), 1));
			between(1_000_000, 2_000_000, s.target(Skills.MAX_XP, 1));
		}
	}

	@Test
	public void randomRollUsesTheTableOnlyWhenAsked()
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = RandomizationMode.MIXED;
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill skill : Skills.TRAINABLE)
		{
			xp.put(skill, Skills.xpForLevel(60));
		}
		XpScaling scaling = new XpScaling(new Random(1));
		ObjectiveGenerator gen = new ObjectiveGenerator(new Random(2));
		Objective plain = gen.generate(s, xp, Collections.emptyList(), 0);
		assertSame(plain, RandomRollSizes.apply(plain, s, scaling));
		s.xpTable = XpTable.parse(SMALL);
		int single = 0;
		int multi = 0;
		for (int i = 0; i < 500; i++)
		{
			Objective before = gen.generate(s, xp, Collections.emptyList(), 0);
			Objective o = RandomRollSizes.apply(before, s, scaling);
			assertEquals(before.getType(), o.getType());
			assertEquals(before.getTasks().size(), o.getTasks().size());
			boolean xpMulti = o.getType() == ObjectiveType.CHALLENGE && !o.isAnyOf() && o.getTasks().size() > 1;
			for (int t = 0; t < o.getTasks().size(); t++)
			{
				ObjectiveTask task = o.getTasks().get(t);
				assertEquals(before.getTasks().get(t).getSkill(), task.getSkill());
				if (xpMulti)
				{
					between(1_000, 2_000, task.getRequiredXp());
				}
				else if (o.getType() == ObjectiveType.XP_RANGE)
				{
					between(1_500, 2_000, task.getRequiredXp());
					assertEquals(String.format("Gain %,d XP", task.getRequiredXp()), o.getTitle());
				}
				else
				{
					assertSame(before, o);
				}
			}
			single += o.getType() == ObjectiveType.XP_RANGE ? 1 : 0;
			multi += xpMulti ? 1 : 0;
		}
		assertTrue(single > 50 && multi > 5);
	}
}
