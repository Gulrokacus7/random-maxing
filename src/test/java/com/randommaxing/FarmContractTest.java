package com.randommaxing;

import com.randommaxing.bonus.BonusAction;
import com.randommaxing.bonus.BonusEngine;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.BonusObjective;
import com.randommaxing.bonus.BonusSettings;
import com.randommaxing.bonus.BonusState;
import com.randommaxing.bonus.FarmContract;
import com.randommaxing.bonus.FarmContract.Seen;
import com.randommaxing.bonus.FarmContract.Status;
import com.randommaxing.bonus.FarmContract.Step;
import com.randommaxing.bonus.GuildCrops;
import com.randommaxing.bonus.GuildCrops.Patch;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Patch values below are the game's, as RuneLite's Time Tracking reads them. */
public class FarmContractTest
{
	private static final long MIN = 60_000L;
	private static final long T0 = 1_797_638_400_000L;
	private static final int RANARR = 24;
	private static final int GUAM = 20;
	private static final int OAK = 7;
	private static final int WATERMELON = 46;
	private static final int EMPTY = 3;
	private static final int RANARR_PLANTED = herb("RANARR", "GROWING");
	private static final int RANARR_GROWN = herb("RANARR", "HARVESTABLE");
	private static final int GUAM_GROWN = herb("GUAM", "HARVESTABLE");

	private final Map<Patch, Seen> seen = new EnumMap<>(Patch.class);
	private final BonusSettings settings = new BonusSettings();
	private final BonusState st = new BonusState();
	private final Set<String> session = new HashSet<>();
	private final Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
	private int paid;

	public FarmContractTest()
	{
		settings.timed = true;
	}

	/** The first value of a herb state in the bundled list. */
	private static int herb(String crop, String growth)
	{
		try (Scanner s = new Scanner(GuildCrops.class.getResourceAsStream("guild-crops.txt"), "UTF-8"))
		{
			while (s.hasNextLine())
			{
				String[] f = s.nextLine().split("\\|");
				if (f[0].equals("state") && f[1].equals("HERB") && f[2].equals(crop) && f[3].equals(growth))
				{
					return Integer.parseInt(f[4]);
				}
			}
		}
		throw new AssertionError(crop);
	}

	private Status status(int contract, boolean complete, long now)
	{
		return FarmContract.status(contract, complete, true, seen, m -> -1, now);
	}

	/** One check, the way the plugin does it; returns the title on show, or null. */
	private String tick(int contract, boolean complete, long now)
	{
		FarmContract.update(settings, st, status(contract, complete, now), now, 1, session);
		paid += BonusEngine.complete(st, xp, now).size();
		// After a hand-in the plugin looks again on the next tick.
		FarmContract.update(settings, st, status(contract, complete, now), now, 1, session);
		BonusEngine.refresh(settings, st, xp, now, 1, session);
		return st.getCurrent() == null ? null : st.getCurrent().getTitle();
	}

	@Test
	public void followsAContractFromStartToFinish()
	{
		seen.put(Patch.HERB, new Seen(EMPTY, T0));
		assertEquals("Farming contract: get one from Guildmaster Jane", tick(0, false, T0));
		assertEquals("Farming contract: plant ranarr", tick(RANARR, false, T0));

		seen.put(Patch.HERB, new Seen(RANARR_PLANTED, T0));
		assertNull("nothing to do while it grows", tick(RANARR, false, T0 + MIN));
		assertEquals(Step.GROWING, st.getContract().step);
		assertEquals(T0 + 80 * MIN, st.getContract().readyAt);
		assertNull(tick(RANARR, false, T0 + 79 * MIN));
		assertEquals("ready without going back to look", "Farming contract: harvest your ranarr", tick(RANARR, false, T0 + 80 * MIN));

		seen.put(Patch.HERB, new Seen(EMPTY, T0 + 81 * MIN));
		assertEquals("Farming contract: hand it in to Guildmaster Jane", tick(RANARR, true, T0 + 81 * MIN));
		assertEquals(0, paid);
		tick(0, false, T0 + 82 * MIN);
		assertEquals("pays once, when handed in", 1, paid);
	}

