package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.randommaxing.clog.LogCategory;
import com.randommaxing.clog.LogCounts;
import com.randommaxing.clog.LogEngine;
import com.randommaxing.clog.SkillClogScope;
import com.randommaxing.clog.LogEntry;
import com.randommaxing.clog.LogMode;
import com.randommaxing.clog.LogObjective;
import com.randommaxing.clog.LogObjectiveType;
import com.randommaxing.clog.LogPage;
import com.randommaxing.clog.LogSettings;
import com.randommaxing.clog.LogState;
import com.randommaxing.clog.LogStructure;
import com.randommaxing.clog.LogTracker;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.Test;

public class CollectionLogTest
{
	/** A miniature log with the real page shapes: a pet on two pages, a skilling boss, a skilling Other page. */
	private static LogStructure structure()
	{
		Map<Integer, String> names = new HashMap<>();
		String[] n = {"", "Vorkath's head", "Draconic visage", "Vorki", "Tanzanite fang", "Magic fang", "Phoenix", "Tome of fire",
			"Olmlet", "Twisted bow", "Fox whistle", "Lumberjack hat", "Mole slippers", "Sturdy beehive parts"};
		for (int i = 1; i < n.length; i++)
		{
			names.put(i, n[i]);
		}
		return new LogStructure(Arrays.asList(
			new LogPage("Vorkath", LogCategory.BOSSES, Arrays.asList(1, 2, 3)),
			new LogPage("Zulrah", LogCategory.BOSSES, Arrays.asList(4, 5)),
			new LogPage("Wintertodt", LogCategory.BOSSES, Arrays.asList(6, 7)),
			new LogPage("Chambers of Xeric", LogCategory.RAIDS, Arrays.asList(8, 9)),
			new LogPage("Beginner Treasure Trails", LogCategory.CLUES, Arrays.asList(12)),
			new LogPage("All Pets", LogCategory.OTHER, Arrays.asList(3, 6, 8, 10)),
			new LogPage("Forestry", LogCategory.OTHER, Arrays.asList(10, 11, 13))), names);
	}

	private static LogCounts counts(int total, int... perTab)
	{
		int[] max = {6, 2, 1, 1, 4};
		return new LogCounts(total, 13, perTab, max);
	}

	private static LogState state(int total, int... perTab)
	{
		LogState st = new LogState();
		LogTracker.updateCounts(st, counts(total, perTab));
		return st;
	}

	private static Map<Integer, Integer> page(int... idQty)
	{
		Map<Integer, Integer> m = new LinkedHashMap<>();
		for (int i = 0; i < idQty.length; i += 2)
		{
			m.put(idQty[i], idQty[i + 1]);
		}
		return m;
	}

	// ============================================================ structure

	@Test
	public void structureCountsUniqueItemsAndMapsNames()
	{
		LogStructure s = structure();
		assertEquals("pets on two pages count once", 13, s.uniqueItems());
		assertEquals(2, s.pagesOf(3).size());
		assertEquals(Arrays.asList(1), s.idsNamed("VORKATH'S HEAD"));
		assertTrue(s.page("wintertodt").isSkilling());
		assertTrue(s.page("Forestry").isSkilling());
		assertFalse(s.page("Vorkath").isSkilling());
		assertEquals(new HashSet<>(Arrays.asList(6, 7, 10, 11, 13)), s.skillingItems());
	}

	// ============================================================ tracking

	@Test
	public void chatAndPopupTextParse()
	{
		assertEquals("Vorkath's head", LogTracker.nameFromChat("New item added to your collection log: Vorkath's head"));
		assertNull(LogTracker.nameFromChat("You have a funny feeling like you're being followed."));
		assertEquals("Olmlet", LogTracker.nameFromPopup("Collection log", "New item:Olmlet"));
		assertNull(LogTracker.nameFromPopup("Combat Task Completed!", "New item:Olmlet"));
	}

	@Test
	public void newEntryIsConfirmedOnceEvenIfChatAndPopupBothFire()
	{
		LogStructure s = structure();
		LogState st = state(0, 0, 0, 0, 0, 0);
		LogEntry e = LogTracker.confirmNew(st, s, "Vorkath's head", 1000);
		assertNotNull(e);
		assertEquals("Vorkath", e.getPage());
		assertEquals(LogEntry.NEW, e.getSource());
		assertNull("popup after chat adds nothing", LogTracker.confirmNew(st, s, "Vorkath's head", 1001));
		assertNull("not a log item", LogTracker.confirmNew(st, s, "Bones", 1002));
		assertEquals(Long.valueOf(1000), st.getObtained().get(1));
		assertEquals(1, st.getRecent().size());
	}

