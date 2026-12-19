package com.randommaxing;

import static org.junit.Assert.assertEquals;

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

	private static final long DAY = 24 * 60 * 60_000L;
	private static final long NOON = java.time.LocalDate.of(2026, 12, 18).atTime(12, 0)
		.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();

	@Test
	public void theScoreOnlyGoesUpAndIsTrackedByDayAndSource()
	{
		PointsState p = new PointsState();
		PointsEngine.earn(p, 10, PointsEngine.Source.OBJECTIVE, "Objective (streak 1)", NOON - 8 * DAY);
		PointsEngine.earn(p, 50, PointsEngine.Source.STREAK, "Objective (streak 10)", NOON - 2 * DAY);
		PointsEngine.earn(p, 15, PointsEngine.Source.BONUS, "Bonus: x", NOON);
		PointsEngine.earn(p, -5, PointsEngine.Source.BONUS, "never", NOON);
		assertEquals(75, p.getEarned());
		assertEquals(15, PointsEngine.lastDays(p, 1, NOON));
		assertEquals(65, PointsEngine.lastDays(p, 7, NOON));
		assertEquals(50, p.getBestDayPoints());
		assertEquals("2026-12-16", p.getBestDay());
		assertEquals(Integer.valueOf(50), p.getSources().get("STREAK"));
		assertEquals(0, PointsEngine.earlier(p));
		for (int i = 0; i < 40; i++)
		{
			PointsEngine.earn(p, 1, PointsEngine.Source.OBJECTIVE, "x", NOON + i * DAY);
		}
		assertEquals(PointsState.LOG_LIMIT, p.getLog().size());
		assertEquals(31, p.getDays().size());
		assertEquals("the best day outlives the kept days", 50, p.getBestDayPoints());
	}

	@Test
	public void oldSavesGetTheirSpentPointsBack()
	{
		// 100 earned, 30 spent on a skip, and a refunded purchase.
		String json = "{\"balance\":70,\"earned\":100,\"spent\":30,\"unlocks\":[\"BIGGER_BONUSES\"],\"chosenNext\":\"MINING\",\"log\":["
			+ entry(50, "Objective (streak 10)") + "," + entry(-30, "Skip: Gain 5 XP") + "," + entry(75, "Refund: Mining not possible") + ","
			+ entry(15, "Bonus: Herb run") + "]}";
		com.google.gson.Gson gson = new com.google.gson.Gson();
		PointsState p = gson.fromJson(json, PointsState.class);
		PointsEngine.upgrade(p);
		assertEquals("the score is everything earned", 100, p.getEarned());
		assertEquals(2, p.getLog().size());
		assertEquals(65, PointsEngine.lastDays(p, 1, NOON));
		assertEquals(35, PointsEngine.earlier(p));
		// Only once, also after saving and loading.
		p = gson.fromJson(gson.toJson(p), PointsState.class);
		PointsEngine.upgrade(p);
		PointsEngine.earn(p, 10, PointsEngine.Source.OBJECTIVE, "Objective (streak 11)", NOON);
		assertEquals(110, p.getEarned());
		assertEquals(75, PointsEngine.lastDays(p, 1, NOON));
		assertEquals(35, PointsEngine.earlier(p));
	}

	private static String entry(int amount, String reason)
	{
		return "{\"at\":" + NOON + ",\"amount\":" + amount + ",\"reason\":\"" + reason + "\"}";
	}

	@Test
	public void aRerollResetsTheStreak()
	{
		ProgressionState st = new ProgressionState();
		st.setCurrentStreak(7);
		st.setCurrent(new Objective(ObjectiveType.XP_RANGE, "x", Collections.emptyList(), 1, false, 0));
		ProgressionService.reroll(st);
		assertEquals(0, st.getCurrentStreak());
		assertEquals("old saves get an empty points record", 0, new ProgressionState().getPoints().getEarned());
	}
}
