package com.randommaxing.ui;

import com.randommaxing.engine.PointsEngine;
import net.runelite.api.Skill;

/** Points buttons in the panel. */
public interface PointsActions
{
	void skip();

	void chooseNext(Skill skill);

	void buy(PointsEngine.Unlock unlock);

	PointsActions NONE = new PointsActions()
	{
		@Override
		public void skip()
		{
		}

		@Override
		public void chooseNext(Skill skill)
		{
		}

		@Override
		public void buy(PointsEngine.Unlock unlock)
		{
		}
	};
}