	@Test
	public void pickingUpAnItemOnlyMarksItUnverified()
	{
		LogStructure s = structure();
		LogState st = state(0, 0, 0, 0, 0, 0);
		List<LogEntry> seen = LogTracker.noteSeen(st, s, Arrays.asList(4, 999), 50);
		assertEquals(1, seen.size());
		assertFalse("never confirmed by pickup", st.has(4));
		assertEquals(LogEntry.SEEN, st.getSeen().get(0).getSource());
		assertTrue("not noted twice", LogTracker.noteSeen(st, s, Arrays.asList(4), 60).isEmpty());
		LogTracker.confirmNew(st, s, "Tanzanite fang", 70);
		assertTrue("confirmation clears it", st.getSeen().isEmpty());
	}

	@Test
	public void firstSyncRecordsExistingEntriesAndLaterSyncsFindNewOnes()
	{
		LogStructure s = structure();
		LogState st = state(5, 3, 0, 0, 0, 2);
		LogTracker.SyncResult r = LogTracker.applySync(st, s, page(1, 1, 2, 0, 3, 1), st.getCounts(), 100);
		assertEquals("existing entries have no date", 2, r.existingAdded);
		assertTrue(r.newEntries.isEmpty());
		assertEquals(1, r.pagesSynced);
		assertEquals(Long.valueOf(0), st.getObtained().get(1));
		assertTrue(st.getRecent().isEmpty());

		// The page was known, so an item appearing on it later is genuinely new.
		LogTracker.SyncResult r2 = LogTracker.applySync(st, s, page(1, 1, 2, 1, 3, 1), st.getCounts(), 200);
		assertEquals(1, r2.newEntries.size());
		assertEquals(LogEntry.SYNC_NEW, r2.newEntries.get(0).getSource());
		assertEquals(Long.valueOf(200), st.getObtained().get(2));
	}

	@Test
	public void syncNeverRemovesEntriesAndRejectsAnotherPlayersLog()
	{
		LogStructure s = structure();
		LogState st = state(2, 2, 0, 0, 0, 0);
		LogTracker.applySync(st, s, page(1, 1, 2, 1, 3, 0), st.getCounts(), 100);
		LogTracker.applySync(st, s, page(1, 0, 2, 0, 3, 0), st.getCounts(), 110);
		assertTrue("log entries can't be lost", st.has(1) && st.has(2));
		// 5 obtained shown but the game says this account has 2: not this account's log.
		LogTracker.SyncResult r = LogTracker.applySync(st, s, page(4, 1, 5, 1, 8, 1), st.getCounts(), 120);
		assertTrue(r.rejected);
		assertFalse(st.has(4));
	}

	@Test
	public void aFewVariantIdsOverTheTotalAreStillAccepted()
	{
		Map<Integer, String> names = new HashMap<>();
		List<Integer> ids = new ArrayList<>();
		for (int i = 1; i <= 110; i++)
		{
			ids.add(i);
			names.put(i, "Item " + i);
		}
		LogStructure s = new LogStructure(Arrays.asList(new LogPage("Big", LogCategory.OTHER, ids)), names);
		LogState st = state(100, 0, 0, 0, 0, 100);
		Map<Integer, Integer> owned = new LinkedHashMap<>();
		for (int i = 1; i <= 102; i++)
		{
			owned.put(i, 1);
		}
		assertFalse("2 over a total of 100 is variant ids, not another log", LogTracker.applySync(st, s, owned, st.getCounts(), 1).rejected);
		Map<Integer, Integer> many = new LinkedHashMap<>();
		for (int i = 103; i <= 110; i++)
		{
			many.put(i, 1);
		}
		assertTrue("10 over is too many", LogTracker.applySync(st, s, many, st.getCounts(), 2).rejected);
	}

	@Test
	public void journeyStartsAtFirstRealCounts()
	{
		LogState st = new LogState();
		LogTracker.updateCounts(st, new LogCounts());
		assertEquals("zero counts before the game sends them are ignored", -1, st.getJourneyStartCount());
		LogTracker.updateCounts(st, counts(612, 1, 1, 1, 1, 1));
		LogTracker.updateCounts(st, counts(615, 1, 1, 1, 1, 1));
		assertEquals(612, st.getJourneyStartCount());
		assertEquals(3, st.getNewThisJourney());
	}

