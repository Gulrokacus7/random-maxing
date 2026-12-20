package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.randommaxing.bonus.BonusAction;
import com.randommaxing.bonus.BonusEngine;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.BonusObjective;
import com.randommaxing.bonus.BonusSettings;
import com.randommaxing.bonus.BonusState;
import com.randommaxing.bonus.FarmContract.Seen;
import com.randommaxing.bonus.GuildCrops.Patch;
import com.randommaxing.bonus.GuildPatches;
import com.randommaxing.bonus.TimedActivities;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Skill;
import org.junit.Before;
import org.junit.Test;

public class GuildPatchesTest
{
	private static final long MIN = 60_000L;
	private static final long T0 = 1_800_000_000_000L;
	// Patch values from guild-crops.txt.
	private static final int EMPTY = 3;
	private static final int OAK_PLANTED = 8;
	private static final int OAK_HALF = 10;
	private static final int OAK_GROWN = 12;
	private static final int OAK_CHECKED = 13;
	private static final int LILY_PLANTED = 37;
	private static final int LILY_GROWN = 41;

	private final BonusSettings s = new BonusSettings();
	private final BonusState st = new BonusState();
	private final Map<Patch, Seen> seen = new EnumMap<>(Patch.class);
	private final Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
	private final Set<String> session = new HashSet<>();
	private int paid;

	@Before
	public void setUp()
	{
		s.timed = true;
		s.kinds = EnumSet.of(BonusKind.GUILD_PATCHES, BonusKind.BIRDHOUSE_RUN);
		s.guildPatches = EnumSet.of(Patch.TREE, Patch.FLOWER);
		s.guildWithRuns = false;
	}

	/** One check, the way the plugin does it; returns the guild bonus if it's open. */
	private BonusObjective tick(long now)
	{
		GuildPatches.update(s, st, seen, m -> -1, now, 1, session);
		paid += BonusEngine.complete(st, xp, now).size();
		BonusEngine.refresh(s, st, xp, now, 1, session);
		GuildPatches.update(s, st, seen, m -> -1, now, 1, session);
		return st.open().stream().filter(b -> b.getKind() == BonusKind.GUILD_PATCHES).findFirst().orElse(null);
	}

	@Test
	public void comesUpWhenGrownAndPaysOnceEveryPatchIsDone()
	{
		seen.put(Patch.TREE, new Seen(OAK_PLANTED, T0));
		seen.put(Patch.FLOWER, new Seen(LILY_PLANTED, T0));
		seen.put(Patch.REDWOOD, new Seen(18 - 1, T0));
		assertNull(tick(T0));
		assertEquals("Farming Guild patches: flower", tick(T0 + 20 * MIN).getTitle());
		// The oak joins once it's grown too. The redwood isn't followed.
		BonusObjective b = tick(T0 + 160 * MIN);
		assertEquals("Farming Guild patches: flower, tree", b.getTitle());
		assertEquals("0/2 patches", b.progressText(xp));
		seen.put(Patch.FLOWER, new Seen(LILY_PLANTED, T0 + 161 * MIN));
		assertEquals("1/2 patches", tick(T0 + 161 * MIN).progressText(xp));
		seen.put(Patch.TREE, new Seen(OAK_CHECKED, T0 + 162 * MIN));
		assertNull(tick(T0 + 162 * MIN));
		assertEquals(1, paid);
		assertNull("a checked tree isn't ready again", tick(T0 + 163 * MIN));
	}

	@Test
	public void pairedPatchesWaitForARun()
	{
		s.guildWithRuns = true;
		seen.put(Patch.TREE, new Seen(OAK_GROWN, T0));
		st.getReadyAt().put("BIRDHOUSE", T0 + 30 * MIN);
		assertNull("ready, but no run yet", tick(T0));
		assertNotNull(tick(T0 + 30 * MIN));
		assertEquals("beside the run", BonusKind.BIRDHOUSE_RUN, st.open().get(0).getKind());
		// No runs turned on: there's nothing to wait for.
		s.kinds = EnumSet.of(BonusKind.GUILD_PATCHES);
		st.setCurrent(null);
		st.getQueue().clear();
		assertNotNull(tick(T0 + 31 * MIN));
	}

