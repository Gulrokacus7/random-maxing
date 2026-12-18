package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.randommaxing.engine.PointsEngine;
import com.randommaxing.engine.ProgressionService;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveType;
import com.randommaxing.model.PointsState;
import com.randommaxing.model.ProgressionState;
import java.util.Collections;
import org.junit.Test;

public class PointsTest
{
	@Test
	public void streakMilestonesPayLikeSlayer()
	{
		assertEquals(10, PointsEngine.forObjective(1));
		assertEquals(10, PointsEngine.forObjective(9));
		assertEquals(50, PointsEngine.forObjective(10));
		assertEquals(150, PointsEngine.forObjective(50));
		assertEquals(250, PointsEngine.forObjective(100));
		assertEquals(350, PointsEngine.forObjective(250));
		assertEquals(500, PointsEngine.forObjective(1000));
		assertEquals("500 is a multiple of 250", 350, PointsEngine.forObjective(500));
		assertEquals(10, PointsEngine.forObjective(0));
	}

	@Test
	public void spendingNeedsTheBalanceAndUnlocksAreOneTime()
	{
		PointsState p = new PointsState();
		assertFalse(PointsEngine.spend(p, PointsEngine.SKIP_COST, "skip", 1));
		PointsEngine.earn(p, 50, "objective", 2);
		assertTrue(PointsEngine.spend(p, PointsEngine.SKIP_COST, "skip", 3));
		assertEquals(20, p.getBalance());
		assertEquals(50, p.getEarned());
		assertEquals(30, p.getSpent());
		assertEquals(-30, p.getLog().get(1).getAmount());

		assertEquals(PointsEngine.BONUS, PointsEngine.forBonus(p));
		PointsEngine.earn(p, 500, "lots", 4);
		assertTrue(PointsEngine.buy(p, PointsEngine.Unlock.BIGGER_BONUSES, 5));
		assertFalse("only once", PointsEngine.buy(p, PointsEngine.Unlock.BIGGER_BONUSES, 6));
		assertEquals(PointsEngine.BONUS_UNLOCKED, PointsEngine.forBonus(p));
		assertEquals(120, p.getBalance());

		PointsEngine.refund(p, 75, "refund", 7);
		assertEquals(195, p.getBalance());
		for (int i = 0; i < 40; i++)
		{
			PointsEngine.earn(p, 1, "x", 10 + i);
		}
		assertEquals(PointsState.LOG_LIMIT, p.getLog().size());
	}

	@Test
	public void paidSkipKeepsTheStreakButRerollResetsIt()
	{
		ProgressionState st = new ProgressionState();
		st.setCurrentStreak(7);
		st.setCurrent(new Objective(ObjectiveType.XP_RANGE, "x", Collections.emptyList(), 1, false, 0));
		ProgressionService.paidSkip(st);
		assertEquals(7, st.getCurrentStreak());
		assertEquals(1, st.getRerolls());
		st.setCurrent(new Objective(ObjectiveType.XP_RANGE, "x", Collections.emptyList(), 1, false, 0));
		ProgressionService.reroll(st);
		assertEquals(0, st.getCurrentStreak());
		assertEquals("old saves get an empty points record", 0, new ProgressionState().getPoints().getBalance());
	}
}
