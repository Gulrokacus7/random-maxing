package com.randommaxing.loadout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.randommaxing.bonus.BonusAction;
import com.randommaxing.bonus.BonusEngine;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.BonusObjective;
import com.randommaxing.bonus.BonusState;
import com.randommaxing.bonus.BonusTrigger;
import com.randommaxing.bonus.RunType;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import org.junit.Test;

public class LoadoutTest
{
	private static final BonusTrigger T = BonusTrigger.values()[0];
	private final LoadoutState st = new LoadoutState();

	private Loadout add(String name, String... links)
	{
		Loadout l = st.create(name);
		l.getLinks().addAll(Arrays.asList(links));
		return l;
	}

	private static String names(List<Loadout> l)
	{
		return l.stream().map(Loadout::getName).collect(Collectors.joining(","));
	}

	private String shownFor(BonusObjective b)
	{
		return names(LoadoutLinks.forBonus(st, b));
	}

	private static BonusObjective run(BonusKind k)
	{
		return BonusObjective.run(k, T, 5, 1000);
	}

	// ---------------------------------------------------------------- managing

	@Test
	public void loadoutsAreCreatedEditedCopiedAndDeleted()
	{
		Loadout a = add("Farming", LoadoutLinks.skill(Skill.FARMING));
		Loadout b = add("Tree run", LoadoutLinks.skill(Skill.FARMING));
		a.put(952, "Spade", 1);
		a.put(952, "Spade", 3);
		a.put(5341, "Rake", -4);
		assertEquals(2, a.getItems().size());
		assertEquals(3, a.find(952).getQuantity());
		assertEquals(0, a.find(5341).getQuantity());
		assertTrue(a.remove(5341));
		assertFalse(a.remove(5341));

		a.setPreferred(true);
		Loadout copy = st.duplicate(a.getId());
		assertEquals("Farming,Farming copy,Tree run", names(st.getLoadouts()));
		assertNotEquals(a.getId(), copy.getId());
		assertTrue(copy.getLinks().isEmpty());
		assertFalse(copy.isPreferred());
		copy.find(952).setQuantity(9);
		assertEquals("the copy's items are its own", 3, a.find(952).getQuantity());

		assertTrue(st.delete(copy.getId()));
		assertFalse(st.delete(copy.getId()));
		assertNull(st.duplicate("gone"));
		assertEquals("two for one skill", "Farming", names(LoadoutLinks.forSkills(st, Collections.singleton(Skill.FARMING))));
		a.setPreferred(false);
		assertEquals("Farming,Tree run", names(LoadoutLinks.forSkills(st, Collections.singleton(Skill.FARMING))));
		assertEquals(b, st.find(b.getId()));
	}

	@Test
	public void orderChangesAndStopsAtTheEnds()
	{
		Loadout a = add("A");
		add("B");
		Loadout c = add("C");
		assertTrue(st.move(c.getId(), -1));
		assertEquals("A,C,B", names(st.getLoadouts()));
		assertFalse(st.move(a.getId(), -1));
		assertTrue(st.move(a.getId(), 2));
		assertFalse(st.move(a.getId(), 1));
		assertFalse(st.move("gone", 1));
		assertEquals("C,B,A", names(st.getLoadouts()));
	}

	@Test
	public void namesAreKeptShortAndClean()
	{
		assertEquals("Herb run", Loadout.cleanName("  Herb <b>  run ".replace("<b>", "")));
		assertEquals("Loadout", Loadout.cleanName(" "));
		assertEquals("Loadout", Loadout.cleanName(null));
		String longName = String.join("", Collections.nCopies(60, "x"));
		assertEquals(Loadout.MAX_NAME, Loadout.cleanName(longName).length());
		assertTrue(st.duplicate(add(longName).getId()).getName().endsWith(" copy"));
	}

	@Test
	public void anEditedCopyReplacesOnlyItsOriginal()
	{
		Loadout a = add("A");
		Loadout edit = a.copy();
		edit.setName("A2");
		edit.put(1, "x", 1);
		assertTrue(a.getItems().isEmpty());
		assertTrue(st.replace(edit));
		assertEquals("A2", st.find(a.getId()).getName());
		st.delete(a.getId());
		assertFalse("deleted while being edited: it doesn't come back", st.replace(edit));
		assertTrue(st.getLoadouts().isEmpty());
	}

