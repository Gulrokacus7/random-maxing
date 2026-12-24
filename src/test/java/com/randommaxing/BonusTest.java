package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.randommaxing.bonus.BonusAction;
import com.randommaxing.bonus.BonusCategory;
import com.randommaxing.bonus.BonusController;
import com.randommaxing.bonus.BonusEngine;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.BonusObjective;
import com.randommaxing.bonus.BonusSettings;
import com.randommaxing.bonus.BonusState;
import com.randommaxing.bonus.BonusTrigger;
import com.randommaxing.bonus.QuestEligibility;
import com.randommaxing.bonus.RunType;
import com.randommaxing.bonus.TimedActivities;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Skill;
import org.junit.Test;

/** Bonus objectives: timed activities, random challenges, the queue and the four actions. */
public class BonusTest
{
	private static final long MIN = 60_000L;
	private static final long OBJ_A = 1_000L;
	private static final long OBJ_B = 2_000L;
	private static final Map<Skill, Integer> XP = new EnumMap<>(Skill.class);

	/** Timed activities on (herb, tree, fruit tree, birdhouse runs), challenges off. */
	private static BonusSettings timed()
	{
		BonusSettings s = new BonusSettings();
		s.timed = true;
		s.challenges = false;
		s.kinds = EnumSet.of(BonusKind.HERB_RUN, BonusKind.TREE_RUN, BonusKind.FRUIT_TREE_RUN, BonusKind.BIRDHOUSE_RUN);
		return s;
	}

	/** Challenges on with the given kinds, every roll succeeds and no cooldown (unless a test sets one). */
	private static BonusSettings challenges(BonusKind... kinds)
	{
		BonusSettings s = new BonusSettings();
		s.timed = false;
		s.challenges = true;
		s.chance = 100;
		s.cooldownMinutes = 0;
		s.kinds = EnumSet.noneOf(BonusKind.class);
		s.kinds.addAll(Arrays.asList(kinds));
		return s;
	}

	private static BonusObjective refresh(BonusSettings s, BonusState st, long now, long main, Set<String> session)
	{
		return BonusEngine.refresh(s, st, XP, now, main, session);
	}

	private static BonusObjective refresh(BonusSettings s, BonusState st, long now)
	{
		return refresh(s, st, now, OBJ_A, new HashSet<>());
	}

	private static BonusObjective roll(BonusEngine e, BonusSettings s, BonusState st, long now, long main, Set<String> session,
		List<QuestEligibility.Quest> quests)
	{
		return e.rollChallenge(BonusTrigger.BETWEEN, s, st, XP, Arrays.asList(Skill.MINING), () -> quests, now, main, session);
	}

	private static BonusObjective roll(BonusEngine e, BonusSettings s, BonusState st, long now)
	{
		return roll(e, s, st, now, OBJ_A, new HashSet<>(), Collections.emptyList());
	}

	// ------------------------------------------------------------ planting and timers

	@Test
	public void plantingMessagesAndItemsAreRecognised()
	{
		RunType.Planting p = RunType.fromChat("You plant a ranarr seed in the herb patch.");
		assertNotNull(p);
		assertEquals(RunType.HERB, p.type);
		assertEquals("ranarr seed", p.item);
		assertEquals(RunType.FRUIT_TREE, RunType.fromChat("You plant the palm sapling in the fruit tree patch.").type);
		assertEquals(RunType.TREE, RunType.fromChat("You plant the Magic sapling in the tree patch.").type);
		assertNull(RunType.fromChat("You plant 3 potato seeds in the allotment."));
		assertEquals(RunType.HERB, RunType.forItem("Torstol seed"));
		assertNull(RunType.forItem("Potato seed"));
		assertEquals(480, RunType.minutesFor("Magic sapling", RunType.TREE));
	}

	@Test
	public void aPlantingCreatesTheRightTimer()
	{
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		assertEquals(Long.valueOf(80 * MIN), st.getReadyAt().get("HERB"));
		assertEquals(80 * MIN, TimedActivities.cycleMs(st, RunType.HERB));
		assertFalse(TimedActivities.isReady(st, RunType.HERB, 80 * MIN - 1));
		assertTrue(TimedActivities.isReady(st, RunType.HERB, 80 * MIN));
	}

	@Test
	public void cropsAreReadyOnTheAccountsFarmingTick()
	{
		// From a real account: offset 31, last herb planted 20:20:57, Time Tracking says done at 21:29.
		long planted = 1797643257287L;
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", planted, 30 * MIN, 31);
		assertEquals(Long.valueOf(1797647340000L), st.getReadyAt().get("HERB"));

		for (RunType t : new RunType[]{RunType.HERB, RunType.TREE, RunType.FRUIT_TREE, RunType.HESPORI})
		{
			BonusState a = new BonusState();
			BonusEngine.onPlant(a, t, null, planted, 30 * MIN, 31);
			long early = planted + t.getDefaultMinutes() * MIN - a.getReadyAt().get(t.name());
			assertTrue(t + " at most one tick sooner", early >= 0 && early < t.getTickMinutes() * MIN);
			assertEquals(t + " on a tick", 0, (a.getReadyAt().get(t.name()) + 31 * MIN) % (t.getTickMinutes() * MIN));
		}

		// Birdhouses run from when they're seeded; an unknown offset keeps the full growth time.
		BonusState b = new BonusState();
		BonusEngine.onPlant(b, RunType.BIRDHOUSE, null, planted, 30 * MIN, 31);
		assertEquals(Long.valueOf(planted + 50 * MIN), b.getReadyAt().get("BIRDHOUSE"));
		BonusEngine.onPlant(b, RunType.HERB, "Ranarr seed", planted, 30 * MIN, TimedActivities.UNKNOWN_OFFSET);
		assertEquals(Long.valueOf(planted + 80 * MIN), b.getReadyAt().get("HERB"));
	}

