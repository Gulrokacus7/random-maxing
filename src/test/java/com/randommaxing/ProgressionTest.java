package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.ObjectiveGenerator;
import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.RandomizationMode;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.CompletedObjective;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import com.randommaxing.model.ProgressionState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Skill;
import org.junit.Test;

public class ProgressionTest
{
	private static Map<Skill, Integer> xpAll(int value)
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			xp.put(s, value);
		}
		return xp;
	}

	private static Objective single(Skill skill, int start, int amount)
	{
		ObjectiveTask t = new ObjectiveTask(skill, start, start + amount, 0);
		return new Objective(ObjectiveType.FIXED_XP, String.format("Gain %,d XP", amount), Collections.singletonList(t), 1, false, 1000);
	}

	@Test
	public void completesAtStartPlusAmountNotTotalXp()
	{
		// The example from the brief: 5,000,000 Agility XP, gain 100,000 -> completes at 5,100,000.
		Map<Skill, Integer> xp = xpAll(0);
		xp.put(Skill.AGILITY, 5_000_000);
		Objective o = single(Skill.AGILITY, 5_000_000, 100_000);
		assertFalse(o.isComplete(xp));
		assertEquals(0.0, o.getProgressFraction(xp), 1e-9);

		xp.put(Skill.AGILITY, 5_048_250);
		assertEquals(48_250, o.getProgressXp(xp));
		assertEquals(0.4825, o.getProgressFraction(xp), 1e-9);
		assertEquals(51_750, o.getTasks().get(0).getRemaining(5_048_250));

		xp.put(Skill.AGILITY, 5_099_999);
		assertFalse(o.isComplete(xp));
		xp.put(Skill.AGILITY, 5_100_000);
		assertTrue(o.isComplete(xp));
		xp.put(Skill.AGILITY, 5_300_000);
		assertEquals("progress is clamped", 100_000, o.getProgressXp(xp));
	}

	@Test
	public void xpInOtherSkillsDoesNotCount()
	{
		Map<Skill, Integer> xp = xpAll(0);
		Objective o = single(Skill.MINING, 0, 10_000);
		xp.put(Skill.SMITHING, 1_000_000);
		assertFalse(o.isComplete(xp));
		assertEquals(0, o.getProgressXp(xp));
	}

	@Test
	public void completeUpdatesStatisticsAndHistory()
	{
		ProgressionState st = new ProgressionState();
		Map<Skill, Integer> xp = xpAll(0);

		for (int i = 0; i < 3; i++)
		{
			Objective o = single(Skill.FISHING, xp.get(Skill.FISHING), 50_000);
			o.addActiveMillis(60_000);
			ProgressionService.assign(st, o);
			xp.put(Skill.FISHING, xp.get(Skill.FISHING) + 50_000);
			CompletedObjective c = ProgressionService.complete(st, xp, 5000);
			assertEquals(50_000, c.getXpGained());
			assertEquals(Collections.singletonList("FISHING"), c.getSkills());
			assertNull(st.getCurrent());
		}
		assertEquals(3, st.getTotalCompleted());
		assertEquals(150_000, st.getTotalObjectiveXp());
		assertEquals(180_000, st.getTotalActiveMillis());
		assertEquals(3, st.getCurrentStreak());
		assertEquals(3, st.getLongestStreak());
		assertEquals(Integer.valueOf(3), st.getSkillObjectiveCounts().get("FISHING"));
		assertEquals(3, st.getHistory().size());
		assertEquals(3, st.getRecentSkills().size());

		ProgressionService.assign(st, single(Skill.COOKING, 0, 10));
		ProgressionService.reroll(st);
		assertEquals(0, st.getCurrentStreak());
		assertEquals(3, st.getLongestStreak());
		assertEquals(1, st.getRerolls());
		assertNull(st.getCurrent());
	}

	@Test
	public void anyOfChallengeNeedsTwoSkillsToLevel()
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		Map<Skill, Integer> xp = xpAll(Skills.xpForLevel(40));
		List<ObjectiveTask> tasks = new ArrayList<>();
		for (Skill skill : Skills.TRAINABLE)
		{
			tasks.add(new ObjectiveTask(skill, xp.get(skill), Skills.xpForLevel(41), 41));
		}
		Objective o = new Objective(ObjectiveType.CHALLENGE, "Gain 1 level in any 2 skills", tasks, 2, true, 0);
		ProgressionState st = new ProgressionState();
		ProgressionService.assign(st, o);
		assertTrue("any-of objectives don't block skills from repeating", st.getRecentSkills().isEmpty());

		xp.put(Skill.THIEVING, Skills.xpForLevel(41));
		assertFalse(o.isComplete(xp));
		assertEquals(1, o.countCompletedTasks(xp));
		assertTrue(o.getProgressFraction(xp) >= 0.5);
		xp.put(Skill.HUNTER, Skills.xpForLevel(42));
		assertTrue(o.isComplete(xp));

		CompletedObjective c = ProgressionService.complete(st, xp, 0);
		assertEquals(2, c.getSkills().size());
		assertEquals(Integer.valueOf(1), st.getSkillObjectiveCounts().get("THIEVING"));
		assertEquals(Integer.valueOf(1), st.getSkillObjectiveCounts().get("HUNTER"));
		assertNull(st.getSkillObjectiveCounts().get("MINING"));
	}

	@Test
	public void reaching99MidObjectiveCompletesCappedObjective()
	{
		GeneratorSettings s = GeneratorSettings.allSkills();
		s.mode = RandomizationMode.FIXED_XP;
		s.fixedXp = 1_000_000;
		s.challengesEnabled = false;
		s.enabledSkills = java.util.EnumSet.of(Skill.PRAYER);
		Map<Skill, Integer> xp = xpAll(0);
		xp.put(Skill.PRAYER, 12_500_000);
		Objective o = new ObjectiveGenerator(new Random(1)).generate(s, xp, Collections.emptyList(), 0);
		assertEquals("Reach level 99", o.getTitle());
		assertEquals(534_431, o.getTasks().get(0).getRequiredXp());
		xp.put(Skill.PRAYER, Skills.MAX_XP);
		assertTrue(o.isComplete(xp));
	}

	@Test
	public void stateSurvivesJsonRoundTrip()
	{
		Gson gson = new Gson();
		ProgressionState st = new ProgressionState();
		st.setStartedAt(123);
		Map<Skill, Integer> xp = xpAll(0);
		ProgressionService.assign(st, single(Skill.CONSTRUCTION, 0, 10_000));
		xp.put(Skill.CONSTRUCTION, 10_000);
		ProgressionService.complete(st, xp, 999);
		Objective active = single(Skill.RUNECRAFT, 2_000_000, 87_432);
		active.addActiveMillis(4321);
		ProgressionService.assign(st, active);

		ProgressionState back = gson.fromJson(gson.toJson(st), ProgressionState.class);
		Objective o = back.getCurrent();
		assertEquals(Skill.RUNECRAFT, o.getTasks().get(0).getSkill());
		assertEquals(2_000_000, o.getTasks().get(0).getStartXp());
		assertEquals(2_087_432, o.getTasks().get(0).getTargetXp());
		assertEquals(4321, o.getActiveMillis());
		assertEquals(ObjectiveType.FIXED_XP, o.getType());
		assertEquals(1, back.getTotalCompleted());
		assertEquals(1, back.getHistory().size());
		assertEquals(999, back.getHistory().get(0).getCompletedAt());
		assertEquals(Integer.valueOf(1), back.getSkillObjectiveCounts().get("CONSTRUCTION"));
		assertEquals(123, back.getStartedAt());

		// Progress made while "logged out" is picked up straight from the stored start XP.
		xp.put(Skill.RUNECRAFT, 2_090_000);
		assertTrue(o.isComplete(xp));
	}

	@Test
	public void oldOrPartialJsonLoadsWithDefaults()
	{
		ProgressionState st = new Gson().fromJson("{\"totalCompleted\":7}", ProgressionState.class);
		assertEquals(7, st.getTotalCompleted());
		assertTrue(st.getHistory().isEmpty());
		assertTrue(st.getRecentSkills().isEmpty());
		assertTrue(st.getSkillObjectiveCounts().isEmpty());
	}

	@Test
	public void historyIsCapped()
	{
		ProgressionState st = new ProgressionState();
		Map<Skill, Integer> xp = xpAll(0);
		for (int i = 0; i < ProgressionState.HISTORY_LIMIT + 20; i++)
		{
			ProgressionService.assign(st, single(Skill.WOODCUTTING, xp.get(Skill.WOODCUTTING), 100));
			xp.put(Skill.WOODCUTTING, xp.get(Skill.WOODCUTTING) + 100);
			ProgressionService.complete(st, xp, i);
		}
		assertEquals(ProgressionState.HISTORY_LIMIT, st.getHistory().size());
		assertEquals(ProgressionState.HISTORY_LIMIT + 20, st.getTotalCompleted());
		assertTrue(st.getRecentSkills().size() <= ProgressionState.RECENT_LIMIT);
	}

	@Test
	public void maxingTotals()
	{
		Map<Skill, Integer> xp = xpAll(0);
		assertEquals((long) Skills.MAX_XP * 24, ProgressionService.xpToMaxTotal(xp));
		assertEquals(0.0, ProgressionService.maxProgress(xp), 1e-9);
		assertFalse(ProgressionService.isFullyMaxed(xp));

		xp = xpAll(Skills.MAX_XP);
		xp.put(Skill.ATTACK, 200_000_000);
		assertEquals(0, ProgressionService.xpToMaxTotal(xp));
		assertEquals(1.0, ProgressionService.maxProgress(xp), 1e-9);
		assertEquals(24, ProgressionService.maxedCount(xp));
		assertTrue(ProgressionService.isFullyMaxed(xp));
	}

	@Test
	public void savedObjectivesSurviveJsonAndAreKeyedByMode()
	{
		com.randommaxing.model.ProgressionState st = new com.randommaxing.model.ProgressionState();
		com.randommaxing.model.Objective o = new com.randommaxing.model.Objective();
		st.getSavedObjectives().put(com.randommaxing.model.ProgressionState.slot(null), o);
		com.randommaxing.clog.LogObjective lo = new com.randommaxing.clog.LogObjective(com.randommaxing.clog.LogObjectiveType.SKILL_CLOG,
			"Obtain any new Sailing clog", null, null, 1, 0, 0);
		lo.setBackupXp(100, 500);
		st.getSavedLogGoals().put("SKILLING_CLOGS_XP", lo);
		com.google.gson.Gson gson = new com.google.gson.Gson();
		com.randommaxing.model.ProgressionState back = gson.fromJson(gson.toJson(st), com.randommaxing.model.ProgressionState.class);
		org.junit.Assert.assertTrue(back.getSavedObjectives().containsKey("RANDOM_ROLL"));
		org.junit.Assert.assertEquals("Obtain any new Sailing clog", back.savedTitle("SKILLING_CLOGS_XP"));
		org.junit.Assert.assertEquals(500, back.getSavedLogGoals().get("SKILLING_CLOGS_XP").getBackupTargetXp());
		org.junit.Assert.assertNull(back.savedTitle("HARMONIZED"));
		// Saves from before this feature have no saved maps.
		com.randommaxing.model.ProgressionState old = gson.fromJson("{}", com.randommaxing.model.ProgressionState.class);
		org.junit.Assert.assertTrue(old.getSavedObjectives().isEmpty());
	}
}