	// ---------------------------------------------------------------- links

	@Test
	public void theMostSpecificLinkWins()
	{
		BonusObjective quest = BonusObjective.quest(42, "Dragon Slayer I", T, 1000);
		assertEquals("", shownFor(quest));
		add("Any quest", LoadoutLinks.bonus(BonusKind.QUEST));
		assertEquals("Any quest", shownFor(quest));
		add("Dragon", LoadoutLinks.forThis(quest));
		assertEquals("Dragon", shownFor(quest));
		assertEquals("Any quest", shownFor(BonusObjective.quest(43, "Other", T, 1000)));
	}

	@Test
	public void aGeneralSkillLoadoutNeverStandsInForARun()
	{
		add("Farming", LoadoutLinks.skill(Skill.FARMING));
		for (BonusKind k : Arrays.asList(BonusKind.HERB_RUN, BonusKind.TREE_RUN, BonusKind.FRUIT_TREE_RUN, BonusKind.HESPORI_RUN))
		{
			assertEquals("", shownFor(run(k)));
		}
		Loadout herbs = add("Herbs", LoadoutLinks.activity(RunType.HERB));
		assertEquals("Herbs", shownFor(run(BonusKind.HERB_RUN)));
		add("My herbs", LoadoutLinks.bonus(BonusKind.HERB_RUN));
		herbs.setPreferred(true);
		assertEquals("the bonus kind comes before the activity", "My herbs", shownFor(run(BonusKind.HERB_RUN)));
		assertEquals("", shownFor(run(BonusKind.TREE_RUN)));
	}

	@Test
	public void aCombinedRunShowsBothUnlessItHasItsOwn()
	{
		BonusObjective both = BonusObjective.farmAndBirdhouse(T, 5, 4, 1000);
		add("Birdhouses", LoadoutLinks.bonus(BonusKind.BIRDHOUSE_RUN));
		add("Herb run", LoadoutLinks.bonus(BonusKind.HERB_RUN));
		assertEquals("Herb run,Birdhouses", shownFor(both));
		add("Combined", LoadoutLinks.bonus(BonusKind.FARM_AND_BIRDHOUSE));
		assertEquals("Combined", shownFor(both));
	}

	@Test
	public void anXpBurstUsesItsSkill()
	{
		Loadout fishing = add("Fishing", LoadoutLinks.skill(Skill.FISHING));
		add("Mining", LoadoutLinks.skill(Skill.MINING));
		BonusObjective burst = BonusObjective.burst(Skill.FISHING, 0, 1000, T, 1000);
		assertEquals("Fishing", shownFor(burst));
		assertEquals(LoadoutLinks.skill(Skill.FISHING), LoadoutLinks.forThis(burst));
		fishing.setDisabled(true);
		assertEquals("", shownFor(burst));
	}

	@Test
	public void everyLinkHasAPlainName()
	{
		for (BonusKind k : LoadoutLinks.offered())
		{
			assertEquals(k == BonusKind.FARM_CONTRACT ? LoadoutLinks.GUILD_BOX : k.getLabel(), LoadoutLinks.describe(LoadoutLinks.bonus(k)));
		}
		assertEquals("Something no longer in the plugin", LoadoutLinks.describe("BONUS:OLD_THING"));
	}

	// ---------------------------------------------------------------- following the bonus

	@Test
	public void theBonusListFollowsTheBonusOnShow()
	{
		add("Herb run", LoadoutLinks.bonus(BonusKind.HERB_RUN));
		add("Raid", LoadoutLinks.bonus(BonusKind.RAID));
		for (BonusAction a : BonusAction.values())
		{
			for (BonusObjective b : Arrays.asList(run(BonusKind.HERB_RUN), BonusObjective.once(BonusKind.RAID, T, 1000)))
			{
				BonusState bonus = new BonusState();
				bonus.migrate();
				assertEquals("", shownFor(bonus.getCurrent()));
				bonus.setCurrent(b);
				bonus.getQueue().add(run(BonusKind.TREE_RUN));
				assertEquals(b.getKind() == BonusKind.RAID ? "Raid" : "Herb run", shownFor(bonus.getCurrent()));
				assertTrue(BonusEngine.act(a, bonus, 5000, 1, new HashSet<>()));
				assertEquals(a + " hides it", "", shownFor(bonus.getCurrent()));
				bonus.setCurrent(b);
				assertFalse("back again", shownFor(bonus.getCurrent()).isEmpty());
			}
		}
		assertEquals("nothing was deleted", 2, st.getLoadouts().size());
	}