	// ============================================================ objectives

	@Test
	public void countBasedObjectivesUseTheGamesCounts()
	{
		LogStructure s = structure();
		LogState st = state(5, 3, 0, 0, 0, 2);
		LogSettings set = LogSettings.defaults();
		set.types = EnumSet.of(LogObjectiveType.NEW_MULTI);
		set.multiCounts = Arrays.asList(3);
		LogObjective o = new LogEngine(new Random(1)).generate(set, s, st, 10);
		assertEquals("Obtain 3 new Collection Log entries", o.getTitle());
		st.setCurrent(o);
		LogTracker.updateCounts(st, counts(7, 4, 1, 0, 0, 2));
		assertEquals(2, LogEngine.progress(o, s, st).have);
		assertFalse(LogEngine.progress(o, s, st).isComplete());
		LogTracker.updateCounts(st, counts(8, 4, 1, 1, 0, 2));
		assertTrue(LogEngine.progress(o, s, st).isComplete());

		set.types = EnumSet.of(LogObjectiveType.NEW_IN_CATEGORY);
		set.categories = EnumSet.of(LogCategory.BOSSES);
		LogObjective boss = new LogEngine(new Random(1)).generate(set, s, st, 20);
		assertEquals("Obtain a new boss unique", boss.getTitle());
		assertFalse(LogEngine.progress(boss, s, st).isComplete());
		LogTracker.updateCounts(st, counts(9, 5, 1, 1, 0, 2));
		assertTrue(LogEngine.progress(boss, s, st).isComplete());
	}

	@Test
	public void itemLevelObjectivesOnlyCountItemsConfirmedAfterTheyBegan()
	{
		LogStructure s = structure();
		LogState st = state(2, 2, 0, 0, 0, 0);
		LogTracker.applySync(st, s, page(1, 1, 2, 0, 3, 0), st.getCounts(), 100);
		LogSettings set = LogSettings.defaults();
		set.types = EnumSet.of(LogObjectiveType.NEW_FROM_PAGE);
		LogObjective o = new LogEngine(new Random(1)).generate(set, s, st, 500);
		assertEquals("only the synced, incomplete page qualifies", "Vorkath", o.getPage());
		// An existing entry found by syncing another page doesn't count.
		LogTracker.applySync(st, s, page(6, 1, 7, 0), st.getCounts(), 600);
		assertEquals(0, LogEngine.progress(o, s, st).have);
		LogTracker.confirmNew(st, s, "Draconic visage", 700);
		assertTrue(LogEngine.progress(o, s, st).isComplete());
		assertEquals(Arrays.asList("Draconic visage"), LogEngine.creditedItems(o, s, st));
	}

	@Test
	public void skillingObjectiveSpansSkillingPagesAcrossTabs()
	{
		LogStructure s = structure();
		LogState st = state(0, 0, 0, 0, 0, 0);
		LogSettings set = LogSettings.defaults();
		set.types = EnumSet.of(LogObjectiveType.NEW_SKILLING);
		LogObjective o = new LogEngine(new Random(1)).generate(set, s, st, 10);
		assertNotNull(o);
		LogTracker.confirmNew(st, s, "Vorkath's head", 20);
		assertEquals(0, LogEngine.progress(o, s, st).have);
		LogTracker.confirmNew(st, s, "Phoenix", 30);
		assertTrue("Wintertodt is a boss page but a skilling collection", LogEngine.progress(o, s, st).isComplete());
		set.skilling = false;
		assertNull(new LogEngine(new Random(1)).generate(set, s, st, 40));
	}

	@Test
	public void completePageNeedsASyncedPageCloseToDone()
	{
		LogStructure s = structure();
		LogState st = state(2, 2, 0, 0, 0, 0);
		LogSettings set = LogSettings.defaults();
		set.types = EnumSet.of(LogObjectiveType.COMPLETE_PAGE);
		set.completePageMaxMissing = 1;
		assertNull("unsynced pages could already be complete", new LogEngine(new Random(1)).generate(set, s, st, 1));
		LogTracker.applySync(st, s, page(1, 1, 2, 1, 3, 0), st.getCounts(), 5);
		LogObjective o = new LogEngine(new Random(1)).generate(set, s, st, 10);
		assertEquals("Complete the Vorkath collection", o.getTitle());
		assertEquals(2, LogEngine.progress(o, s, st).have);
		LogTracker.confirmNew(st, s, "Vorki", 20);
		assertTrue(LogEngine.progress(o, s, st).isComplete());
	}

