package com.randommaxing.harvest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.util.HashMap;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;

public class HarvestTrackerTest
{
	private final HarvestTracker t = new HarvestTracker(null, new Gson(), "test");

	@Before
	public void setUp()
	{
		t.reset();
	}

	private static Map<Integer, Integer> inv(int... idAndAmount)
	{
		Map<Integer, Integer> m = new HashMap<>();
		for (int i = 0; i < idAndAmount.length; i += 2)
		{
			m.put(idAndAmount[i], idAndAmount[i + 1]);
		}
		return m;
	}

	private void xp(int amount)
	{
		t.onFarmingXp(amount);
		t.tick(1);
	}

	@Test
	public void herbsInAnOpenSackAreCountedByTheirXp()
	{
		t.onChat("You begin to harvest the herb patch.", 1);
		t.tick(1);
		xp(30);
		xp(31);
		xp(30);
		// The last one also pays the planting XP, with the patch now empty.
		t.onChat("The herb patch is now empty.", 1);
		xp(57);
		assertEquals(4, t.getState().of(Produce.RANARR));
		// Compost and planting afterwards aren't herbs.
		xp(36);
		xp(30);
		assertEquals(4, t.getState().of(Produce.Group.HERB));
	}

	@Test
	public void theLastHerbsXpCanComeInTwoDrops()
	{
		t.onChat("You begin to harvest the herb patch.", 1);
		xp(224);
		t.onChat("The herb patch is now empty.", 1);
		t.onFarmingXp(225);
		t.onFarmingXp(199);
		t.tick(1);
		assertEquals(2, t.getState().of(Produce.TORSTOL));
		assertEquals(2, t.getState().of(Produce.Group.HERB));
	}

	@Test
	public void everyHerbIsToldApartWithAndWithoutTheFarmersOutfit()
	{
		Object[][] herbs = {{Produce.GUAM, 12.5}, {Produce.MARRENTILL, 15.0}, {Produce.TARROMIN, 18.0}, {Produce.HARRALANDER, 24.0},
			{Produce.RANARR, 30.5}, {Produce.TOADFLAX, 38.5}, {Produce.IRIT, 48.5}, {Produce.AVANTOE, 61.5}, {Produce.KWUARM, 78.0},
			{Produce.HUASCA, 110.0}, {Produce.SNAPDRAGON, 98.5}, {Produce.CADANTINE, 120.0}, {Produce.LANTADYME, 151.5},
			{Produce.DWARF_WEED, 192.0}, {Produce.TORSTOL, 224.5}};
		for (Object[] h : herbs)
		{
			for (double boost : new double[]{1, 1.025})
			{
				double one = (double) h[1] * boost;
				assertEquals(h[0], Produce.herb((int) Math.floor(one)));
				assertEquals(h[0], Produce.herb((int) Math.ceil(one)));
			}
		}
	}

	@Test
	public void cropsAreCountedWhenTheyComeWithFarmingXp()
	{
		t.onInventory(inv(231, 2));
		t.onInventory(inv(231, 3));
		xp(82);
		t.onInventory(inv(231, 4, 3138, 1));
		xp(68);
		assertEquals(2, t.getState().of(Produce.SNAPE_GRASS));
		assertEquals(1, t.getState().of(Produce.POTATO_CACTI));
		// Taken out of the bank: no XP, not a harvest.
		t.onInventory(inv(231, 28));
		assertFalse(t.tick(1));
		xp(10);
		assertEquals(2, t.getState().of(Produce.SNAPE_GRASS));
		// A herb that does reach the inventory counts once, not twice.
		t.onChat("You begin to harvest the herb patch.", 1);
		t.onInventory(inv(207, 1));
		xp(30);
		assertEquals(1, t.getState().of(Produce.RANARR));
	}

	@Test
	public void birdhousesAndSaving()
	{
		t.onChat("You dismantle and discard the trap, retrieving 3 nests, 10 dead birds, 60 feathers and 969 Hunter XP.", 5);
		t.onChat("You dismantle and discard the trap, retrieving a nest, 10 dead birds, 40 feathers and 969 Hunter XP.", 6);
		t.onChat("You dismantle and discard the trap, retrieving 10 dead birds, 30 feathers and 969 Hunter XP.", 7);
		assertTrue(t.tick(8));
		HarvestLog back = HarvestTracker.parse(new Gson(), new Gson().toJson(t.getState())).copy();
		assertEquals(3, back.getBirdhouses());
		assertEquals(4, back.getNests());
		assertEquals(130, back.getFeathers());
		assertEquals(5, back.getSince());
		assertEquals(0, HarvestTracker.parse(new Gson(), "{broken").getBirdhouses());
	}
}