	@Test
	public void finishingTheBonusHidesItsLoadout()
	{
		add("Bossing", LoadoutLinks.bonus(BonusKind.COMBAT_TASK));
		BonusState bonus = new BonusState();
		bonus.migrate();
		bonus.setCurrent(BonusObjective.once(BonusKind.COMBAT_TASK, T, 1000));
		assertEquals("Bossing", shownFor(bonus.getCurrent()));
		assertTrue(BonusEngine.onGameMessage(bonus, "Congratulations, you've completed an easy combat task: Whack."));
		BonusEngine.complete(bonus, new HashMap<>(), 2000);
		assertEquals("", shownFor(bonus.getCurrent()));
		assertEquals(1, st.getLoadouts().size());
	}

	// ---------------------------------------------------------------- setup and the view

	@Test
	public void eachSkillAndBonusHasItsOwnBox()
	{
		String fishing = LoadoutLinks.skill(Skill.FISHING);
		assertNull(st.box(fishing));
		Loadout l = st.makeBox(fishing);
		assertEquals("Fishing", l.getName());
		assertEquals("the same one again", l, st.makeBox(fishing));
		assertEquals(1, st.getLoadouts().size());
		assertNull(st.box(LoadoutLinks.skill(Skill.MINING)));
		Loadout other = add("Barbarian", fishing);
		assertEquals(l, st.box(fishing));
		other.setPreferred(true);
		assertEquals(other, st.box(fishing));
		for (BonusKind k : LoadoutLinks.offered())
		{
			Loadout b = st.makeBox(LoadoutLinks.bonus(k));
			b.put(1, "x", 1);
			assertEquals("what's set up is what the bonus shows", Collections.singletonList(b), LoadoutLinks.forBonus(st,
				k.runs().size() == 1 ? run(k) : k == BonusKind.FARM_AND_BIRDHOUSE ? BonusObjective.farmAndBirdhouse(T, 5, 4, 1000) : BonusObjective.once(k, T, 1000)));
		}
	}

	private static Loadout of(int... items)
	{
		Loadout l = new Loadout("x");
		for (int i : items)
		{
			l.put(i, "i" + i, 1);
		}
		return l;
	}

	@Test
	public void bonusItemsGoUnderTheLine()
	{
		List<Loadout> none = Collections.emptyList();
		assertTrue(LoadoutView.of(none, none).isEmpty());
		LoadoutView main = LoadoutView.of(Collections.singleton(of(1, 2)), none);
		assertEquals(-1, main.lineRow());
		assertEquals(Arrays.asList(1, 2), main.spots(LoadoutItem::getId));

		LoadoutView both = LoadoutView.of(Collections.singleton(of(1, 2)), Collections.singleton(of(2, 3)));
		assertEquals(1, both.lineRow());
		List<Integer> spots = both.spots(LoadoutItem::getId);
		assertEquals("after the line's own row, an item for both in both", Arrays.asList(2, 3), spots.subList(16, spots.size()));
		assertEquals(16, both.bonusStart());
		assertEquals(Collections.nCopies(14, -1), spots.subList(2, 16));

		LoadoutView bonus = LoadoutView.of(none, Collections.singleton(of(3)));
		assertEquals(0, bonus.lineRow());
		assertEquals(3, (int) bonus.spots(LoadoutItem::getId).get(8));
		LoadoutView full = LoadoutView.of(Collections.singleton(of(1, 2, 3, 4, 5, 6, 7, 8)), Collections.singleton(of(9)));
		assertEquals(1, full.lineRow());
		assertEquals(9, (int) full.spots(LoadoutItem::getId).get(16));
	}

	@Test
	public void itemsInTwoBoxesOfTheSamePartShowOnceWithTheLargerAmount()
	{
		Loadout a = of(1);
		Loadout b = of(1);
		b.put(1, "i1", 20);
		LoadoutView v = LoadoutView.of(Arrays.asList(a, b), Collections.singleton(a));
		assertEquals(1, v.main.size());
		assertEquals(20, v.main.get(0).getQuantity());
		assertEquals("the bonus has its own amount", 1, v.bonus.get(0).getQuantity());
		assertEquals("the saved one is untouched", 1, a.find(1).getQuantity());
		assertEquals("two doses, one bank item", Collections.singletonList(7), LoadoutView.of(Collections.singleton(of(1, 2)),
			Collections.emptyList()).spots(i -> 7));
	}