	@Test
	public void aPatchThatWasNotReadyAfterAllDoesNotPay()
	{
		seen.put(Patch.TREE, new Seen(OAK_PLANTED, T0));
		assertNotNull(tick(T0 + 160 * MIN));
		// You get there and it's only half grown (it was diseased for a while).
		seen.put(Patch.TREE, new Seen(OAK_HALF, T0 + 161 * MIN));
		assertNull(tick(T0 + 161 * MIN));
		assertEquals(0, paid);
	}

	@Test
	public void aBushComesBackEachTimeItsFullOrOnlyWhenNew()
	{
		s.guildPatches = EnumSet.of(Patch.BUSH);
		// Whiteberries: 59 = picked clean, 63 = all four back, 20 minutes each.
		seen.put(Patch.BUSH, new Seen(59, T0));
		assertNull(tick(T0 + 79 * MIN));
		assertEquals("Ready soon: guild bush (regrowing) in 1m", TimedActivities.soon(s, st, 60, T0 + 79 * MIN, 1, session));
		assertNotNull(tick(T0 + 80 * MIN));
		seen.put(Patch.BUSH, new Seen(61, T0 + 81 * MIN));
		assertNotNull("half picked: still on the list", tick(T0 + 81 * MIN));
		seen.put(Patch.BUSH, new Seen(59, T0 + 82 * MIN));
		assertNull(tick(T0 + 82 * MIN));
		assertEquals(1, paid);
		s.guildRegrow = EnumSet.noneOf(Patch.class);
		assertNull("only new ones", tick(T0 + 300 * MIN));
		seen.put(Patch.BUSH, new Seen(254, T0 + 301 * MIN));
		assertNotNull("a new one, not checked yet", tick(T0 + 301 * MIN));
		seen.put(Patch.BUSH, new Seen(63, T0 + 302 * MIN));
		assertNull("checked", tick(T0 + 302 * MIN));
		assertEquals(2, paid);
	}

	@Test
	public void theCompostBinComesUpWhenItHasRotted()
	{
		s.guildPatches = EnumSet.of(Patch.COMPOST);
		seen.put(Patch.COMPOST, new Seen(50 - 5, T0));
		assertNull("still filling it", tick(T0));
		seen.put(Patch.COMPOST, new Seen(97, T0));
		assertNull(tick(T0 + 79 * MIN));
		assertEquals("Farming Guild patches: compost bin", tick(T0 + 80 * MIN).getTitle());
		seen.put(Patch.COMPOST, new Seen(185, T0 + 81 * MIN));
		assertNotNull("ten buckets of ultracompost left", tick(T0 + 81 * MIN));
		seen.put(Patch.COMPOST, new Seen(0, T0 + 82 * MIN));
		assertNull(tick(T0 + 82 * MIN));
		assertEquals(1, paid);
	}

	@Test
	public void snoozeSettingsAndSaving()
	{
		seen.put(Patch.FLOWER, new Seen(LILY_GROWN, T0));
		BonusObjective b = tick(T0);
		com.google.gson.Gson gson = new com.google.gson.Gson();
		BonusState back = gson.fromJson(gson.toJson(st), BonusState.class);
		back.migrate();
		assertEquals(b.getTitle(), back.copy().open().get(0).getTitle());
		assertTrue(BonusEngine.act(BonusAction.SNOOZE, b.getId(), st, T0, 1, session));
		assertNull(tick(T0 + 59 * MIN));
		assertNotNull(tick(T0 + 60 * MIN));
		s.guildPatches = EnumSet.of(Patch.HERB, Patch.TREE);
		assertNull("not followed any more", tick(T0 + 61 * MIN));
		seen.put(Patch.TREE, new Seen(OAK_PLANTED, T0 + 61 * MIN));
		tick(T0 + 61 * MIN);
		assertEquals("Ready soon: guild tree in 20m", TimedActivities.soon(s, st, 60, T0 + 201 * MIN, 1, session));
		s.kinds = EnumSet.of(BonusKind.BIRDHOUSE_RUN);
		assertNull(tick(T0 + 300 * MIN));
		assertNull(st.getGuildView());
		assertEquals(0, paid);
	}
}
