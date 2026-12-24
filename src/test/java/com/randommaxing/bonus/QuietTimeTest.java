package com.randommaxing.bonus;

import static org.junit.Assert.*;

import org.junit.Test;

public class QuietTimeTest
{
	@Test
	public void showsBeforeAnyFight()
	{
		assertFalse(new QuietTime().now(0));
	}

	@Test
	public void staysHiddenTenSecondsAfterTheLastHit()
	{
		QuietTime q = new QuietTime();
		q.hit(100);
		assertTrue(q.now(100));
		assertTrue(q.now(116));
		assertFalse(q.now(117));
		assertTrue(QuietTime.COMBAT_TICKS * 0.6 >= 10);
	}

	@Test
	public void everyHitStartsTheWaitAgain()
	{
		QuietTime q = new QuietTime();
		q.hit(100);
		q.hit(110);
		assertTrue(q.now(126));
		assertFalse(q.now(127));
	}

	@Test
	public void aRestartedTickCountDoesNotKeepItHidden()
	{
		QuietTime q = new QuietTime();
		q.hit(5000);
		assertFalse(q.now(3));
	}

	@Test
	public void hiddenForTheWholeRaidEvenWithoutHits()
	{
		QuietTime q = new QuietTime();
		q.setRaid(true);
		assertTrue(q.now(9000));
		q.setRaid(false);
		assertFalse(q.now(9000));
	}

	@Test
	public void knowsEachRaid()
	{
		assertFalse(QuietTime.inRaid(0, 0, 12850));
		assertTrue(QuietTime.inRaid(1, 0, 0));
		assertFalse("only in a Theatre party", QuietTime.inRaid(0, 1, 0));
		assertTrue(QuietTime.inRaid(0, 2, 0));
		assertTrue(QuietTime.inRaid(0, 3, 0));
		assertTrue(QuietTime.inRaid(0, 0, 14160));
	}
}
