package com.randommaxing.bonus;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.client.config.ConfigManager;

/**
 * RuneLite side of bonus objectives: saves state per account and spots plantings. A planting is a
 * seed or sapling leaving the inventory with Farming XP within a few ticks, or the game's
 * "You plant ... in the herb patch" message; the two are de-duplicated.
 */
@Slf4j
public class BonusController
{
	private static final String STATE_KEY = "bonus";
	private static final int MATCH_TICKS = 3;

	private final Client client;
	private final ConfigManager configManager;
	private final Gson gson;
	private final String group;

	private String profileKey;
	private BonusState state;
	private Map<Integer, Integer> lastPlantables;
	private final Map<Integer, RunType> plantable = new HashMap<>();
	private final Map<Integer, String> names = new HashMap<>();
	private final List<Pending> pending = new ArrayList<>();
	private final Map<RunType, Integer> lastPlantTick = new HashMap<>();
	/**
	 * "Ignore until logout": run or challenge keys hidden for this login session. Kept in memory only and
	 * never saved, so a logout, a plugin restart, a client restart or a crash all clear it.
	 */
	private final java.util.Set<String> sessionIgnored = new java.util.HashSet<>();

	private static final class Pending
	{
		final RunType type;
		final String item;
		final int tick;

		Pending(RunType type, String item, int tick)
		{
			this.type = type;
			this.item = item;
			this.tick = tick;
		}
	}

	public BonusController(Client client, ConfigManager configManager, Gson gson, String group)
	{
		this.client = client;
		this.configManager = configManager;
		this.gson = gson;
		this.group = group;
	}

	public BonusState getState()
	{
		return state;
	}

	/** Bonuses you've been told about this login, so each is announced once. */
	private final java.util.Set<String> announced = new java.util.HashSet<>();

	/** The open bonuses you haven't been told about yet; they count as announced from now on. */
	public List<BonusObjective> newlyOpen()
	{
		List<BonusObjective> out = state.open();
		out.forEach(BonusObjective::ensureId);
		out.removeIf(b -> !announced.add(b.getId()));
		return out;
	}

	/** The open bonuses to show. One that came up inside a raid isn't announced, or shown, until you're out. */
	public List<BonusObjective> shown()
	{
		List<BonusObjective> out = state.open();
		out.removeIf(b -> !announced.contains(b.getId()));
		return out;
	}

	public java.util.Set<String> getSessionIgnored()
	{
		return sessionIgnored;
	}

	public void load(String key)
	{
		profileKey = key;
		state = null;
		String json = configManager.getConfiguration(group, key, STATE_KEY);
		if (json != null && !json.isEmpty())
		{
			try
			{
				state = gson.fromJson(json, BonusState.class);
			}
			catch (JsonParseException e)
			{
				log.warn("Random Maxing: saved bonus objectives could not be read, starting fresh", e);
			}
		}
		if (state == null)
		{
			state = new BonusState();
		}
		state.migrate();
		// A (new) login session: nothing is ignored "until logout" any more.
		sessionIgnored.clear();
		// An unfinished bonus glows again, even if it was clicked last time.
		state.getAcknowledged().clear();
		announced.clear();
		state.open().forEach(b -> announced.add(b.getId()));
		lastPlantables = null;
		pending.clear();
		lastBirdhouse.clear();
	}

	/** Clears all bonus objectives and planting timers for this account. */
	public void reset()
	{
		state = new BonusState();
		pending.clear();
		lastPlantables = null;
		sessionIgnored.clear();
		save();
	}

	public void save()
	{
		if (state != null && profileKey != null)
		{
			configManager.setConfiguration(group, profileKey, STATE_KEY, gson.toJson(state));
		}
	}

	public void unload()
	{
		save();
		state = null;
		profileKey = null;
		lastPlantables = null;
		pending.clear();
		sessionIgnored.clear();
	}

	private RunType runOf(int itemId)
	{
		if (!names.containsKey(itemId))
		{
			String name = client.getItemDefinition(itemId).getName();
			names.put(itemId, name);
			RunType t = RunType.forItem(name);
			if (t != null)
			{
				plantable.put(itemId, t);
			}
		}
		return plantable.get(itemId);
	}