	@Test
	public void draggingAnItemMovesItWithinItsBox()
	{
		Loadout l = of(1, 2, 3, 4);
		l.moveTo(1, 2, false);
		assertEquals("swapped", Arrays.asList(3, 2, 1, 4), shows(l));
		l.moveTo(3, 2, true);
		assertEquals("inserted", Arrays.asList(2, 1, 3, 4), shows(l));
		l.moveTo(4, 0, true);
		assertEquals(Arrays.asList(4, 2, 1, 3), shows(l));
		l.moveTo(9, 2, false);
		l.moveTo(2, -1, false);
		l.moveTo(2, 1, true);
		assertEquals("nothing to move", Arrays.asList(4, 2, 1, 3), shows(l));
	}

	@Test
	public void itemsCanGoInEmptySpotsAndStayThere()
	{
		for (boolean insert : new boolean[]{false, true})
		{
			Loadout l = of(1, 2, 3);
			assertFalse(l.isPlaced());
			l.moveTo(1, 5, insert);
			assertTrue(l.isPlaced());
			assertEquals("the others don't move", Arrays.asList(-1, 2, 3, -1, -1, 1), shows(l));
			l.put(4, "i4", 1);
			l.put(5, "i5", 1);
			assertEquals("new ones fill the gaps", Arrays.asList(4, 2, 3, 5, -1, 1), shows(l));
			l.remove(2);
			assertEquals("taking one out leaves a gap", Arrays.asList(4, -1, 3, 5, -1, 1), shows(l));
			assertEquals(shows(l), shows(l.copy()));
		}
		Loadout l = of(1, 2, 3, 4);
		l.moveTo(4, 5, true);
		l.moveTo(4, 0, true);
		assertEquals(Arrays.asList(4, 1, 2, 3), shows(l));
		l.remove(2);
		l.moveTo(3, 0, true);
		assertEquals("only up to the first gap", Arrays.asList(3, 4, 1), shows(l));
	}

	@Test
	public void theMouseFindsTheSpotUnderIt()
	{
		assertEquals(0, BankLoadoutTab.spotAt(51, 0, 400, 0));
		assertEquals(7, BankLoadoutTab.spotAt(51 + 8 * 48 - 1, 35, 400, 0));
		assertEquals(8 * 3 + 2, BankLoadoutTab.spotAt(51 + 2 * 48 + 20, 3 * 36 + 5, 400, 0));
		assertEquals("scrolled down two rows", 8 * 5 + 2, BankLoadoutTab.spotAt(51 + 2 * 48 + 20, 3 * 36 + 5, 400, 72));
		assertEquals(-1, BankLoadoutTab.spotAt(50, 10, 400, 0));
		assertEquals(-1, BankLoadoutTab.spotAt(51 + 8 * 48, 10, 400, 0));
		assertEquals("over the boxes", -1, BankLoadoutTab.spotAt(60, -1, 400, 0));
		assertEquals(-1, BankLoadoutTab.spotAt(60, 400, 400, 0));
	}

	@Test
	public void badSpotsFallBackToAFreeOne()
	{
		Loadout l = of(1, 2, 3);
		l.find(1).setSpot(1);
		l.find(2).setSpot(1);
		l.find(3).setSpot(Integer.MAX_VALUE);
		assertEquals(Arrays.asList(2, 1, 3), shows(l));
	}

	@Test
	public void eachLoadoutKeepsItsArrangementWhenShownTogether()
	{
		Loadout mining = of(1, 2);
		mining.moveTo(2, 3, false);
		Loadout herbs = of(3, 1, 4);
		herbs.moveTo(4, 5, false);
		List<Integer> spots = LoadoutView.of(Collections.singleton(mining), Collections.singleton(herbs)).spots(LoadoutItem::getId);
		assertEquals(Arrays.asList(1, -1, -1, 2), spots.subList(0, 4));
		assertEquals("under the line", Arrays.asList(3, 1, -1, -1, -1, 4), spots.subList(16, spots.size()));
	}

