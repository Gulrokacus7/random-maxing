package com.randommaxing.loadout;

import java.util.Collection;
import java.util.Map;
import java.util.function.IntFunction;

/** Which of the player's bank items stands for a loadout item. */
public final class LoadoutStock
{
	private LoadoutStock()
	{
	}

	/**
	 * The item in the bank to show for a loadout item: the exact one, else (unless only the exact item
	 * counts) the version the player has most of. The item itself when there is none.
	 */
	public static int shown(LoadoutItem item, Map<Integer, Integer> bank, IntFunction<Collection<Integer>> versions)
	{
		if (item.isExact() || bank.getOrDefault(item.getId(), 0) > 0)
		{
			return item.getId();
		}
		int best = item.getId();
		int most = 0;
		for (int v : versions.apply(item.getId()))
		{
			int n = bank.getOrDefault(v, 0);
			if (n > most)
			{
				most = n;
				best = v;
			}
		}
		return best;
	}
}
