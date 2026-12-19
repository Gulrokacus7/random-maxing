package com.randommaxing.loadout;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where imported items go: worn gear on the left like the equipment screen, the inventory on the right slot for
 * slot, and the runes in a pouch under the gear.
 */
final class GearLayout
{
	/** Rows the inventory takes; anything else in the box goes below them, after an empty row. */
	static final int ROWS = 7;
	private static final int RUNES = 5 * LoadoutView.PER_ROW;
	/** Spot by equipment slot: head, cape, amulet, weapon, body, shield, -, legs, -, gloves, boots, -, ring, ammo. */
	private static final int[] WORN = {1, 8, 9, 16, 17, 18, -1, 25, -1, 32, 33, -1, 34, 10};
	private static final int QUIVER = 2;

	/** Item by spot. */
	final Map<Integer, Integer> items = new LinkedHashMap<>();
	private final boolean gear;
	private final boolean inventory;

	/** Items by slot, 0 or less = empty; null = leave that part out. */
	GearLayout(int[] worn, int quiver, int[] inventory, List<Integer> runes)
	{
		gear = worn != null;
		this.inventory = inventory != null;
		for (int i = 0; gear && i < Math.min(worn.length, WORN.length); i++)
		{
			put(WORN[i], worn[i]);
		}
		if (gear)
		{
			put(QUIVER, quiver);
		}
		for (int i = 0; this.inventory && i < Math.min(inventory.length, ROWS * 4); i++)
		{
			put(i / 4 * LoadoutView.PER_ROW + 4 + i % 4, inventory[i]);
		}
		for (int i = 0; this.inventory && i < Math.min(runes.size(), 8); i++)
		{
			put(RUNES + i / 4 * LoadoutView.PER_ROW + i % 4, runes.get(i));
		}
	}

	private void put(int spot, int item)
	{
		if (spot >= 0 && item > 0)
		{
			items.put(spot, item);
		}
	}

	/** True for spots this import fills or clears, so other items have to make way. */
	boolean covers(int spot)
	{
		int row = spot / LoadoutView.PER_ROW;
		int column = spot % LoadoutView.PER_ROW;
		if (row >= ROWS)
		{
			return false;
		}
		return (gear && inventory) || items.containsKey(spot) || (gear ? column < 3 && row < 5 : column >= 4);
	}
}