	@Test
	public void filtersAndCompletedCollectionsAreRespected()
	{
		LogStructure s = structure();
		// Bosses tab complete in the game's counts: no boss category objectives.
		LogState st = state(6, 6, 0, 0, 0, 0);
		LogSettings set = LogSettings.defaults();
		set.types = EnumSet.of(LogObjectiveType.NEW_IN_CATEGORY, LogObjectiveType.COMPLETE_CATEGORY);
		set.categories = EnumSet.of(LogCategory.BOSSES);
		assertNull(new LogEngine(new Random(1)).generate(set, s, st, 1));
		set.categories = EnumSet.of(LogCategory.BOSSES, LogCategory.RAIDS);
		for (int i = 0; i < 50; i++)
		{
			assertEquals("RAIDS", new LogEngine(new Random(i)).generate(set, s, st, 1).getCategory());
		}

		// Excluded pages are never targeted.
		LogState st2 = state(0, 0, 0, 0, 0, 0);
		LogTracker.applySync(st2, s, page(1, 0, 2, 0, 3, 0, 4, 0, 5, 0), st2.getCounts(), 1);
		LogSettings ps = LogSettings.defaults();
		ps.types = EnumSet.of(LogObjectiveType.NEW_FROM_PAGE);
		ps.excludedPages = LogSettings.parsePages("Vorkath");
		for (int i = 0; i < 50; i++)
		{
			assertEquals("Zulrah", new LogEngine(new Random(i)).generate(ps, s, st2, 1).getPage());
		}
		// Complete log: nothing to do.
		LogState full = state(13, 6, 2, 1, 1, 4);
		LogTracker.updateCounts(full, new LogCounts(13, 13, new int[]{6, 2, 1, 1, 4}, new int[]{6, 2, 1, 1, 4}));
		LogSettings all = LogSettings.defaults();
		all.types = EnumSet.allOf(LogObjectiveType.class);
		assertNull(new LogEngine(new Random(1)).generate(all, s, full, 1));
		// Not before the game has sent counts.
		assertNull(new LogEngine(new Random(1)).generate(all, s, new LogState(), 1));
	}

	@Test
	public void everyEnabledTypeCanBeGenerated()
	{
		LogStructure s = structure();
		LogState st = state(2, 1, 0, 0, 0, 1);
		LogTracker.applySync(st, s, page(1, 1, 2, 0, 3, 0, 10, 1, 11, 0, 13, 0), st.getCounts(), 1);
		LogSettings set = LogSettings.defaults();
		set.types = EnumSet.complementOf(EnumSet.of(LogObjectiveType.SKILL_CLOG));
		Set<LogObjectiveType> seen = EnumSet.noneOf(LogObjectiveType.class);
		LogEngine engine = new LogEngine(new Random(3));
		for (int i = 0; i < 500; i++)
		{
			seen.add(engine.generate(set, s, st, 1).getType());
		}
		assertEquals(set.types, seen);
	}

	@Test
	public void completingRecordsHistoryAndChallengeLink()
	{
		LogStructure s = structure();
		LogState st = state(5, 3, 0, 0, 0, 2);
		LogObjective o = new LogObjective(LogObjectiveType.NEW_ANY, "Obtain a new Collection Log entry", null, null, 1, 5, 100);
		o.setLinkedTo(4242);
		st.setCurrent(o);
		LogTracker.confirmNew(st, s, "Olmlet", 150);
		LogTracker.updateCounts(st, counts(6, 3, 1, 0, 0, 2));
		assertTrue(LogEngine.progress(o, s, st).isComplete());
		LogEngine.complete(st, s, LogMode.CHALLENGE, 200);
		assertNull(st.getCurrent());
		assertEquals(1, st.getCompletedObjectives());
		assertEquals(1, st.getEntriesViaObjectives());
		assertEquals(4242, st.getLinkedDoneFor());
		assertEquals(Arrays.asList("Olmlet"), st.getHistory().get(0).getItems());
		assertEquals("CHALLENGE", st.getHistory().get(0).getMode());
	}

