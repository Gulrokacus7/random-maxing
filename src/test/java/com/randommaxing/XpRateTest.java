package com.randommaxing;

import static org.junit.Assert.assertEquals;

import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import com.randommaxing.model.ProgressionState;
import com.randommaxing.ui.PanelSnapshot;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import net.runelite.api.Skill;
import org.junit.Test;

public class XpRateTest
{
	private static PanelSnapshot snap(int gained, long storedMillis, long liveMillis)
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			xp.put(s, 0);
		}
		xp.put(Skill.AGILITY, 5_000_000 + gained);
		ProgressionState st = new ProgressionState();
		Objective o = new Objective(ObjectiveType.XP_RANGE, "Gain 125,000 XP",
			Collections.singletonList(new ObjectiveTask(Skill.AGILITY, 5_000_000, 5_125_000, 0)), 1, false, 0);
		o.addActiveMillis(storedMillis);
		st.setCurrent(o);
		return new PanelSnapshot(xp, st, liveMillis, EnumSet.allOf(Skill.class), false, true, false, null, true);
	}

	@Test
	public void xpPerHourUsesTimeOnObjective()
	{
		// 50,000 XP in 30 minutes (20 stored + 10 live) = 100,000 XP/hr; 75,000 left = 45 minutes.
		PanelSnapshot s = snap(50_000, 20 * 60_000, 10 * 60_000);
		assertEquals(100_000, s.xpPerHour());
		assertEquals(45 * 60_000, s.millisToFinish());
	}

	@Test
	public void noRateInTheFirstMinute()
	{
		PanelSnapshot s = snap(5_000, 0, 30_000);
		assertEquals(0, s.xpPerHour());
		assertEquals(-1, s.millisToFinish());
	}
}