	@Test
	public void theNextContractComesStraightUpWhenItsCropIsAlreadyGrown()
	{
		seen.put(Patch.HERB, new Seen(EMPTY, T0));
		seen.put(Patch.TREE, new Seen(12, T0));
		tick(RANARR, true, T0);
		String first = st.getCurrent().getId();
		assertEquals("Farming contract: check the health of your oak tree", tick(OAK, false, T0 + MIN));
		assertEquals(1, paid);
		assertNotEquals("a new bonus, so it glows again", first, st.getCurrent().getId());
	}

	@Test
	public void pairedContractsWaitForARun()
	{
		settings.contractWithRuns = true;
		settings.kinds = java.util.EnumSet.of(com.randommaxing.bonus.BonusKind.FARM_CONTRACT, com.randommaxing.bonus.BonusKind.BIRDHOUSE_RUN);
		seen.put(Patch.HERB, new Seen(EMPTY, T0));
		st.getReadyAt().put("BIRDHOUSE", T0 + 30 * MIN);
		assertNull("waits for the run", tick(RANARR, false, T0));
		tick(RANARR, false, T0 + 30 * MIN);
		tick(RANARR, false, T0 + 30 * MIN);
		assertEquals("the run and the contract", 2, st.open().size());
		settings.kinds = java.util.EnumSet.of(com.randommaxing.bonus.BonusKind.FARM_CONTRACT);
		st.setCurrent(null);
		st.getQueue().clear();
		assertEquals("no runs to wait for", "Farming contract: plant ranarr", tick(RANARR, false, T0 + 31 * MIN));
	}

	/** What the contract says to do now, if it's open (on show or beside another run). */
	private String contractNow(int contract, boolean complete, long now)
	{
		tick(contract, complete, now);
		return st.open().stream().filter(b -> b.getKind() == BonusKind.FARM_CONTRACT).map(BonusObjective::getTitle).findFirst().orElse(null);
	}

	@Test
	public void janesNextContractShowsBesideAnotherRun()
	{
		settings.kinds.add(BonusKind.HERB_RUN);
		st.getReadyAt().put("HERB", T0 - MIN);
		seen.put(Patch.HERB, new Seen(EMPTY, T0));
		seen.put(Patch.TREE, new Seen(12, T0));
		BonusEngine.refresh(settings, st, xp, T0, 1, session);
		assertEquals(BonusKind.HERB_RUN, st.getCurrent().getKind());
		assertEquals("Farming contract: hand it in to Guildmaster Jane", contractNow(RANARR, true, T0));
		assertEquals("Farming contract: get one from Guildmaster Jane", contractNow(0, false, T0 + 1000));
		assertEquals(1, paid);
		assertEquals("Farming contract: check the health of your oak tree", contractNow(OAK, false, T0 + 2000));
		assertEquals("the herb run stays too", 2, st.open().size());
	}

	@Test
	public void aSnoozeEndsWithItsContract()
	{
		seen.put(Patch.HERB, new Seen(EMPTY, T0));
		assertNotNull(contractNow(RANARR, false, T0));
		BonusEngine.act(BonusAction.SNOOZE, st, T0, 1, session);
		assertNull(contractNow(RANARR, false, T0 + MIN));
		assertNull("same contract, still snoozed", contractNow(RANARR, true, T0 + 2 * MIN));
		assertEquals("Farming contract: plant guam", contractNow(GUAM, false, T0 + 3 * MIN));
	}

	@Test
	public void looksAtEveryPatchThatCouldDoIt()
	{
		// North has something else growing, south is empty: use south.
		seen.put(Patch.ALLOTMENT_NORTH, new Seen(6, T0));
		seen.put(Patch.ALLOTMENT_SOUTH, new Seen(EMPTY, T0));
		assertEquals("plant watermelons", status(WATERMELON, false, T0).text);
		// Watermelons grown in the north beat an empty south.
		seen.put(Patch.ALLOTMENT_NORTH, new Seen(60, T0));
		assertEquals(Step.HARVEST, status(WATERMELON, false, T0).step);
	}