	@Test
	public void stateSurvivesJson()
	{
		LogStructure s = structure();
		LogState st = state(5, 3, 0, 0, 0, 2);
		LogTracker.applySync(st, s, page(1, 1, 2, 0, 3, 0), st.getCounts(), 100);
		LogTracker.confirmNew(st, s, "Olmlet", 150);
		LogTracker.noteSeen(st, s, Arrays.asList(4), 160);
		st.setCurrent(new LogObjective(LogObjectiveType.NEW_FROM_PAGE, "Obtain a new Vorkath entry", "BOSSES", "Vorkath", 1, 0, 170));
		Gson gson = new Gson();
		LogState back = gson.fromJson(gson.toJson(st), LogState.class);
		assertTrue(back.has(1) && back.has(8));
		assertEquals(Long.valueOf(150), back.getObtained().get(8));
		assertTrue(back.getSyncedPages().containsKey("Vorkath"));
		assertEquals(5, back.getCounts().getTotal());
		assertEquals(3, back.getCounts().get(LogCategory.BOSSES));
		assertEquals("Vorkath", back.getCurrent().getPage());
		assertEquals(1, back.getSeen().size());
		assertEquals(0, gson.fromJson("{}", LogState.class).getNewThisJourney());
	}

	@Test
	public void settingsParsing()
	{
		assertEquals(Arrays.asList(3, 5), LogSettings.parseCounts("junk"));
		assertEquals(Arrays.asList(2, 10), LogSettings.parseCounts("10, 2, 1, 2"));
		assertEquals(new HashSet<>(Arrays.asList("corporeal beast", "the inferno")), LogSettings.parsePages(" Corporeal Beast ; The Inferno,"));
	}

	@Test
	public void skillCollectionsListMissingItemsForTheSkill()
	{
		Map<Integer, String> names = new HashMap<>();
		names.put(1, "Phoenix");
		names.put(2, "Tome of fire");
		names.put(3, "Flame gloves");
		names.put(4, "Heron");
		names.put(5, "Rock golem");
		names.put(6, "Graceful hood");
		names.put(7, "Jeweller's chisel");
		names.put(8, "Big shark");
		LogStructure s = new LogStructure(Arrays.asList(
			new LogPage("Wintertodt", LogCategory.BOSSES, Arrays.asList(1, 2)),
			new LogPage("Shades of Mort'ton", LogCategory.MINIGAMES, Arrays.asList(3)),
			new LogPage("Skilling Pets", LogCategory.OTHER, Arrays.asList(4, 5)),
			new LogPage("Prison of R\u00e6un", LogCategory.OTHER, Arrays.asList(6)),
			new LogPage("Miscellaneous", LogCategory.OTHER, Arrays.asList(7, 8))), names);
		LogState st = state(2, 2, 0, 0, 0, 0);
		LogTracker.applySync(st, s, page(1, 1, 2, 0), st.getCounts(), 1);

		List<com.randommaxing.clog.SkillCollections.Group> fm = com.randommaxing.clog.SkillCollections.forSkill("FIREMAKING", s, st);
		assertEquals(2, fm.size());
		assertEquals("Wintertodt", fm.get(0).title);
		assertTrue(fm.get(0).synced);
		assertEquals(Arrays.asList(2), fm.get(0).missing(st));
		assertFalse("Shades not synced yet", fm.get(1).synced);

		List<com.randommaxing.clog.SkillCollections.Group> fish = com.randommaxing.clog.SkillCollections.forSkill("FISHING", s, st);
		assertEquals("Skilling Pets", fish.get(fish.size() - 2).title);
		assertEquals("only the Heron from Skilling Pets", Arrays.asList(4), fish.get(fish.size() - 2).items);
		assertEquals("Miscellaneous", fish.get(fish.size() - 1).title);
		assertEquals(Arrays.asList(8), fish.get(fish.size() - 1).items);
		List<com.randommaxing.clog.SkillCollections.Group> crafting = com.randommaxing.clog.SkillCollections.forSkill("CRAFTING", s, st);
		assertEquals(1, crafting.size());
		assertEquals("Jeweller's chisel listed for Crafting", Arrays.asList(7), crafting.get(0).items);
		assertEquals("special character page matched", "Prison of R\u00e6un",
			com.randommaxing.clog.SkillCollections.forSkill("AGILITY", s, st).get(0).title);
		assertTrue("combat skills have none", com.randommaxing.clog.SkillCollections.forSkill("ATTACK", s, st).isEmpty());
	}