	@Test
	public void timersCanBeEdited()
	{
		BonusState st = new BonusState();
		BonusSettings s = timed();
		java.util.Set<String> session = new java.util.HashSet<>();
		long now = 10_000 * MIN;

		// Time left, then ready now: offered, even after being ignored.
		BonusEngine.setReadyIn(st, RunType.TREE, 45, now, session);
		assertEquals(Long.valueOf(now + 45 * MIN), st.getReadyAt().get("TREE"));
		assertNull(refresh(s, st, now));
		session.add("TREE");
		BonusEngine.setReadyIn(st, RunType.TREE, 0, now, session);
		assertTrue(session.isEmpty());
		assertEquals(BonusKind.TREE_RUN, refresh(s, st, now).getKind());

		// "I just did it" keeps the crop's growth time, removes the run on show and pays nothing.
		st.getCycleMs().put("TREE", 480 * MIN);
		BonusEngine.setJustDone(st, RunType.TREE, now, TimedActivities.UNKNOWN_OFFSET, session);
		assertNull(st.getCurrent());
		assertEquals(0, st.getCompleted());
		assertEquals(Long.valueOf(now + 480 * MIN), st.getReadyAt().get("TREE"));
		assertNull(refresh(s, st, now + 479 * MIN));
		assertNotNull(refresh(s, st, now + 480 * MIN));

		// Cleared: nothing until the next planting.
		BonusEngine.clearTimer(st, RunType.TREE, now + 480 * MIN, session);
		assertNull(st.getCurrent());
		assertNull(refresh(s, st, now + 5000 * MIN));
		BonusEngine.onPlant(st, RunType.TREE, "Magic sapling", now + 5000 * MIN);
		assertEquals(Long.valueOf(now + 5480 * MIN), st.getReadyAt().get("TREE"));
	}

	@Test
	public void groupedPlantingsAreOneRunReadyWithTheSlowestPatch()
	{
		BonusState st = new BonusState();
		long ten = 600 * MIN;
		BonusEngine.onPlant(st, RunType.TREE, "Oak sapling", ten);
		BonusEngine.onPlant(st, RunType.TREE, "Magic sapling", ten + 12 * MIN);
		BonusEngine.onPlant(st, RunType.TREE, "Oak sapling", ten + 24 * MIN);
		assertEquals("one run: ready when the magic tree is", Long.valueOf(ten + 12 * MIN + 480 * MIN), st.getReadyAt().get("TREE"));
		assertEquals(480 * MIN, TimedActivities.cycleMs(st, RunType.TREE));

		// The first run's patches were all planted within 30 minutes of each other: exactly one offer.
		BonusSettings s = timed();
		BonusObjective b = refresh(s, st, ten + 500 * MIN);
		assertEquals(BonusKind.TREE_RUN, b.getKind());
		assertTrue(st.getQueue().isEmpty());

		// Planted well after the window: a new run with its own timer.
		BonusEngine.onPlant(st, RunType.TREE, "Oak sapling", ten + 600 * MIN);
		assertEquals(Long.valueOf(ten + 760 * MIN), st.getReadyAt().get("TREE"));

		// The window can be set.
		BonusState st2 = new BonusState();
		BonusEngine.onPlant(st2, RunType.HERB, "Ranarr seed", 0, 5 * MIN);
		BonusEngine.onPlant(st2, RunType.HERB, "Ranarr seed", 10 * MIN, 5 * MIN);
		assertEquals("outside a 5 minute window: a new run", Long.valueOf(90 * MIN), st2.getReadyAt().get("HERB"));
	}

