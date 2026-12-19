package com.randommaxing.engine;

import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Random Roll with "By level" sizes: the generator picks type and skills as always, then the XP amounts
 * are drawn again from the XP table. Level and milestone objectives stay as they are.
 */
public final class RandomRollSizes
{
	private RandomRollSizes()
	{
	}

	public static Objective apply(Objective o, GeneratorSettings s, XpScaling scaling)
	{
		if (o == null || s.xpTable == null)
		{
			return o;
		}
		scaling.setTable(s.xpTable);
		if (o.getType() == ObjectiveType.XP_RANGE)
		{
			ObjectiveTask old = o.getTasks().get(0);
			ObjectiveTask t = ObjectiveGenerator.xpTask(old.getSkill(), old.getStartXp(), scaling.target(old.getStartXp(), 1));
			String title = t.getTargetLevel() == Skills.MAX_LEVEL ? "Reach level 99" : String.format("Gain %,d XP", t.getRequiredXp());
			return new Objective(o.getType(), title, Collections.singletonList(t), 1, false, o.getAssignedAt());
		}
		if (o.getType() == ObjectiveType.CHALLENGE && !o.isAnyOf() && o.getTasks().size() > 1)
		{
			// One amount for every skill, sized for the lowest of them; a bit less each for three skills.
			int lowest = Integer.MAX_VALUE;
			for (ObjectiveTask t : o.getTasks())
			{
				lowest = Math.min(lowest, t.getStartXp());
			}
			int each = scaling.target(lowest, 2.0 / o.getTasks().size());
			List<ObjectiveTask> tasks = new ArrayList<>();
			for (ObjectiveTask t : o.getTasks())
			{
				tasks.add(ObjectiveGenerator.xpTask(t.getSkill(), t.getStartXp(), each));
			}
			String title = String.format("Gain %,d XP in each of %d skills", each, tasks.size());
			return new Objective(o.getType(), title, tasks, tasks.size(), false, o.getAssignedAt());
		}
		return o;
	}
}