	@Test
	public void completedPageFlagsCountAllItemsWithoutSyncing()
	{
		LogStructure s = structure();
		LogState st = state(5, 3, 0, 0, 0, 2);
		int added = LogTracker.applyCompletedPages(st, s, new HashSet<>(Arrays.asList("Vorkath", "Forestry")), 10);
		assertEquals(6, added);
		assertTrue(st.has(1) && st.has(2) && st.has(3) && st.has(13));
		assertEquals("existing entries, not new", Long.valueOf(0), st.getObtained().get(1));
		assertTrue(LogTracker.isSynced(st, s.page("Vorkath")));
		assertTrue(st.isFlagsRead());
		assertEquals("applying again adds nothing", 0, LogTracker.applyCompletedPages(st, s, new HashSet<>(Arrays.asList("Vorkath")), 20));

		// With flags read, unflagged pages are known to be unfinished: page objectives work unsynced, never on finished pages.
		LogSettings set = LogSettings.defaults();
		set.types = EnumSet.of(LogObjectiveType.NEW_FROM_PAGE);
		set.categories = EnumSet.of(LogCategory.BOSSES);
		set.skilling = false;
		for (int i = 0; i < 40; i++)
		{
			assertEquals("Zulrah", new LogEngine(new Random(i)).generate(set, s, st, 30).getPage());
		}
	}

	@Test
	public void everyPageFlagPointsAtADifferentPage()
	{
		Map<Integer, String> flags = com.randommaxing.clog.PageFlags.all();
		assertEquals(126, flags.size());
		assertEquals("one flag per page", 126, new HashSet<>(flags.values()).size());
		assertEquals("Giants' Foundry", flags.get(13957));
		assertEquals("Elder Chaos Druids", flags.get(12024));
		assertEquals("Colossal Wyrm Agility", flags.get(11414));
		Set<String> done = com.randommaxing.clog.PageFlags.completed(id -> id == 11414 ? 1 : 0);
		assertEquals(Collections.singleton("Colossal Wyrm Agility"), done);
	}

	@Test
	public void recordingAsManyItemsAsTheGameCountsMeansEveryPageIsKnown()
	{
		LogStructure s = structure();
		LogState st = state(2, 2, 0, 0, 0, 0);
		assertFalse(LogTracker.isSynced(st, s.page("Zulrah")));
		st.getObtained().put(1, 0L);
		assertFalse("one of two recorded", LogTracker.isSynced(st, s.page("Zulrah")));
		st.getObtained().put(3, 0L);
		assertTrue("search showed everything owned", LogTracker.isSynced(st, s.page("Zulrah")));
		assertTrue(LogTracker.knowsWholeLog(st));
	}

	@Test
	public void aSearchListingTheGameTotalKnowsTheWholeLogEvenWithAnUnknownId()
	{
		LogStructure s = structure();
		LogState st = state(2, 2, 0, 0, 0, 0);
		// The search lists two owned items, but one id (999) isn't in our structure.
		LogTracker.applySync(st, s, page(1, 1, 999, 1), st.getCounts(), 1);
		assertEquals(1, st.getObtained().size());
		assertTrue(LogTracker.knowsWholeLog(st));
		assertTrue(LogTracker.isSynced(st, s.page("Zulrah")));

		LogState small = state(5, 5, 0, 0, 0, 0);
		LogTracker.applySync(small, s, page(1, 1), small.getCounts(), 1);
		assertFalse("one page's worth isn't the whole log", LogTracker.knowsWholeLog(small));
	}