	@Test
	public void itemsCanBeMovedWhereSeveralLoadoutsShow()
	{
		Loadout mining = of(1, 2);
		Loadout herbs = of(1, 3, 4);
		java.util.function.Supplier<LoadoutView> view = () -> LoadoutView.of(Collections.singleton(mining), Collections.singleton(herbs));
		assertEquals(Arrays.asList(1, 3, 4), view.get().spots(LoadoutItem::getId).subList(16, 19));
		assertTrue("to a gap above the line", view.get().move(1, -1, 6, false));
		assertEquals(Arrays.asList(-1, 2, -1, -1, -1, -1, 1), shows(mining));
		assertTrue("to a gap under the line", view.get().move(4, -1, 16 + 5, false));
		List<Integer> spots = view.get().spots(LoadoutItem::getId);
		assertEquals(Arrays.asList(1, 3, -1, -1, -1, 4), spots.subList(16, spots.size()));
		assertTrue("the bonus one of an item in both", view.get().move(1, 16, 16 + 3, false));
		assertEquals("the other stays", Arrays.asList(-1, 2, -1, -1, -1, -1, 1), shows(mining));
		spots = view.get().spots(LoadoutItem::getId);
		assertEquals(Arrays.asList(-1, 3, -1, 1, -1, 4), spots.subList(16, spots.size()));
		assertFalse("not over to the bonus", view.get().move(2, -1, 17, false));
		assertFalse("or from it", view.get().move(3, -1, 2, false));
		assertFalse(view.get().move(99, -1, 2, false));
		assertEquals(spots, view.get().spots(LoadoutItem::getId));
		assertEquals("all three still there", 3, herbs.getItems().size());
	}

	/** Helmet 11, weapon 13, body 14; food 50 in three slots, potion 60, and a pouch 70 with runes 81 and 82. */
	private static GearLayout trip(boolean gear, boolean inventory)
	{
		return new GearLayout(gear ? new int[]{11, 0, 0, 13, 14} : null, 0, inventory ? new int[]{50, 50, 60, 0, 70, 50} : null,
			inventory ? Arrays.asList(81, 82) : Collections.emptyList());
	}

	private static void take(Loadout l, GearLayout g)
	{
		Map<Integer, Integer> amounts = new HashMap<>();
		g.items.values().stream().filter(i -> i < 80).forEach(i -> amounts.merge(i, 1, Integer::sum));
		l.importAt(g, amounts, i -> "i" + i);
	}

	@Test
	public void importedGearAndInventoryLookLikeTheyDoOnYou()
	{
		Loadout l = of();
		take(l, trip(true, true));
		List<Integer> s = shows(l);
		assertEquals(Arrays.asList(-1, 11, -1, -1, 50, 50, 60, -1), s.subList(0, 8));
		assertEquals(Arrays.asList(-1, -1, -1, -1, 70, 50, -1, -1), s.subList(8, 16));
		assertEquals(Arrays.asList(13, 14), s.subList(16, 18));
		assertEquals("runes under the gear", Arrays.asList(81, 82), s.subList(40, 42));
		assertEquals("one item, three spots", 3, l.find(50).getQuantity());
		assertEquals("any amount of runes", 0, l.find(81).getQuantity());
		assertEquals(shows(l), shows(l.copy()));
		take(l, trip(true, true));
		assertEquals("again changes nothing", s, shows(l));
		assertEquals(8, l.getItems().size());
	}

	@Test
	public void importingKeepsWhatWasThere()
	{
		Loadout l = of(1, 2, 11);
		l.moveTo(2, 9, false);
		take(l, trip(true, true));
		List<Integer> s = shows(l);
		assertEquals("below, arranged as before", 64, s.indexOf(1));
		assertEquals(64 + 9, s.indexOf(2));
		assertEquals("an item you wear goes to its gear spot", 1, s.indexOf(11));
		assertEquals(1, Collections.frequency(s, 11));

		Loadout parts = of();
		take(parts, trip(true, false));
		parts.put(5, "i5", 1);
		take(parts, trip(false, true));
		Loadout whole = of(5);
		take(whole, trip(true, true));
		assertEquals("gear first, inventory later", shows(whole).subList(1, 42), shows(parts).subList(1, 42));
		assertTrue(shows(parts).contains(5));
	}

