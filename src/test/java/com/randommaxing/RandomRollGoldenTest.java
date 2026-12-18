package com.randommaxing;

import static org.junit.Assert.assertEquals;

import com.randommaxing.engine.Difficulty;
import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.ObjectiveGenerator;
import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.RandomizationMode;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ProgressionState;
import java.security.MessageDigest;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Locks Random Roll (the original assignment system) to its exact pre-expansion behavior. The
 * fingerprints below were captured from the original implementation before Progression Pathways
 * were added; any change to Random Roll's generation or repetition rules changes them.
 */
public class RandomRollGoldenTest
{
	static String fingerprint(RandomizationMode mode, Difficulty difficulty)
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = mode;
		s.difficulty = difficulty;
		s.recentExclusion = 3;
		s.skillWeights = GeneratorSettings.parseWeights("Agility:2, Runecraft:0.5");
		ObjectiveGenerator gen = new ObjectiveGenerator(new Random(1234));
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		int i = 0;
		for (Skill skill : Skills.TRAINABLE)
		{
			xp.put(skill, Skills.xpForLevel(20 + (i++ * 3) % 75));
		}
		ProgressionState st = new ProgressionState();
		StringBuilder sb = new StringBuilder();
		for (int n = 0; n < 300; n++)
		{
			Objective o = gen.generate(s, xp, st.getRecentSkills(), 0);
			if (o == null)
			{
				sb.append("null;");
				break;
			}
			ProgressionService.assign(st, o);
			sb.append(o.getType()).append('|').append(o.getTitle()).append('|').append(o.getRequiredCount());
			for (ObjectiveTask t : o.getTasks())
			{
				sb.append('|').append(t.getSkill()).append(':').append(t.getStartXp()).append('>').append(t.getTargetXp());
				if (!o.isAnyOf())
				{
					xp.put(t.getSkill(), t.getTargetXp());
				}
			}
			if (o.isAnyOf())
			{
				ObjectiveTask a = o.getTasks().get(n % o.getTasks().size());
				ObjectiveTask b = o.getTasks().get((n + 7) % o.getTasks().size());
				xp.put(a.getSkill(), Math.max(xp.get(a.getSkill()), a.getTargetXp()));
				xp.put(b.getSkill(), Math.max(xp.get(b.getSkill()), b.getTargetXp()));
			}
			ProgressionService.complete(st, xp, n);
			sb.append(';');
		}
		return sha(sb.toString());
	}

	private static String sha(String s)
	{
		try
		{
			byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
			StringBuilder hex = new StringBuilder();
			for (int i = 0; i < 8; i++)
			{
				hex.append(String.format("%02x", d[i]));
			}
			return hex.toString();
		}
		catch (Exception e)
		{
			throw new RuntimeException(e);
		}
	}

	public static void main(String[] args)
	{
		for (RandomizationMode m : RandomizationMode.values())
		{
			for (Difficulty d : new Difficulty[]{Difficulty.CUSTOM, Difficulty.EXTREME})
			{
				System.out.println(m + " " + d + " " + fingerprint(m, d));
			}
		}
	}

	@Test
	public void randomRollIsUnchanged()
	{
		assertEquals("cc960222a757a2e4", fingerprint(RandomizationMode.FIXED_XP, Difficulty.CUSTOM));
		assertEquals("7e52601c7d1a2002", fingerprint(RandomizationMode.FIXED_XP, Difficulty.EXTREME));
		assertEquals("423ef902253e7864", fingerprint(RandomizationMode.XP_RANGE, Difficulty.CUSTOM));
		assertEquals("300eafa3b9e5a345", fingerprint(RandomizationMode.XP_RANGE, Difficulty.EXTREME));
		assertEquals("e72d4a288a81cef3", fingerprint(RandomizationMode.LEVELS, Difficulty.CUSTOM));
		assertEquals("ca718b8c1d6191f6", fingerprint(RandomizationMode.LEVELS, Difficulty.EXTREME));
		assertEquals("35f092e0910ad98e", fingerprint(RandomizationMode.MILESTONE, Difficulty.CUSTOM));
		assertEquals("f8cc0c4f8feadf14", fingerprint(RandomizationMode.MILESTONE, Difficulty.EXTREME));
		assertEquals("dccf95a39de321f2", fingerprint(RandomizationMode.MIXED, Difficulty.CUSTOM));
		assertEquals("67a5a8d2e7da1f88", fingerprint(RandomizationMode.MIXED, Difficulty.EXTREME));
	}
}