	@Test
	public void skillClogObjectiveNeedsOneNewItemFromThatSkillsActivity()
	{
		Map<Integer, String> names = new HashMap<>();
		names.put(1, "Phoenix");
		names.put(2, "Tome of fire");
		names.put(7, "Jeweller's chisel");
		names.put(8, "Big shark");
		LogStructure s = new LogStructure(Arrays.asList(
			new LogPage("Wintertodt", LogCategory.MINIGAMES, Arrays.asList(1, 2)),
			new LogPage("Miscellaneous", LogCategory.OTHER, Arrays.asList(7, 8))), names);
		LogState st = state(10, 0, 0, 0, 0, 0);
		LogTracker.applySync(st, s, page(1, 1, 2, 0), st.getCounts(), 1);
		LogTracker.applySync(st, s, page(7, 0, 8, 0), st.getCounts(), 1);

		LogObjective craft = new LogEngine(new Random(1)).skillClog("CRAFTING", "Crafting", s, st, 100);
		assertEquals("Obtain a new Miscellaneous clog (Crafting)", craft.getTitle());
		assertEquals(LogObjectiveType.SKILL_CLOG, craft.getType());
		// A different item on the same shared page doesn't count; the chisel does.
		st.getObtained().put(8, 200L);
		assertFalse(LogEngine.progress(craft, s, st).isComplete());
		st.getObtained().put(7, 300L);
		assertTrue(LogEngine.progress(craft, s, st).isComplete());

		LogObjective fm = new LogEngine(new Random(1)).skillClog("FIREMAKING", "Firemaking", s, st, 400);
		assertEquals("only the missing Tome of fire is left", "Obtain a new Wintertodt clog (Firemaking)", fm.getTitle());
		st.getObtained().put(2, 500L);
		assertNull("nothing missing for Firemaking any more", new LogEngine(new Random(1)).skillClog("FIREMAKING", "Firemaking", s, st, 600));
		assertNull("no activities mapped", new LogEngine(new Random(1)).skillClog("ATTACK", "Attack", s, st, 600));
	}

	@Test
	public void petsAreOnlyRequiredWhenTurnedOn()
	{
		Map<Integer, String> names = new HashMap<>();
		names.put(1, "Phoenix");
		names.put(2, "Tome of fire");
		LogStructure s = new LogStructure(Arrays.asList(
			new LogPage("Wintertodt", LogCategory.MINIGAMES, Arrays.asList(1, 2)),
			new LogPage("All Pets", LogCategory.OTHER, Arrays.asList(1))), names);
		LogState st = state(10, 0, 0, 0, 0, 0);
		LogTracker.applySync(st, s, page(1, 0, 2, 0), st.getCounts(), 1);

		LogObjective off = new LogEngine(new Random(1)).skillClog("FIREMAKING", "Firemaking", s, st, false, 100);
		assertEquals("Obtain a new Wintertodt clog (Firemaking)", off.getTitle());
		assertEquals("the pet still counts if you get it", Arrays.asList(1, 2), off.getItems());
		st.getObtained().put(1, 150L);
		assertTrue("a pet completes it", LogEngine.progress(off, s, st).isComplete());
		st.getObtained().remove(1);
		st.getObtained().put(2, 200L);
		assertNull("only the pet is left", new LogEngine(new Random(1)).skillClog("FIREMAKING", "Firemaking", s, st, false, 300));
		assertEquals("Obtain a new Wintertodt clog (Firemaking)",
			new LogEngine(new Random(1)).skillClog("FIREMAKING", "Firemaking", s, st, true, 300).getTitle());
	}

	@Test
	public void skillWideClogAcceptsAnyMissingItemOfTheSkill()
	{
		Map<Integer, String> names = new HashMap<>();
		names.put(1, "Phoenix");
		names.put(2, "Tome of fire");
		names.put(3, "Warm gloves");
		LogStructure s = new LogStructure(Arrays.asList(
			new LogPage("Wintertodt", LogCategory.MINIGAMES, Arrays.asList(1, 2, 3)),
			new LogPage("All Pets", LogCategory.OTHER, Arrays.asList(1))), names);
		LogState st = state(10, 0, 0, 0, 0, 0);
		LogTracker.applySync(st, s, page(1, 0, 2, 0, 3, 0), st.getCounts(), 1);

		LogObjective o = new LogEngine(new Random(1)).skillClog("FIREMAKING", "Firemaking", s, st, false,
			SkillClogScope.ANY_IN_SKILL, 100);
		assertEquals("Obtain any new Firemaking clog", o.getTitle());
		assertEquals("pets count but aren't required", Arrays.asList(1, 2, 3), o.getItems());
		st.getObtained().put(3, 200L);
		assertTrue(LogEngine.progress(o, s, st).isComplete());
	}