	@Test
	public void eachOfSeveralSpotsMovesAndGoesOnItsOwn()
	{
		Loadout l = of();
		take(l, trip(false, true));
		LoadoutView v = LoadoutView.of(Collections.singleton(l), Collections.emptyList());
		assertEquals("listed once", 4 + 1, v.main.size());
		assertTrue(v.move(50, 5, 24, false));
		List<Integer> s = shows(l);
		assertEquals(Arrays.asList(50, -1, 60), s.subList(4, 7));
		assertEquals(50, (int) s.get(24));
		assertEquals(50, (int) s.get(13));
		l.removeAt(50, 24);
		assertEquals(2, Collections.frequency(shows(l), 50));
		assertEquals(2, l.find(50).getQuantity());
		l.removeAt(50, 13);
		l.removeAt(50, 4);
		assertNull(l.find(50));
	}

	@Test
	public void anItemCanBeDuplicated()
	{
		Loadout l = of(1, 2, 3);
		l.moveTo(3, 4, false);
		l.duplicate(1, 0);
		assertEquals("in the first gap", Arrays.asList(1, 2, 1, -1, 3), shows(l));
		l.duplicate(3, 4);
		assertEquals(Arrays.asList(1, 2, 1, -1, 3, 3), shows(l));
		assertEquals("still one to bring", 1, l.find(1).getQuantity());
		assertEquals(shows(l), shows(l.copy()));
		l.removeAt(1, 0);
		assertEquals(Arrays.asList(-1, 2, 1, -1, 3, 3), shows(l));
		assertEquals(1, l.find(1).getQuantity());
		l.put(2, "i2", 3);
		l.duplicate(2, 1);
		l.removeAt(2, 3);
		assertEquals("a removed copy of three to bring", 2, l.find(2).getQuantity());
		l.duplicate(99, 0);
		assertEquals(3, l.getItems().size());
	}

	@Test
	public void theEditorsMoveSwapsSpots()
	{
		Loadout l = of(1, 2, 3);
		l.moveTo(1, 5, false);
		assertEquals(2, l.getItems().get(0).getId());
		l.swap(0, 2);
		assertEquals(Arrays.asList(-1, 1, 3, -1, -1, 2), shows(l));
		Loadout plain = of(1, 2);
		plain.swap(0, 1);
		assertEquals(Arrays.asList(2, 1), shows(plain));
	}

	/** The item in each spot of its box. */
	private static List<Integer> shows(Loadout l)
	{
		return LoadoutView.of(Collections.singleton(l), Collections.emptyList()).spots(LoadoutItem::getId);
	}

	// ---------------------------------------------------------------- having the items

	@Test
	public void otherChargesCountUnlessExact()
	{
		IntFunction<Collection<Integer>> versions = id -> id >= 10 && id < 20 ? Arrays.asList(10, 11, 12) : Collections.singleton(id);
		LoadoutItem necklace = new LoadoutItem(12, "Necklace(6)", 3);
		Map<Integer, Integer> bank = new HashMap<>();
		assertEquals("nothing there: the item itself", 12, LoadoutStock.shown(necklace, bank, versions));
		bank.put(10, 1);
		bank.put(11, 4);
		assertEquals(11, LoadoutStock.shown(necklace, bank, versions));
		necklace.setExact(true);
		assertEquals(12, LoadoutStock.shown(necklace, bank, versions));
	}

	// ---------------------------------------------------------------- saving

	@Test
	public void everythingSurvivesSaving()
	{
		Gson gson = new Gson();
		Loadout a = add("Herb run", LoadoutLinks.bonus(BonusKind.HERB_RUN), LoadoutLinks.quest(7));
		a.put(952, "Spade", 2);
		a.find(952).setExact(true);
		a.find(952).setNote("leprechaun has one");
		a.setPreferred(true);
		add("Off").setDisabled(true);
		LoadoutState back = LoadoutController.parse(gson, gson.toJson(st));
		assertEquals(st.getLoadouts(), back.getLoadouts());
	}