	@Test
	public void handlesPatchesWithSomethingElseInThem()
	{
		seen.put(Patch.HERB, new Seen(RANARR_PLANTED, T0));
		Status busy = status(GUAM, false, T0);
		assertEquals("doesn't ask you to dig up a growing crop", Step.BUSY, busy.step);
		assertEquals(T0 + 80 * MIN, busy.readyAt);
		assertEquals("clear the ranarr, then plant guam", status(GUAM, false, T0 + 80 * MIN).text);
		seen.put(Patch.HERB, new Seen(GUAM_GROWN, T0));
		assertEquals("harvest your guam", status(GUAM, false, T0).text);
		// A dead herb no longer says which herb it was.
		seen.put(Patch.HERB, new Seen(170, T0));
		assertEquals("clear the dead herb, then plant guam", status(GUAM, false, T0).text);
		// A tree that has already been checked can't finish a new contract.
		seen.put(Patch.TREE, new Seen(13, T0));
		assertEquals("clear the oak tree, then plant an oak tree", status(OAK, false, T0).text);
	}

	@Test
	public void aPatchNeverSeenSaysSo()
	{
		assertEquals(Step.VISIT, status(RANARR, false, T0).step);
		assertEquals("Not seen yet", status(RANARR, false, T0).patches.get(0).text);
	}

	@Test
	public void usesTheFarmingTickOffset()
	{
		seen.put(Patch.HERB, new Seen(RANARR_PLANTED, T0 + 5 * MIN));
		long ready = FarmContract.status(RANARR, false, true, seen, m -> 31, T0).readyAt;
		assertEquals(0, (ready + 31 * MIN) % (20 * MIN));
		assertTrue(ready > T0 + 65 * MIN && ready <= T0 + 85 * MIN);
	}

	/** A real visit: a magic tree contract with the magic tree one stage in, a checked fruit tree, herbs dead or grown. */
	@Test
	public void readsARealGuildVisit()
	{
		long at = 1_797_643_741_000L;
		seen.put(Patch.TREE, new Seen(49, at));
		Status s = FarmContract.status(11, false, true, seen, m -> 31, at);
		assertEquals(Step.GROWING, s.step);
		assertEquals("magic tree", s.text);
		// Stage 1 of 12: eleven more 40-minute ticks.
		assertTrue(s.readyAt > at + 400 * MIN && s.readyAt <= at + 440 * MIN);
	}

	@Test
	public void snoozeIgnoreAndOff()
	{
		seen.put(Patch.HERB, new Seen(RANARR_GROWN, T0));
		assertNotNull(tick(RANARR, false, T0));
		BonusEngine.act(BonusAction.SNOOZE, st, T0, 1, session);
		assertNull(tick(RANARR, false, T0 + 59 * MIN));
		assertNotNull(tick(RANARR, false, T0 + 60 * MIN));
		BonusEngine.act(BonusAction.IGNORE_FOR_SESSION, st, T0, 1, session);
		assertNull(tick(RANARR, false, T0 + 200 * MIN));
		session.clear();
		assertNotNull(tick(RANARR, false, T0 + 200 * MIN));
		settings.kinds.remove(BonusKind.FARM_CONTRACT);
		assertNull(tick(RANARR, false, T0 + 201 * MIN));
		assertNull(st.getContract());
		assertEquals(0, paid);
	}

	@Test
	public void survivesSavingAndLoading()
	{
		seen.put(Patch.HERB, new Seen(EMPTY, T0));
		tick(RANARR, true, T0);
		st.getGuildPatches().put("HERB", new Seen(EMPTY, T0).save());
		com.google.gson.Gson gson = new com.google.gson.Gson();
		BonusState back = gson.fromJson(gson.toJson(st), BonusState.class);
		back.migrate();
		BonusObjective b = back.getCurrent();
		assertEquals(BonusKind.FARM_CONTRACT, b.getKind());
		assertEquals(EMPTY, Seen.parse(back.getGuildPatches().get("HERB")).value);
		FarmContract.update(settings, back, status(0, false, T0), T0, 1, session);
		assertEquals("handed in after a restart still pays", 1, BonusEngine.complete(back, xp, T0).size());
		assertNull(Seen.parse("junk"));
		assertNull(Seen.parse(null));
	}
}