	@Test
	public void pickingClogsToHuntNarrowsTheGoal()
	{
		java.util.Map<Integer, String> names = new java.util.HashMap<>();
		names.put(1, "Colossal blade");
		names.put(2, "Smiths tunic");
		names.put(3, "Smiths trousers");
		com.randommaxing.clog.LogStructure structure = new com.randommaxing.clog.LogStructure(new java.util.ArrayList<>(), names);
		com.randommaxing.clog.LogState state = new com.randommaxing.clog.LogState();
		com.randommaxing.clog.LogObjective o = new com.randommaxing.clog.LogObjective(
			com.randommaxing.clog.LogObjectiveType.SKILL_CLOG, "Obtain any new Smithing clog", null, null, 1, 0, 0);
		o.setItems(java.util.Arrays.asList(1, 2, 3));
		o.setSkill("SMITHING");

		assertTrue(com.randommaxing.clog.LogEngine.toggleHunt(o, 1, structure, state, "Smithing"));
		assertEquals("Obtain Colossal blade (Smithing)", o.getTitle());
		assertEquals(java.util.Collections.singleton(1), com.randommaxing.clog.LogEngine.scope(o, structure));

		assertTrue(com.randommaxing.clog.LogEngine.toggleHunt(o, 3, structure, state, "Smithing"));
		assertEquals("Obtain 1 of your 2 picked Smithing clogs", o.getTitle());
		assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(1, 3)), com.randommaxing.clog.LogEngine.scope(o, structure));

		com.randommaxing.clog.LogEngine.toggleHunt(o, 1, structure, state, "Smithing");
		com.randommaxing.clog.LogEngine.toggleHunt(o, 3, structure, state, "Smithing");
		assertFalse(o.isHunting());
		assertEquals("dropping the last pick restores the normal goal", "Obtain any new Smithing clog", o.getTitle());
		assertEquals(3, com.randommaxing.clog.LogEngine.scope(o, structure).size());

		com.randommaxing.clog.LogObjective other = new com.randommaxing.clog.LogObjective(
			com.randommaxing.clog.LogObjectiveType.NEW_ANY, "x", null, null, 1, 0, 0);
		assertFalse("only skilling clog goals", com.randommaxing.clog.LogEngine.toggleHunt(other, 1, structure, state, "Smithing"));
	}

	@Test
	public void rareItemsAreOptionalLikePets()
	{
		java.util.Map<Integer, String> names = new java.util.HashMap<>();
		names.put(1, "Evil chicken head");
		names.put(2, "Beaver");
		names.put(3, "Golden tench");
		com.randommaxing.clog.LogStructure structure = new com.randommaxing.clog.LogStructure(java.util.Collections.singletonList(
			new LogPage("Miscellaneous", LogCategory.OTHER, Arrays.asList(1, 2, 3))), names);
		assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(1, 3)), com.randommaxing.clog.SkillCollections.rare(structure));
		assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(1, 3)),
			com.randommaxing.clog.SkillCollections.optional(structure, true, false));
		assertTrue("required when turned on", com.randommaxing.clog.SkillCollections.optional(structure, true, true).isEmpty());
	}

	@Test
	public void rightClickMakesAClogOptionalOrRequired()
	{
		java.util.Map<Integer, String> names = new java.util.HashMap<>();
		names.put(1, "Evil chicken head");
		names.put(2, "Beaver");
		names.put(3, "Lumberjack hat");
		com.randommaxing.clog.LogStructure structure = new com.randommaxing.clog.LogStructure(java.util.Collections.singletonList(
			new LogPage("Miscellaneous", LogCategory.OTHER, Arrays.asList(1, 2, 3))), names);
		com.randommaxing.clog.LogState state = new com.randommaxing.clog.LogState();

		com.randommaxing.clog.SkillCollections.setOptional(structure, state, 3, true, false, false);
		assertTrue(com.randommaxing.clog.SkillCollections.optional(structure, state, false, false).contains(3));
		com.randommaxing.clog.SkillCollections.setOptional(structure, state, 1, false, false, false);
		assertFalse("a rare item made required", com.randommaxing.clog.SkillCollections.optional(structure, state, false, false).contains(1));

		com.randommaxing.clog.SkillCollections.setOptional(structure, state, 3, false, false, false);
		com.randommaxing.clog.SkillCollections.setOptional(structure, state, 1, true, false, false);
		assertTrue("back to the defaults leaves no choice saved", state.getMarkedOptional().isEmpty() && state.getMarkedRequired().isEmpty());
	}
}