	@Test
	public void differentRunTypesKeepTheirOwnTimers()
	{
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st, RunType.FRUIT_TREE, "Palm sapling", 5 * MIN);
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 10 * MIN);
		assertEquals(Long.valueOf(80 * MIN), st.getReadyAt().get("HERB"));
		assertEquals(Long.valueOf(965 * MIN), st.getReadyAt().get("FRUIT_TREE"));
		assertEquals(Long.valueOf(60 * MIN), st.getReadyAt().get("BIRDHOUSE"));
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 20 * MIN);
		assertEquals("other runs untouched", Long.valueOf(965 * MIN), st.getReadyAt().get("FRUIT_TREE"));
	}

	// ------------------------------------------------------------ timed offers

	@Test
	public void aReadyRunIsOfferedAtOnceWithNoChanceRollOrMainObjective()
	{
		BonusSettings s = timed();
		s.chance = 0;
		s.midway = false;
		s.between = false;
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		assertNull("still growing", refresh(s, st, 79 * MIN, 0, new HashSet<>()));
		BonusObjective b = refresh(s, st, 80 * MIN, 0, new HashSet<>());
		assertNotNull("no main objective, no roll, no halfway: still offered", b);
		assertEquals(BonusCategory.TIMED, b.getCategory());
		assertEquals(BonusTrigger.READY, b.getTrigger());
		assertEquals("Herb run: plant 5 herb patches", b.getTitle());
		assertNull("offered once per crop", refresh(s, st, 90 * MIN, 0, new HashSet<>()));
		assertTrue(st.getQueue().isEmpty());
	}

	@Test
	public void timersSurviveRestartsAndKeepRunningWhileLoggedOut()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		assertNull(refresh(s, st, 10 * MIN));
		// Log out (or restart the client) 10 minutes in: only the saved JSON survives.
		String saved = new Gson().toJson(st);
		BonusState loaded = new Gson().fromJson(saved, BonusState.class);
		loaded.migrate();
		// Back two hours later: the herbs grew meanwhile and are offered straight away.
		BonusObjective b = refresh(s, loaded, 130 * MIN, OBJ_A, new HashSet<>());
		assertNotNull(b);
		assertEquals(BonusKind.HERB_RUN, b.getKind());
	}

	@Test
	public void severalReadyRunsAreQueuedNotLost()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st, RunType.TREE, "Oak sapling", 0);
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 0);
		BonusObjective first = refresh(s, st, 300 * MIN);
		assertNotNull(first);
		assertEquals("one on show, two waiting", 2, st.getQueue().size());
		for (int i = 0; i < first.getRequired(); i++)
		{
			BonusEngine.onPlant(st, first.getKind().getRun(), null, 301 * MIN);
		}
		assertEquals(1, BonusEngine.complete(st, XP).size());
		BonusObjective second = refresh(s, st, 302 * MIN);
		assertNotNull("the next one comes up", second);
		assertTrue(second.getKind() != first.getKind());
		assertEquals(1, st.getQueue().size());
	}

	@Test
	public void herbAndBirdhouseRunIsOfferedInsteadOfTwoAndNeedsBothParts()
	{
		BonusSettings s = timed();
		s.kinds.add(BonusKind.FARM_AND_BIRDHOUSE);
		s.herbPatches = 2;
		s.birdhouses = 1;
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 0);
		BonusObjective b = refresh(s, st, 100 * MIN);
		assertEquals(BonusKind.FARM_AND_BIRDHOUSE, b.getKind());
		assertTrue("no separate herb or birdhouse run", st.getQueue().isEmpty());
		BonusEngine.onPlant(st, RunType.HERB, "ranarr seed", 101 * MIN);
		BonusEngine.onPlant(st, RunType.HERB, "ranarr seed", 101 * MIN);
		assertFalse("birdhouse still missing", st.getCurrent().isComplete(XP));
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 102 * MIN);
		assertEquals(1, BonusEngine.complete(st, XP).size());
	}

	@Test
	public void everyReadyActivityIsOpenAndHasItsOwnActions()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 0);
		refresh(s, st, 100 * MIN);
		assertEquals(2, st.open().size());
		BonusObjective herbs = st.open().get(0);
		BonusObjective birds = st.open().get(1);
		assertEquals(st.getCurrent(), herbs);
		// Snoozing the second one leaves the first alone.
		assertTrue(BonusEngine.act(BonusAction.SNOOZE, birds.getId(), st, 100 * MIN, OBJ_A, new HashSet<>()));
		assertEquals(java.util.Collections.singletonList(herbs), st.open());
		assertFalse("already gone", BonusEngine.act(BonusAction.SNOOZE, birds.getId(), st, 100 * MIN, OBJ_A, new HashSet<>()));
		assertNull(refresh(s, st, 101 * MIN));
		// A random challenge waiting its turn isn't open.
		st.getQueue().add(BonusObjective.once(BonusKind.RAID, BonusTrigger.BETWEEN, 101 * MIN));
		assertEquals(1, st.open().size());
	}

	@Test
	public void theNoteNamesWhatIsReadySoon()
	{
		BonusSettings s = timed();
		s.kinds = EnumSet.of(BonusKind.HERB_RUN, BonusKind.BIRDHOUSE_RUN, BonusKind.TREE_RUN);
		BonusState st = new BonusState();
		st.getReadyAt().put("HERB", 25 * MIN);
		st.getReadyAt().put("BIRDHOUSE", 40 * MIN);
		st.getReadyAt().put("TREE", 80 * MIN);
		st.getReadyAt().put("FRUIT_TREE", 10 * MIN);
		Set<String> none = new HashSet<>();
		assertEquals("Ready soon: herbs in 25m", TimedActivities.soon(s, st, 30, 0, OBJ_A, none));
		assertEquals("Ready soon: herbs in 25m, birdhouses in 40m", TimedActivities.soon(s, st, 60, 0, OBJ_A, none));
		assertEquals("Ready soon: herbs in 25m, birdhouses in 40m, trees in 1h 20m", TimedActivities.soon(s, st, 120, 0, OBJ_A, none));
		assertNull("off", TimedActivities.soon(s, st, 0, 0, OBJ_A, none));
		assertEquals("ignored ones aren't mentioned", "Ready soon: birdhouses in 40m",
			TimedActivities.soon(s, st, 60, 0, OBJ_A, new HashSet<>(java.util.Arrays.asList("HERB"))));

		// Timed together: one entry, for the slower one.
		s.kinds.add(BonusKind.FARM_AND_BIRDHOUSE);
		assertEquals("Ready soon: herbs + birdhouses in 40m", TimedActivities.soon(s, st, 60, 0, OBJ_A, none));
		assertEquals("Ready soon: herbs + birdhouses in 10m, trees in 50m", TimedActivities.soon(s, st, 60, 30 * MIN, OBJ_A, none));
		// Open already: not "soon".
		refresh(s, st, 40 * MIN);
		assertEquals("Ready soon: trees in 40m", TimedActivities.soon(s, st, 60, 40 * MIN, OBJ_A, none));
		// Snoozed: it's back when the snooze ends.
		BonusEngine.act(BonusAction.SNOOZE, st, 40 * MIN, OBJ_A, none);
		st.getSnoozedUntil().put("HERB", 60 * MIN);
		st.getSnoozedUntil().put("BIRDHOUSE", 70 * MIN);
		assertEquals("Ready soon: herbs + birdhouses in 20m, trees in 30m", TimedActivities.soon(s, st, 60, 50 * MIN, OBJ_A, none));
	}

	@Test
	public void anOpenHerbRunTakesInTheBirdhousesOnceTimedTogether()
	{
		// Offered apart, the birdhouses done, the herbs left open at 1 of 2.
		BonusSettings s = timed();
		s.herbPatches = 2;
		s.birdhouses = 1;
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 0);
		assertEquals(BonusKind.HERB_RUN, refresh(s, st, 100 * MIN).getKind());
		assertEquals(1, st.getQueue().size());
		BonusState bothOpen = st.copy();
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 101 * MIN);
		assertEquals(1, BonusEngine.complete(st, XP).size());

		// Now timed together: nothing changes until the birdhouses are ready again.
		s.kinds.add(BonusKind.FARM_AND_BIRDHOUSE);
		assertNull(refresh(s, st, 110 * MIN));
		assertEquals(BonusKind.HERB_RUN, st.getCurrent().getKind());
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 140 * MIN);
		BonusObjective b = refresh(s, st, 155 * MIN);
		assertEquals("announced as both", BonusKind.FARM_AND_BIRDHOUSE, b.getKind());
		assertEquals("1/2 herbs \u00b7 0/1 birdhouses", b.progressText(XP));
		assertNull("only once", refresh(s, st, 156 * MIN));
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 157 * MIN);
		assertTrue(BonusEngine.complete(st, XP).isEmpty());
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 158 * MIN);
		assertEquals(1, BonusEngine.complete(st, XP).size());
		assertNull(st.getCurrent());

		// Both still open on their own: they become one.
		assertEquals(BonusKind.FARM_AND_BIRDHOUSE, refresh(s, bothOpen, 101 * MIN).getKind());
		assertTrue(bothOpen.getQueue().isEmpty());

		// Birdhouses snoozed: the herb run stays as it is.
		BonusState snoozed = new BonusState();
		BonusSettings apart = timed();
		BonusEngine.onPlant(snoozed, RunType.HERB, "Ranarr seed", 0);
		assertEquals(BonusKind.HERB_RUN, refresh(apart, snoozed, 100 * MIN).getKind());
		BonusEngine.onPlant(snoozed, RunType.BIRDHOUSE, null, 100 * MIN);
		snoozed.getSnoozedUntil().put("BIRDHOUSE", 300 * MIN);
		assertNull(refresh(s, snoozed, 200 * MIN));
		assertEquals(BonusKind.HERB_RUN, snoozed.getCurrent().getKind());
	}

	@Test
	public void herbAndBirdhouseDoneTogetherComeUpWhenBothAreReady()
	{
		// Singles on too: birdhouses (ready at 60) wait for the herbs (ready at 80) instead of coming up alone.
		BonusSettings s = timed();
		s.kinds.add(BonusKind.FARM_AND_BIRDHOUSE);
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, 10 * MIN);
		assertNull("birdhouses ready, herbs not: nothing yet", refresh(s, st, 65 * MIN));
		BonusObjective b = refresh(s, st, 80 * MIN);
		assertEquals(BonusKind.FARM_AND_BIRDHOUSE, b.getKind());
		assertTrue(st.getQueue().isEmpty());

		// Also when they were planted hours apart.
		BonusState st2 = new BonusState();
		BonusEngine.onPlant(st2, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st2, RunType.BIRDHOUSE, null, 300 * MIN);
		assertNull(refresh(s, st2, 320 * MIN));
		assertEquals(RunType.BIRDHOUSE, TimedActivities.waitsFor(st2, s, RunType.HERB, 320 * MIN));
		assertNull("that one is still growing itself", TimedActivities.waitsFor(st2, s, RunType.BIRDHOUSE, 90 * MIN));
		assertEquals(BonusKind.FARM_AND_BIRDHOUSE, refresh(s, st2, 350 * MIN).getKind());

		// Not timed together, or with birdhouses off: each on its own.
		BonusSettings apart = timed();
		BonusSettings herbsOnly = timed();
		herbsOnly.kinds = EnumSet.of(BonusKind.HERB_RUN, BonusKind.FARM_AND_BIRDHOUSE);
		assertFalse(herbsOnly.allows(BonusKind.FARM_AND_BIRDHOUSE));
		BonusState st3 = new BonusState();
		BonusEngine.onPlant(st3, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st3, RunType.BIRDHOUSE, null, 300 * MIN);
		assertEquals(BonusKind.HERB_RUN, refresh(herbsOnly, st3.copy(), 100 * MIN).getKind());
		assertEquals(BonusKind.HERB_RUN, refresh(apart, st3, 100 * MIN).getKind());
	}

	@Test
	public void startTrackingNowOffersRunsWithNoTimerYet()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.TREE, "Magic sapling", 0);
		assertNull("nothing ready before starting", refresh(s, st, MIN));
		int started = TimedActivities.startNow(s, st, 2 * MIN);
		assertTrue("the enabled runs with no timer start", started >= 1);
		assertTrue("an already-timed run keeps its timer", st.getReadyAt().get(RunType.TREE.name()) > 100 * MIN);
		BonusObjective b = refresh(s, st, 2 * MIN);
		assertNotNull("a started run comes up straight away", b);
		assertTrue("not the tree run, which is still growing", b.getKind() != BonusKind.TREE_RUN);
		assertEquals("pressing it again changes nothing", 0, TimedActivities.startNow(s, st, 3 * MIN));
	}

	@Test
	public void theFirstRunLearnsYourPatchCount()
	{
		BonusSettings s = timed();
		s.herbPatches = 0; // learn
		BonusState st = new BonusState();
		TimedActivities.startNow(s, st, MIN);
		BonusObjective b = refresh(s, st, MIN);
		assertEquals(BonusKind.HERB_RUN, b.getKind());
		assertEquals("Herb run: plant all your herb patches", b.getTitle());
		assertTrue(b.isLearning());
		for (int i = 0; i < 6; i++)
		{
			BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", (2 + i) * MIN);
		}
		assertEquals("6 patches so far", st.getCurrent().progressText(new java.util.EnumMap<>(net.runelite.api.Skill.class)));
		assertTrue("not done while still planting", BonusEngine.complete(st, new java.util.EnumMap<>(net.runelite.api.Skill.class), 9 * MIN).isEmpty());
		assertEquals("done once you've stopped for a while", 1,
			BonusEngine.complete(st, new java.util.EnumMap<>(net.runelite.api.Skill.class), 7 * MIN + BonusObjective.LEARN_FINISH_MS).size());
		assertEquals(Integer.valueOf(6), st.getPatchesKnown().get(RunType.HERB.name()));
		assertEquals("later runs use the learned count", 6, s.patchesFor(RunType.HERB, st));
		s.herbPatches = 4;
		assertEquals("your own number wins", 4, s.patchesFor(RunType.HERB, st));
	}

	@Test
	public void plantingMoreThanYouSaidRaisesTheCount()
	{
		BonusSettings s = timed();
		s.fruitTreePatches = 5;
		BonusState st = new BonusState();
		for (int i = 0; i < 7; i++)
		{
			BonusEngine.onPlant(st, RunType.FRUIT_TREE, "Palm sapling", i * MIN);
		}
		assertEquals("7 in one run beats the 5 you said", 7, s.wentOver(RunType.FRUIT_TREE, st));
		s.fruitTreePatches = 7;
		assertEquals("saved as the new number, not over any more", 0, s.wentOver(RunType.FRUIT_TREE, st));

		// Telling it a number fixes a run that's counting up.
		BonusObjective b = BonusObjective.run(BonusKind.TREE_RUN, BonusTrigger.READY, 0, 0);
		st.setCurrent(b);
		assertTrue(b.isLearning());
		BonusEngine.setPatches(st, RunType.TREE, 4);
		assertEquals("Tree run: plant 4 tree patches", b.getTitle());
		assertTrue(!b.isLearning());
	}

	@Test
	public void hesporiIsTimedFromItsSeed()
	{
		assertEquals(RunType.HESPORI, RunType.forItem("Hespori seed"));
		assertEquals(1920, RunType.minutesFor("Hespori seed", RunType.HESPORI));
		BonusSettings s = timed();
		s.kinds.add(BonusKind.HESPORI_RUN);
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HESPORI, "Hespori seed", 0);
		assertNull(refresh(s, st, 1900 * MIN));
		BonusObjective b = refresh(s, st, 1921 * MIN);
		assertEquals(BonusKind.HESPORI_RUN, b.getKind());
		assertEquals("Hespori: fight it and plant a new seed", b.getTitle());
	}

	@Test
	public void aHalfDoneRunStartsOverOnceItsCropsHaveGrownAgain()
	{
		BonusSettings s = timed();
		s.kinds.add(BonusKind.FARM_AND_BIRDHOUSE);
		BonusState st = new BonusState();
		BonusObjective b = BonusObjective.farmAndBirdhouse(BonusTrigger.READY, 5, 4, 0);
		st.setCurrent(b);
		for (int i = 0; i < 4; i++)
		{
			BonusEngine.onPlant(st, RunType.BIRDHOUSE, null, i * MIN);
		}
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 5 * MIN);
		java.util.Map<net.runelite.api.Skill, Integer> xp = new java.util.EnumMap<>(net.runelite.api.Skill.class);
		assertEquals("1/5 herbs \u00b7 4/4 birdhouses", b.progressText(xp));
		refresh(s, st, 30 * MIN);
		assertEquals("nothing grown yet", "1/5 herbs \u00b7 4/4 birdhouses", st.getCurrent().progressText(xp));
		refresh(s, st, 60 * MIN);
		assertEquals("birdhouses grown again (50 min): that part starts over", "1/5 herbs \u00b7 0/4 birdhouses",
			st.getCurrent().progressText(xp));
		refresh(s, st, 90 * MIN);
		assertEquals("herbs grown too (80 min)", "0/5 herbs \u00b7 0/4 birdhouses", st.getCurrent().progressText(xp));
	}

	@Test
	public void aWaitingRunIsNotBlockedByARandomChallenge()
	{
		BonusSettings s = timed();
		s.challenges = true;
		s.chance = 100;
		s.cooldownMinutes = 0;
		s.kinds.add(BonusKind.RAID);
		BonusEngine e = new BonusEngine(new Random(1));
		BonusState st = new BonusState();
		roll(e, s, st, 0);
		assertEquals(BonusKind.RAID, refresh(s, st, 0).getKind());
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", MIN);
		BonusObjective b = refresh(s, st, 90 * MIN);
		assertEquals("the ready run takes the slot", BonusKind.HERB_RUN, b.getKind());
		assertEquals("the raid waits, not lost", BonusKind.RAID, st.getQueue().get(0).getKind());
	}

	@Test
	public void runsPlantedWhileWaitingStillCount()
	{
		BonusSettings s = timed();
		s.treePatches = 1;
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.onPlant(st, RunType.TREE, "Oak sapling", 0);
		refresh(s, st, 300 * MIN);
		assertEquals(BonusKind.TREE_RUN, st.getQueue().get(0).getKind());
		BonusEngine.onPlant(st, RunType.TREE, "Oak sapling", 301 * MIN);
		List<BonusObjective> done = BonusEngine.complete(st, XP);
		assertEquals("the waiting tree run is done and pays", 1, done.size());
		assertTrue(st.getQueue().isEmpty());
	}

	// ------------------------------------------------------------ the four actions

	@Test
	public void completingPaysExactlyOnceEvenAfterARestart()
	{
		BonusState st = new BonusState();
		BonusObjective b = BonusObjective.once(BonusKind.RAID, BonusTrigger.BETWEEN, 0);
		st.setCurrent(b);
		assertTrue(BonusEngine.onGameMessage(st, "Your completed Chambers of Xeric count is: 51."));
		assertEquals(1, BonusEngine.complete(st, XP).size());
		assertEquals(1, st.getCompleted());
		assertEquals(Integer.valueOf(1), st.getCompletedByKind().get("RAID"));
		// The same bonus coming back (a crash before the save landed, then reloaded) never pays again.
		BonusState reloaded = new Gson().fromJson(new Gson().toJson(st), BonusState.class);
		reloaded.setCurrent(b.copy());
		assertTrue(BonusEngine.complete(reloaded, XP).isEmpty());
		assertEquals(1, reloaded.getCompleted());
	}

	@Test
	public void timedSnoozeHidesItForOneGrowthCycleAndLeavesTheTimerAlone()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		assertNotNull(refresh(s, st, 80 * MIN));
		assertTrue(BonusEngine.act(BonusAction.SNOOZE, st, 100 * MIN, OBJ_A, new HashSet<>()));
		assertNull(st.getCurrent());
		assertEquals("planting info untouched", Long.valueOf(80 * MIN), st.getReadyAt().get("HERB"));
		assertEquals(Long.valueOf(0L), st.getPlantedAt().get("HERB"));
		assertNull(refresh(s, st, 179 * MIN));
		BonusObjective back = refresh(s, st, 180 * MIN);
		assertNotNull("back after one 80 minute cycle", back);
		assertEquals(BonusKind.HERB_RUN, back.getKind());
		assertEquals(1, st.getSnoozed());
		assertEquals(0, st.getDismissed());
		assertEquals(0, st.getCompleted());
	}

	@Test
	public void snoozeForAnHourComesBackAfterTheHourEvenWhenTheCycleIsLonger()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		assertNotNull(refresh(s, st, 80 * MIN));
		assertTrue(BonusEngine.act(BonusAction.SNOOZE_HOUR, st, 100 * MIN, OBJ_A, new HashSet<>()));
		assertNull(st.getCurrent());
		assertEquals("planting info untouched", Long.valueOf(80 * MIN), st.getReadyAt().get("HERB"));
		assertNull(refresh(s, st, 159 * MIN));
		BonusObjective back = refresh(s, st, 160 * MIN);
		assertNotNull("back after one hour, not one 80 minute cycle", back);
		assertEquals(BonusKind.HERB_RUN, back.getKind());
		assertEquals(1, st.getSnoozed());
		assertEquals(0, st.getIgnored());
	}

	@Test
	public void challengeSnoozeForAnHourHoldsEveryChallengeForAtLeastAnHour()
	{
		BonusSettings s = challenges(BonusKind.RAID, BonusKind.COMBAT_TASK);
		s.cooldownMinutes = 20;
		BonusEngine e = new BonusEngine(new Random(3));
		BonusState st = new BonusState();
		long t = 1000 * MIN;
		roll(e, s, st, t);
		refresh(s, st, t);
		BonusEngine.act(BonusAction.SNOOZE_HOUR, st, t + MIN, OBJ_A, new HashSet<>());
		assertNull(st.getCurrent());
		assertNull(roll(e, s, st, t + 59 * MIN));
		assertNotNull(roll(e, s, st, t + 90 * MIN));
		assertEquals(0, st.getDismissed());
	}

	@Test
	public void disableHidesItForThisLoginLikeIgnoreUntilLogout()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		assertNotNull(refresh(s, st, 80 * MIN));
		Set<String> session = new HashSet<>();
		assertTrue(BonusEngine.act(BonusAction.DISABLE, st, 81 * MIN, OBJ_A, session));
		assertNull(st.getCurrent());
		assertTrue(session.contains("HERB"));
		assertEquals(1, st.getIgnored());
		assertEquals(0, st.getCompleted());
	}

	@Test
	public void challengeSnoozeDoesNotRerollTheSameChallengeStraightAway()
	{
		BonusSettings s = challenges(BonusKind.RAID, BonusKind.COMBAT_TASK);
		s.cooldownMinutes = 20;
		BonusEngine e = new BonusEngine(new Random(3));
		BonusState st = new BonusState();
		long t = 1000 * MIN;
		BonusObjective first = roll(e, s, st, t);
		refresh(s, st, t);
		BonusEngine.act(BonusAction.SNOOZE, st, t + MIN, OBJ_A, new HashSet<>());
		assertNull(st.getCurrent());
		assertNull("cooldown after a snooze", roll(e, s, st, t + 2 * MIN));
		BonusObjective next = roll(e, s, st, t + 30 * MIN);
		assertNotNull(next);
		assertTrue("a different kind next", next.getKind() != first.getKind());
		assertEquals(1, st.getSnoozed());
		assertEquals(0, st.getDismissed());
	}

	@Test
	public void ignoreUntilNextObjectiveLastsForThatObjectiveOnly()
	{
		// Timed: hidden for objective A, back for objective B if still ready, timer untouched.
		BonusSettings s = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		refresh(s, st, 80 * MIN, OBJ_A, new HashSet<>());
		BonusEngine.act(BonusAction.IGNORE_FOR_OBJECTIVE, st, 81 * MIN, OBJ_A, new HashSet<>());
		assertNull(refresh(s, st, 500 * MIN, OBJ_A, new HashSet<>()));
		assertEquals(Long.valueOf(80 * MIN), st.getReadyAt().get("HERB"));
		assertEquals("new main objective: it's back", BonusKind.HERB_RUN, refresh(s, st, 501 * MIN, OBJ_B, new HashSet<>()).getKind());

		// Challenge: that kind is left out for objective A, allowed again for B.
		BonusSettings c = challenges(BonusKind.RAID);
		BonusEngine e = new BonusEngine(new Random(4));
		BonusState cs = new BonusState();
		roll(e, c, cs, 0, OBJ_A, new HashSet<>(), Collections.emptyList());
		refresh(c, cs, 0, OBJ_A, new HashSet<>());
		BonusEngine.act(BonusAction.IGNORE_FOR_OBJECTIVE, cs, MIN, OBJ_A, new HashSet<>());
		assertNull(roll(e, c, cs, 30 * MIN, OBJ_A, new HashSet<>(), Collections.emptyList()));
		assertNotNull(roll(e, c, cs, 31 * MIN, OBJ_B, new HashSet<>(), Collections.emptyList()));
		assertEquals(1, cs.getIgnored());
		assertEquals(0, cs.getDismissed());
		assertEquals(0, cs.getCompleted());
	}

	@Test
	public void ignoreUntilLogoutLastsForThisSessionOnlyAndIsNeverSaved()
	{
		BonusSettings s = timed();
		BonusState st = new BonusState();
		Set<String> session = new HashSet<>();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		refresh(s, st, 80 * MIN, OBJ_A, session);
		BonusEngine.act(BonusAction.IGNORE_FOR_SESSION, st, 81 * MIN, OBJ_A, session);
		assertNull(st.getCurrent());
		assertNull("hidden for the rest of the session, even on a new objective", refresh(s, st, 500 * MIN, OBJ_B, session));
		assertEquals("timer untouched", Long.valueOf(80 * MIN), st.getReadyAt().get("HERB"));
		assertEquals(1, st.getIgnored());
		assertEquals(0, st.getDismissed());
		assertEquals(0, st.getCompleted());

		// Nothing about it is in the save, so a crash or restart can't keep it hidden.
		String json = new Gson().toJson(st);
		assertFalse(json.contains("session"));
		BonusState loaded = new Gson().fromJson(json, BonusState.class);
		// Next login: a fresh session; still ready, so it's back without a new planting.
		assertEquals(BonusKind.HERB_RUN, refresh(s, loaded, 501 * MIN, OBJ_B, new HashSet<>()).getKind());
	}

	@Test
	public void theControllerForgetsSessionIgnoresOnLogoutAndReset()
	{
		BonusController c = new BonusController(null, null, null, "g");
		c.getSessionIgnored().add("HERB");
		c.unload();
		assertTrue(c.getSessionIgnored().isEmpty());
		c.getSessionIgnored().add("RAID");
		c.reset();
		assertTrue(c.getSessionIgnored().isEmpty());
	}

	@Test
	public void noActionWithoutABonusOnShow()
	{
		BonusState st = new BonusState();
		assertFalse(BonusEngine.act(BonusAction.SNOOZE, st, 0, OBJ_A, new HashSet<>()));
		assertEquals(0, st.getSnoozed());
	}

	// ------------------------------------------------------------ random challenges

	@Test
	public void challengesSometimesComeUpAndSometimesDont()
	{
		BonusSettings s = challenges(BonusKind.RAID, BonusKind.SKILL_BURST);
		s.chance = 25;
		BonusEngine e = new BonusEngine(new Random(5));
		int offers = 0;
		int rolls = 400;
		for (int i = 0; i < rolls; i++)
		{
			if (roll(e, s, new BonusState(), 0) != null)
			{
				offers++;
			}
		}
		assertTrue("some objectives bring one: " + offers, offers > 50);
		assertTrue("most don't: " + offers, offers < 150);
	}

	@Test
	public void cooldownOneAtATimeAndNoSameKindTwiceInARow()
	{
		BonusSettings s = challenges(BonusKind.RAID, BonusKind.COMBAT_TASK);
		s.cooldownMinutes = 20;
		BonusEngine e = new BonusEngine(new Random(6));
		BonusState st = new BonusState();
		long t = 1000 * MIN;
		BonusObjective a = roll(e, s, st, t);
		assertNotNull(a);
		assertNull("only one challenge at a time", roll(e, s, st, t + 60 * MIN));
		st.getQueue().clear();
		st.setLastOfferAt(t);
		assertNull("cooldown", roll(e, s, st, t + 10 * MIN));
		BonusObjective b = roll(e, s, st, t + 25 * MIN);
		assertTrue("not the same kind twice in a row", a.getKind() != b.getKind());
	}

	@Test
	public void disabledKindsAreNeverPickedAndChallengesNeverTouchTimedActivities()
	{
		BonusSettings s = challenges(BonusKind.COMBAT_TASK);
		BonusEngine e = new BonusEngine(new Random(7));
		for (int i = 0; i < 50; i++)
		{
			BonusState st = new BonusState();
			assertEquals(BonusKind.COMBAT_TASK, roll(e, s, st, 0).getKind());
		}
		// Challenges off: timed activities still work; timed off: challenges still work.
		BonusSettings t = timed();
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		assertNull("challenges off: no roll", roll(e, t, st, 0));
		assertEquals(BonusKind.HERB_RUN, refresh(t, st, 80 * MIN).getKind());
		BonusSettings c = challenges(BonusKind.RAID);
		BonusState cs = new BonusState();
		BonusEngine.onPlant(cs, RunType.HERB, "Ranarr seed", 0);
		assertNotNull(roll(e, c, cs, 0));
		assertEquals("timed off: the ready herbs aren't offered", BonusKind.RAID, refresh(c, cs, 80 * MIN).getKind());
		assertTrue(cs.getQueue().isEmpty());
	}

	@Test
	public void noEligibleKindMeansNoOfferNotABrokenOne()
	{
		BonusSettings s = challenges(BonusKind.QUEST);
		BonusEngine e = new BonusEngine(new Random(8));
		BonusState st = new BonusState();
		assertNull("no quest qualifies", roll(e, s, st, 0));
		assertEquals("a failed draw doesn't start the cooldown", 0, st.getLastOfferAt());
		assertTrue(st.getQueue().isEmpty());
		// Another kind on: that one is drawn instead.
		s.kinds.add(BonusKind.RAID);
		assertEquals(BonusKind.RAID, roll(e, s, st, MIN).getKind());
	}

	@Test
	public void questChallengesNameARealQuestAndCompleteFromItsState()
	{
		BonusSettings s = challenges(BonusKind.QUEST);
		BonusEngine e = new BonusEngine(new Random(9));
		BonusState st = new BonusState();
		List<QuestEligibility.Quest> quests = Collections.singletonList(
			new QuestEligibility.Quest(146, "Underground Pass", QuestEligibility.State.NOT_STARTED));
		BonusObjective b = roll(e, s, st, 0, OBJ_A, new HashSet<>(), quests);
		assertEquals("Complete Underground Pass", b.getTitle());
		refresh(s, st, 0);
		assertFalse("another quest doesn't count", BonusEngine.onQuestFinished(st, 17));
		assertTrue(BonusEngine.onQuestFinished(st, 146));
		assertEquals(1, BonusEngine.complete(st, XP).size());
	}

	@Test
	public void xpBurstsCountFromWhenTheyAreShown()
	{
		BonusSettings s = challenges(BonusKind.SKILL_BURST);
		s.timed = true;
		s.kinds.add(BonusKind.HERB_RUN);
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		xp.put(Skill.MINING, 100_000);
		BonusEngine e = new BonusEngine(new Random(10));
		BonusState st = new BonusState();
		BonusEngine.onPlant(st, RunType.HERB, "Ranarr seed", 0);
		BonusEngine.refresh(s, st, xp, 80 * MIN, OBJ_A, new HashSet<>());
		e.rollChallenge(BonusTrigger.MIDWAY, s, st, xp, Arrays.asList(Skill.MINING), Collections::emptyList, 81 * MIN, OBJ_A, new HashSet<>());
		xp.put(Skill.MINING, 130_000);
		BonusEngine.act(BonusAction.SNOOZE, st, 82 * MIN, OBJ_A, new HashSet<>());
		BonusObjective burst = BonusEngine.refresh(s, st, xp, 83 * MIN, OBJ_A, new HashSet<>());
		assertEquals(BonusKind.SKILL_BURST, burst.getKind());
		assertFalse("XP gained while it waited doesn't count", burst.isComplete(xp));
		xp.put(Skill.MINING, 140_000);
		assertTrue(burst.isComplete(xp));
	}

	@Test
	public void raidAndCombatTaskMessagesFinishTheirBonusOnly()
	{
		BonusState st = new BonusState();
		st.setCurrent(BonusObjective.once(BonusKind.RAID, BonusTrigger.BETWEEN, 0));
		assertFalse(BonusEngine.onGameMessage(st, "Congratulations, you've completed a hard combat task: Perfect Zulrah."));
		assertTrue(BonusEngine.onGameMessage(st, "Your completed Tombs of Amascut: Expert Mode count is: 12."));
		st.setCurrent(BonusObjective.once(BonusKind.RAID, BonusTrigger.BETWEEN, 0));
		assertFalse("boss kill counts aren't raids", BonusEngine.onGameMessage(new BonusState(), "Your Zulrah kill count is: 5."));
		st.setCurrent(BonusObjective.once(BonusKind.COMBAT_TASK, BonusTrigger.BETWEEN, 0));
		assertFalse(BonusEngine.onGameMessage(st, "Your completed Theatre of Blood count is: 3."));
		assertTrue(BonusEngine.onGameMessage(st, "Congratulations, you've completed an easy combat task: Noxious Foe."));
	}

	@Test
	public void birdhouseCountsWhenASpaceBecomesSeeded()
	{
		BonusController c = new BonusController(null, null, null, "g");
		assertFalse("first value is the baseline", c.onBirdhouseVarp(1626, 4));
		assertTrue("built (4) -> seeded (6)", c.onBirdhouseVarp(1626, 6));
		assertFalse("still seeded", c.onBirdhouseVarp(1626, 6));
		assertFalse("emptied", c.onBirdhouseVarp(1626, 0));
		assertFalse("rebuilt", c.onBirdhouseVarp(1626, 4));
		assertFalse("seeded again within the same run: once per spot", c.onBirdhouseVarp(1626, 6));
		assertFalse("empty -> seeded without building doesn't count", c.onBirdhouseVarp(1627, 0) || c.onBirdhouseVarp(1627, 3));

		BonusState st = new BonusState();
		BonusObjective six = BonusObjective.farmAndBirdhouse(BonusTrigger.READY, 10, 6, 0);
		st.setCurrent(six);
		st.getPatchesKnown().put(RunType.BIRDHOUSE.name(), 6);
		st.migrate();
		assertEquals("Herb + birdhouse run: plant 10 herb patches and set 4 birdhouses", six.getTitle());
		assertEquals(Integer.valueOf(4), st.getPatchesKnown().get(RunType.BIRDHOUSE.name()));
		assertFalse(BonusController.isBirdhouseVarp(1630));
	}

	// ------------------------------------------------------------ quests

	private static QuestEligibility.Player player(int level, int qp, int combat)
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Skill k : Skill.values())
		{
			levels.put(k, level);
		}
		return new QuestEligibility.Player(levels, qp, combat);
	}

	@Test
	public void questEligibilityFollowsStatesLevelsAndPrerequisites()
	{
		QuestEligibility.Quest cook = new QuestEligibility.Quest(17, "Cook's Assistant", QuestEligibility.State.FINISHED);
		QuestEligibility.Quest biohazard = new QuestEligibility.Quest(9, "Biohazard", QuestEligibility.State.NOT_STARTED);
		QuestEligibility.Quest plague = new QuestEligibility.Quest(100, "Plague City", QuestEligibility.State.NOT_STARTED);
		biohazard.prerequisites.add(100);
		QuestEligibility.Quest pass = new QuestEligibility.Quest(146, "Underground Pass", QuestEligibility.State.IN_PROGRESS);
		pass.skills.put(Skill.RANGED, 25);
		QuestEligibility.Quest mystery = new QuestEligibility.Quest(200, "Unknown prerequisite", QuestEligibility.State.NOT_STARTED);
		mystery.prerequisites.add(9999);
		QuestEligibility.Quest unread = new QuestEligibility.Quest(201, "Couldn't be read", QuestEligibility.State.NOT_STARTED);
		unread.known = false;
		QuestEligibility.Quest heroes = new QuestEligibility.Quest(72, "Heroes' Quest", QuestEligibility.State.NOT_STARTED);
		heroes.questPoints = 55;
		QuestEligibility.Quest combat = new QuestEligibility.Quest(300, "Needs combat", QuestEligibility.State.NOT_STARTED);
		combat.combat = 85;
		QuestEligibility.Quest noState = new QuestEligibility.Quest(301, "State unknown", null);
		List<QuestEligibility.Quest> all = Arrays.asList(cook, biohazard, plague, pass, mystery, unread, heroes, combat, noState);

		List<String> names = new ArrayList<>();
		for (QuestEligibility.Quest q : QuestEligibility.eligible(all, player(20, 30, 50)))
		{
			names.add(q.name);
		}
		assertEquals("only Plague City qualifies", Collections.singletonList("Plague City"), names);

		plague.state = QuestEligibility.State.FINISHED;
		names.clear();
		for (QuestEligibility.Quest q : QuestEligibility.eligible(all, player(25, 60, 90)))
		{
			names.add(q.name);
		}
		assertEquals(Arrays.asList("Biohazard", "Underground Pass", "Heroes' Quest", "Needs combat"), names);
	}

	@Test
	public void noEligibleQuestsGivesAnEmptyList()
	{
		QuestEligibility.Quest done = new QuestEligibility.Quest(17, "Cook's Assistant", QuestEligibility.State.FINISHED);
		assertTrue(QuestEligibility.eligible(Collections.singletonList(done), player(99, 300, 126)).isEmpty());
		assertTrue(QuestEligibility.eligible(Collections.emptyList(), player(99, 300, 126)).isEmpty());
	}

	// ------------------------------------------------------------ old saves

	@Test
	public void oldSavesKeepTheirStatsTimersAndBonusOnShow()
	{
		String old = "{\"current\":{\"kind\":\"HERB_RUN\",\"trigger\":\"READY\",\"title\":\"Herb run: plant 5 patches\","
			+ "\"required\":5,\"done\":2,\"offeredAt\":100},"
			+ "\"readyAt\":{\"TREE\":5000},\"plantedAt\":{\"TREE\":100},\"readyOffered\":[\"HERB\"],"
			+ "\"midwayFor\":7,\"completed\":4,\"dismissed\":2,\"completedByKind\":{\"HERB_RUN\":3,\"SKILL_BURST\":1},\"lastOfferAt\":50}";
		BonusState st = new Gson().fromJson(old, BonusState.class);
		st.migrate();
		assertNotNull(st.getCurrent().getId());
		assertEquals(2, st.getCurrent().getDone());
		assertEquals(4, st.getCompleted());
		assertEquals(2, st.getDismissed());
		assertEquals(Integer.valueOf(3), st.getCompletedByKind().get("HERB_RUN"));
		assertEquals(Long.valueOf(5000L), st.getReadyAt().get("TREE"));
		assertTrue(st.getQueue().isEmpty());
		assertEquals("unknown cycle falls back to the timer length", 4900L, TimedActivities.cycleMs(st, RunType.TREE));
	}

	@Test
	public void aRunTheClientMissedPartOfCanBeMarkedDone()
	{
		long t = 1_800_000_000_000L;
		BonusSettings set = new BonusSettings();
		set.timed = true;
		set.kinds = java.util.EnumSet.of(BonusKind.HERB_RUN, BonusKind.BIRDHOUSE_RUN, BonusKind.FARM_AND_BIRDHOUSE);
		BonusState state = new BonusState();
		Map<Skill, Integer> none = new java.util.EnumMap<>(Skill.class);
		state.getPatchesKnown().put("HERB", 10);
		state.getPatchesKnown().put("BIRDHOUSE", 4);
		state.getReadyAt().put("HERB", t);
		state.getReadyAt().put("BIRDHOUSE", t);
		BonusEngine.refresh(set, state, none, t, 1, new java.util.HashSet<>());
		BonusObjective run = state.getCurrent();
		run.ensureId();
		BonusEngine.onPlant(state, RunType.HERB, "Ranarr seed", t + 1000, 60_000L);
		long herbs = state.getReadyAt().get("HERB");
		assertTrue(BonusEngine.markDone(state, run.getId(), RunType.HERB, t + 600_000L, -1));
		assertEquals("the timer runs from the planting it saw", herbs, (long) state.getReadyAt().get("HERB"));
		assertTrue("the birdhouses are still to do", BonusEngine.complete(state, none, t + 600_000L).isEmpty());
		assertTrue(BonusEngine.markDone(state, run.getId(), RunType.BIRDHOUSE, t + 700_000L, -1));
		assertTrue("no birdhouse was seen: its timer starts now", state.getReadyAt().get("BIRDHOUSE") > t + 700_000L);
		assertEquals(1, BonusEngine.complete(state, none, t + 700_000L).size());
		assertFalse("not open any more", BonusEngine.markDone(state, run.getId(), RunType.HERB, t, -1));
	}
}
