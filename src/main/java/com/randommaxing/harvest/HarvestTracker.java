package com.randommaxing.harvest;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

/**
 * Counts what you harvest. Crops are items that arrive together with Farming XP. Herbs that go straight
 * into an open herb sack never reach the inventory, so those are counted by their XP: each herb gives its own.
 * Birdhouses are counted from the game's message.
 */
@Slf4j
public class HarvestTracker
{
	public static final String STATE_KEY = "harvest";
	/** A herb patch you walked away from stops counting after this many ticks. */
	private static final int IDLE_TICKS = 25;
	private static final Pattern BIRDHOUSE = Pattern.compile("You dismantle and discard the trap, retrieving (.*)");
	private static final Pattern NESTS = Pattern.compile("(\\d+|an?) nests?\\b");
	private static final Pattern FEATHERS = Pattern.compile("(\\d+|a) feathers?\\b");

	private final ConfigManager configManager;
	private final Gson gson;
	private final String group;
	private String profileKey;
	private HarvestLog state;

	private Map<Integer, Integer> carried;
	private final Map<Produce, Integer> gained = new HashMap<>();
	private final List<Integer> drops = new ArrayList<>();
	private boolean atHerbs;
	private boolean herbsDone;
	private int idle;
	private Produce herb;
	private boolean changed;

	public HarvestTracker(ConfigManager configManager, Gson gson, String group)
	{
		this.configManager = configManager;
		this.gson = gson;
		this.group = group;
	}

	/** Null while logged out. */
	public HarvestLog getState()
	{
		return state;
	}

	public void load(String key)
	{
		profileKey = key;
		state = parse(gson, configManager.getConfiguration(group, key, STATE_KEY));
		forget();
	}

	static HarvestLog parse(Gson gson, String json)
	{
		HarvestLog s = null;
		try
		{
			s = json == null ? null : gson.fromJson(json, HarvestLog.class);
		}
		catch (JsonParseException e)
		{
			log.warn("Random Maxing: saved harvest counts could not be read, starting fresh", e);
		}
		s = s == null ? new HarvestLog() : s;
		s.repair();
		return s;
	}

	private void forget()
	{
		carried = null;
		gained.clear();
		drops.clear();
		atHerbs = false;
		herbsDone = false;
		changed = false;
	}

	public void unload()
	{
		state = null;
		profileKey = null;
		forget();
	}

	public void reset()
	{
		state = new HarvestLog();
		forget();
		save();
	}

	private void save()
	{
		if (profileKey != null)
		{
			configManager.setConfiguration(group, profileKey, STATE_KEY, gson.toJson(state));
		}
	}

	public void onChat(String message, long now)
	{
		if (state == null)
		{
			return;
		}
		if (message.startsWith("You begin to harvest the herb patch"))
		{
			atHerbs = true;
			herbsDone = false;
			idle = 0;
			herb = null;
		}
		else if (message.startsWith("The herb patch is now empty"))
		{
			// The last herb's XP comes in this same tick.
			herbsDone = true;
		}
		Matcher m = BIRDHOUSE.matcher(message);
		if (m.find())
		{
			state.birdhouse(number(NESTS, m.group(1)), number(FEATHERS, m.group(1)), now);
			changed = true;
		}
	}

	private static int number(Pattern p, String text)
	{
		Matcher m = p.matcher(text);
		if (!m.find())
		{
			return 0;
		}
		return Character.isDigit(m.group(1).charAt(0)) ? Integer.parseInt(m.group(1)) : 1;
	}

	/** The whole inventory, as item ids and amounts. */
	public void onInventory(Map<Integer, Integer> now)
	{
		if (carried != null)
		{
			for (Map.Entry<Integer, Integer> e : now.entrySet())
			{
				Produce p = Produce.ofItem(e.getKey());
				int more = e.getValue() - carried.getOrDefault(e.getKey(), 0);
				if (p != null && more > 0)
				{
					gained.merge(p, more, Integer::sum);
				}
			}
		}
		carried = new HashMap<>(now);
	}

	public void onFarmingXp(int xp)
	{
		drops.add(xp);
	}

	/** End of a game tick: counts what came in during it. True if anything was counted. */
	public boolean tick(long now)
	{
		if (state == null)
		{
			return false;
		}
		if (!drops.isEmpty())
		{
			boolean carriedHerb = false;
			for (Map.Entry<Produce, Integer> e : gained.entrySet())
			{
				state.add(e.getKey(), e.getValue(), now);
				carriedHerb |= e.getKey().group == Produce.Group.HERB;
				changed = true;
			}
			if (atHerbs && !carriedHerb)
			{
				drops.forEach(xp -> sackHerb(xp, now));
			}
			idle = 0;
		}
		else if (atHerbs && ++idle > IDLE_TICKS)
		{
			atHerbs = false;
		}
		if (herbsDone)
		{
			if (atHerbs && herb != null)
			{
				log.debug("Random Maxing: herb patch done, {} {} so far", state.of(herb), herb.label);
			}
			atHerbs = false;
			herbsDone = false;
		}
		gained.clear();
		drops.clear();
		boolean counted = changed;
		if (changed)
		{
			changed = false;
			save();
		}
		return counted;
	}

	private void sackHerb(int xp, long now)
	{
		Produce p = herb == null ? Produce.herb(xp) : herb.isOne(xp) ? herb : null;
		if (p == null)
		{
			log.debug("Random Maxing: {} Farming XP at a herb patch isn't a herb", xp);
			return;
		}
		herb = p;
		state.add(p, 1, now);
		changed = true;
	}
}
