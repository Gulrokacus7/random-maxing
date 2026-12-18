package com.randommaxing.ui;

import net.runelite.api.Skill;

/** Test mode buttons (developer client only). Everything runs on a throwaway copy of the account's progress. */
public interface TestActions
{
	void start();

	void stop();

	/** Replaces the current objective with one for this skill. */
	void give(Skill skill);

	/** Fake XP for this skill. */
	void addXp(Skill skill, int amount);

	/** Fake just enough XP to finish the current objective. */
	void finish();

	/** Fake XP up to level 99 in this skill. */
	void max(Skill skill);

	/** Pretend the next missing item of the current Collection Log goal was obtained. */
	void clog();

	/** Offer a bonus objective now (ignores chance and cooldown; uses the bonus kinds turned on in settings). */
	void bonus();

	/** Fake run timers so every run counts as grown. */
	void runsReady();
}