	@Test
	public void missingOrDamagedSavesAreHandled()
	{
		Gson gson = new Gson();
		assertTrue(LoadoutController.parse(gson, null).getLoadouts().isEmpty());
		assertTrue(LoadoutController.parse(gson, "").getLoadouts().isEmpty());
		assertTrue(LoadoutController.parse(gson, "{}").getLoadouts().isEmpty());
		assertNull(LoadoutController.parse(gson, "{\"loadouts\": [{"));
		assertNull(LoadoutController.parse(gson, "null"));
		LoadoutState s = LoadoutController.parse(gson, "{\"loadouts\":[null,{\"id\":\"a\",\"name\":null,\"links\":null,"
			+ "\"items\":[null,{\"id\":0},{\"id\":5,\"quantity\":-2},{\"id\":5}]},{\"id\":\"a\",\"name\":\"B\",\"items\":null},{\"name\":\"C\"}]}");
		assertEquals("Loadout,B,C", names(s.getLoadouts()));
		assertEquals(3, s.getLoadouts().stream().map(Loadout::getId).distinct().count());
		assertEquals(1, s.getLoadouts().get(0).getItems().size());
		assertEquals(0, s.getLoadouts().get(0).getItems().get(0).getQuantity());
		assertEquals("Item 5", s.getLoadouts().get(0).getItems().get(0).getName());
	}

	// ---------------------------------------------------------------- the bank column

	/** Every tag tab can still be reached, nothing overlaps, and the dice is there at the top of the list. */
	@Test
	public void theDiceNeverCostsATagTab()
	{
		// Even the smallest bank window has room for several tabs.
		for (int spots = 2; spots <= 20; spots++)
		{
			for (int tabs = 0; tabs <= 40; tabs++)
			{
				String at = tabs + " tabs, " + spots + " spots";
				HashSet<Integer> reached = new HashSet<>();
				for (int scrolled = 0; scrolled <= Math.max(0, tabs - spots); scrolled++)
				{
					TabColumn c = TabColumn.of(tabs, spots, scrolled);
					assertEquals(at, scrolled == 0, c.diceY >= 0);
					for (int i = scrolled; i < Math.min(tabs, scrolled + spots); i++)
					{
						int y = TabColumn.TOP + (i - scrolled) * TabColumn.SPOT + c.shift;
						if (y <= c.lastY)
						{
							reached.add(i);
							assertTrue(at, c.diceY < 0 || y >= c.diceY + TabColumn.SPOT);
						}
					}
					int bottom = TabColumn.TOP + spots * TabColumn.SPOT + (c.hideArrows ? TabColumn.ARROW + 1 : 0);
					assertTrue(at, c.lastY + TabColumn.SPOT <= bottom);
				}
				assertEquals(at, tabs, reached.size());
			}
		}
	}

	@Test
	public void everyOpenBonusGetsItsOwnLineAndItems()
	{
		Loadout herbs = of(2, 3);
		Loadout contract = of(3, 4);
		LoadoutView v = LoadoutView.ofAll(Collections.singleton(of(1, 2)),
			Arrays.asList(Collections.singleton(herbs), Collections.<Loadout>emptyList(), Collections.singleton(contract)));
		assertEquals("the one without items has its line", 3, v.sections().size());
		assertTrue(v.sections().get(1).isEmpty());
		assertEquals(1, v.sections().get(0).line);
		assertEquals(3, v.sections().get(1).line);
		assertEquals(4, v.sections().get(2).line);
		LoadoutView one = LoadoutView.ofAll(Collections.<Loadout>emptyList(), Arrays.asList(null, null, Collections.singleton(contract)));
		assertEquals("only the picked one", 1, one.sections().size());
		assertEquals("still knows which bonus it is", 2, one.sections().get(0).index);
		List<Integer> spots = v.spots(LoadoutItem::getId);
		assertEquals(Arrays.asList(1, 2), spots.subList(0, 2));
		assertEquals(Arrays.asList(2, 3), spots.subList(16, 18));
		assertEquals("in both bonuses, shown in both", Arrays.asList(3, 4), spots.subList(40, 42));
		assertEquals(4, v.itemsAt(41).get(1).getId());
		assertEquals(1, v.itemsAt(0).get(0).getId());
		// Moving the one in the second bonus leaves the first alone.
		assertTrue(v.move(3, 40, 44, false));
		List<Integer> after = LoadoutView.ofAll(Collections.<Loadout>emptyList(),
			Arrays.asList(Collections.singleton(herbs), Collections.singleton(contract))).spots(LoadoutItem::getId);
		assertEquals(Arrays.asList(2, 3), after.subList(8, 10));
		assertEquals(3, (int) after.get(28));
		assertFalse("not into another bonus", v.move(4, 41, 17, false));
	}
}