	/** Notes seeds/saplings that left the inventory (a possible planting). */
	public void onInventory(ItemContainer inv, int tick)
	{
		Map<Integer, Integer> now = new HashMap<>();
		for (Item it : inv.getItems())
		{
			if (it.getId() > 0 && runOf(it.getId()) != null)
			{
				now.merge(it.getId(), Math.max(1, it.getQuantity()), Integer::sum);
			}
		}
		if (lastPlantables != null)
		{
			for (Map.Entry<Integer, Integer> e : lastPlantables.entrySet())
			{
				int lost = e.getValue() - now.getOrDefault(e.getKey(), 0);
				for (int i = 0; i < lost && i < 3; i++)
				{
					pending.add(new Pending(plantable.get(e.getKey()), names.get(e.getKey()), tick));
				}
			}
		}
		lastPlantables = now;
	}

	/** Farming XP was gained: confirms recent seed/sapling losses as plantings. */
	public List<RunType.Planting> onFarmingXp(int tick)
	{
		List<RunType.Planting> out = new ArrayList<>();
		for (Iterator<Pending> it = pending.iterator(); it.hasNext(); )
		{
			Pending p = it.next();
			it.remove();
			if (tick - p.tick <= MATCH_TICKS && !recentlyPlanted(p.type, tick))
			{
				out.add(new RunType.Planting(p.type, p.item));
				lastPlantTick.put(p.type, tick);
			}
		}
		return out;
	}

	/** The game's planting message; ignored if the inventory already counted this planting. */
	public RunType.Planting onChat(String message, int tick)
	{
		RunType.Planting p = RunType.fromChat(message);
		if (p == null || recentlyPlanted(p.type, tick))
		{
			return null;
		}
		lastPlantTick.put(p.type, tick);
		pending.removeIf(x -> x.type == p.type);
		return p;
	}

	private boolean recentlyPlanted(RunType type, int tick)
	{
		Integer last = lastPlantTick.get(type);
		return last != null && tick - last <= MATCH_TICKS;
	}

	/** Fossil Island birdhouse spaces (meadow north/south, valley north/south). */
	public static final int[] BIRDHOUSE_VARPS = {1626, 1627, 1628, 1629};
	private final Map<Integer, Integer> lastBirdhouse = new HashMap<>();

	/**
	 * A birdhouse space changed: 0 = empty, a multiple of 3 = seeded (its timer starts), otherwise built.
	 * Returns true when a birdhouse was just seeded. The first value seen after login only sets the baseline.
	 */
	public boolean onBirdhouseVarp(int varp, int value)
	{
		return onBirdhouseVarp(varp, value, System.currentTimeMillis());
	}

	/**
	 * Counts setting up a birdhouse: built, then filled with seed. Collecting, emptying or any other
	 * change doesn't count, and each spot counts at most once per run (a birdhouse takes 50 minutes).
	 */
	boolean onBirdhouseVarp(int varp, int value, long now)
	{
		Integer before = lastBirdhouse.put(varp, value);
		boolean seeded = value > 0 && value % 3 == 0;
		boolean wasBuilt = before != null && before > 0 && before % 3 != 0;
		if (!seeded || !wasBuilt)
		{
			return false;
		}
		Long last = birdhouseCountedAt.get(varp);
		if (last != null && now - last < BIRDHOUSE_ONCE_MS)
		{
			return false;
		}
		birdhouseCountedAt.put(varp, now);
		return true;
	}

	private static final long BIRDHOUSE_ONCE_MS = 40 * 60_000L;
	private final Map<Integer, Long> birdhouseCountedAt = new HashMap<>();

	/** Reads the current birdhouse spaces so the next change is compared against them. */
	public void primeBirdhouses()
	{
		for (int v : BIRDHOUSE_VARPS)
		{
			lastBirdhouse.put(v, client.getVarpValue(v));
		}
	}

	public static boolean isBirdhouseVarp(int varp)
	{
		for (int v : BIRDHOUSE_VARPS)
		{
			if (v == varp)
			{
				return true;
			}
		}
		return false;
	}

	/** Drops unconfirmed losses (dropped or banked seeds) after a few ticks. */
	public void expire(int tick)
	{
		pending.removeIf(p -> tick - p.tick > MATCH_TICKS);
	}
}
