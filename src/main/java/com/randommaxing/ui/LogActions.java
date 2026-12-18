package com.randommaxing.ui;

/** Collection Log buttons in the panel. */
public interface LogActions
{
	void newObjective();

	void reroll();

	void reset();

	/** Starts a guided full sync of the Collection Log. */
	default void fullSync()
	{
	}

	LogActions NONE = new LogActions()
	{
		@Override
		public void newObjective()
		{
		}

		@Override
		public void reroll()
		{
		}

		@Override
		public void reset()
		{
		}
	};
}
