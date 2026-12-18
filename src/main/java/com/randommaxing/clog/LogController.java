package com.randommaxing.clog;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.StructComposition;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Text;

/**
 * RuneLite side of Collection Log tracking: reads the log structure from the game cache, reads the
 * game's counts, buffers log-interface item reports and saves state per account. All methods run
 * on the client thread. The rules themselves live in {@link LogTracker} and {@link LogEngine}.
 *
 * <p>Every id here was checked against the game cache (enum 2102 and its structs) and against
 * RuneLite 1.13.10's gameval constants.
 */
@Slf4j
public final class LogController
{
	public static final String STATE_KEY = "collectionlog";
	/** Enum listing the log's tab structs. */
	static final int TABS_ENUM = 2102;
	static final int PARAM_TAB_NAME = 682;
	static final int PARAM_TAB_PAGES = 683;
	static final int PARAM_PAGE_NAME = 689;
	static final int PARAM_PAGE_ITEMS = 690;
	/** Script the log runs for each item it draws: args (itemId, quantity, ...); quantity above 0 = obtained. */
	public static final int SCRIPT_DRAW_ITEM = 4100;
	/** Script that starts an in-game popup notification. */
	public static final int SCRIPT_NOTIFICATION_START = 3346;
	public static final int VARC_NOTIFICATION_TITLE = 387;
	public static final int VARC_NOTIFICATION_MAIN = 388;
	static final int VARP_TOTAL = 2943;
	static final int VARP_MAX = 2944;
	/** Game setting "Collection log - New addition notification" (0 = off). */
	public static final int VARBIT_NEW_ITEM_OPTION = 11959;
	public static final int INVENTORY = 93;

	private final Client client;
	/** Page name + drawn items of the last page read, to skip repeats. */
	private String lastPageRead;
	private final ConfigManager configManager;
	private final Gson gson;
	private final String group;

	private LogStructure structure;
	private LogState state;
	private String profileKey;
	private final Map<Integer, Integer> syncBuffer = new LinkedHashMap<>();
	private Map<Integer, Integer> lastInventory;

	public LogController(Client client, ConfigManager configManager, Gson gson, String group)
	{
		this.client = client;
		this.configManager = configManager;
		this.gson = gson;
		this.group = group;
	}

	public LogStructure getStructure()
	{
		return structure;
	}

	public LogState getState()
	{
		return state;
	}

	/** Reads the log structure from the cache once per session. Returns false if it isn't available yet. */
	public boolean ensureStructure()
	{
		if (structure != null)
		{
			return true;
		}
		EnumComposition tabs = client.getEnum(TABS_ENUM);
		if (tabs == null || tabs.getIntVals() == null || tabs.getIntVals().length == 0)
		{
			return false;
		}
		List<LogPage> pages = new ArrayList<>();
		Map<Integer, String> names = new HashMap<>();
		int[] tabStructs = tabs.getIntVals();
		for (int t = 0; t < tabStructs.length; t++)
		{
			StructComposition tab = client.getStructComposition(tabStructs[t]);
			if (tab == null)
			{
				continue;
			}
			LogCategory category = LogCategory.fromTab(tab.getStringValue(PARAM_TAB_NAME), t);
			EnumComposition pageEnum = client.getEnum(tab.getIntValue(PARAM_TAB_PAGES));
			if (pageEnum == null)
			{
				continue;
			}
			for (int pageStruct : pageEnum.getIntVals())
			{
				StructComposition page = client.getStructComposition(pageStruct);
				if (page == null)
				{
					continue;
				}
				EnumComposition itemEnum = client.getEnum(page.getIntValue(PARAM_PAGE_ITEMS));
				List<Integer> items = new ArrayList<>();
				if (itemEnum != null)
				{
					for (int id : itemEnum.getIntVals())
					{
						items.add(id);
						if (!names.containsKey(id))
						{
							ItemComposition def = client.getItemDefinition(id);
							names.put(id, def == null ? "Item " + id : def.getName());
						}
					}
				}
				pages.add(new LogPage(page.getStringValue(PARAM_PAGE_NAME), category, items));
			}
		}
		if (pages.isEmpty())
		{
			return false;
		}
		structure = new LogStructure(pages, names);
		log.debug("Collection log structure: {} pages, {} unique items", pages.size(), structure.uniqueItems());
		return true;
	}

	/** The game's obtained / total counts, overall and per tab. */
	public LogCounts readCounts()
	{
		LogCategory[] cats = LogCategory.values();
		int[] counts = new int[cats.length];
		int[] maxes = new int[cats.length];
		for (LogCategory c : cats)
		{
			counts[c.ordinal()] = client.getVarpValue(c.getCountVarp());
			maxes[c.ordinal()] = client.getVarpValue(c.getMaxVarp());
		}
		return new LogCounts(client.getVarpValue(VARP_TOTAL), client.getVarpValue(VARP_MAX), counts, maxes);
	}

	/** Pages the game flags as completed. */
	public java.util.Set<String> readCompletedPages()
	{
		java.util.Set<String> done = PageFlags.completed(client::getVarbitValue);
		log.debug("Collection log: game flags {} of {} pages as completed", done.size(), PageFlags.all().size());
		return done;
	}

	public static boolean isCountVarp(int varpId)
	{
		if (varpId == VARP_TOTAL || varpId == VARP_MAX)
		{
			return true;
		}
		for (LogCategory c : LogCategory.values())
		{
			if (varpId == c.getCountVarp() || varpId == c.getMaxVarp())
			{
				return true;
			}
		}
		return false;
	}

	/** The game's new-entry notification setting, or -1 if unknown. */
	public int newItemOption()
	{
		return client.getVarbitValue(VARBIT_NEW_ITEM_OPTION);
	}

	// ---------------------------------------------------------------- persistence

	public void load(String key)
	{
		profileKey = key;
		state = null;
		String json = configManager.getConfiguration(group, key, STATE_KEY);
		if (json != null && !json.isEmpty())
		{
			try
			{
				state = gson.fromJson(json, LogState.class);
			}
			catch (JsonParseException e)
			{
				log.warn("Random Maxing: saved Collection Log progress could not be read, starting fresh", e);
			}
		}
		if (state == null)
		{
			state = new LogState();
			state.setStartedAt(System.currentTimeMillis());
		}
		lastInventory = null;
		syncBuffer.clear();
		lastPageRead = null;
	}

	/** Test mode: keep changes in memory only. */
	private boolean suspended;

	public void setSuspended(boolean suspended)
	{
		this.suspended = suspended;
	}

	public void save()
	{
		if (!suspended && state != null && profileKey != null)
		{
			configManager.setConfiguration(group, profileKey, STATE_KEY, gson.toJson(state));
		}
	}

	/** Starts over for this account (the game's counts are re-read). */
	public void reset()
	{
		state = new LogState();
		state.setStartedAt(System.currentTimeMillis());
		LogTracker.updateCounts(state, readCounts());
	}

	public void unload()
	{
		save();
		state = null;
		profileKey = null;
		lastInventory = null;
		syncBuffer.clear();
	}

	// ---------------------------------------------------------------- event helpers

	public void bufferDrawnItem(int itemId, int quantity)
	{
		syncBuffer.merge(itemId, quantity, Math::max);
	}

	public boolean hasBufferedItems()
	{
		return !syncBuffer.isEmpty();
	}

	/** Applies the items drawn since the last call (the log's search, e.g. via WikiSync's button). */
	public LogTracker.SyncResult flushDrawnItems(long now)
	{
		Map<Integer, Integer> reported = matchByName(syncBuffer, null);
		LogTracker.SyncResult r = LogTracker.applySync(state, structure, reported, state.getCounts(), now);
		log.debug("Collection log search: {} items reported, {} new, {} existing, {} pages newly synced ({} / {} total)",
			syncBuffer.size(), r.newEntries.size(), r.existingAdded, r.pagesSynced, state.getSyncedPages().size(), structure.getPages().size());
		if (r.rejected)
		{
			log.debug("Collection log items ignored: more obtained than this account's total (another player's log?)");
		}
		syncBuffer.clear();
		return r;
	}

	/**
	 * Reads the Collection Log page that's open, from the icons the game drew: a fully opaque icon
	 * is obtained, a faded one is missing. Only reads the interface; sends nothing. Returns null
	 * when no page is open or it hasn't changed since the last read.
	 */
	public LogTracker.SyncResult readOpenPage(long now)
	{
		Widget items = client.getWidget(InterfaceID.Collection.ITEMS_CONTENTS);
		Widget header = client.getWidget(InterfaceID.Collection.HEADER);
		if (items == null || items.isHidden() || header == null || structure == null)
		{
			lastPageRead = null;
			return null;
		}
		Widget[] icons = items.getDynamicChildren();
		if (icons == null || icons.length == 0)
		{
			return null;
		}
		// The page title: the header's text widget, or one of the header's children.
		List<Widget> texts = new ArrayList<>();
		texts.add(client.getWidget(InterfaceID.Collection.HEADER_TEXT));
		texts.add(header);
		for (Widget[] kids : new Widget[][]{header.getStaticChildren(), header.getDynamicChildren(), header.getNestedChildren()})
		{
			if (kids != null)
			{
				texts.addAll(java.util.Arrays.asList(kids));
			}
		}
		LogPage page = null;
		List<String> seen = new ArrayList<>();
		for (Widget w : texts)
		{
			if (w == null || w.getText() == null || w.getText().isEmpty())
			{
				continue;
			}
			String t = Text.removeTags(w.getText()).trim();
			seen.add(t);
			page = structure.page(t);
			if (page != null)
			{
				break;
			}
		}
		if (page == null)
		{
			debugOnce("no page title found in header texts " + seen);
			return null;
		}
		Map<Integer, Integer> drawn = new LinkedHashMap<>();
		for (Widget w : icons)
		{
			if (w.getItemId() > 0)
			{
				drawn.put(w.getItemId(), w.getOpacity() == 0 ? Math.max(1, w.getItemQuantity()) : 0);
			}
		}
		String key = page.getName() + drawn;
		if (drawn.isEmpty() || key.equals(lastPageRead))
		{
			return null;
		}
		lastPageRead = key;
		Map<Integer, Integer> reported = matchByName(drawn, page.getItems());
		LogTracker.SyncResult r = LogTracker.applySync(state, structure, reported, state.getCounts(), now);
		log.debug("Collection log page {}: {} items drawn, {} new, {} existing, {} pages newly synced ({} / {} total)",
			page.getName(), drawn.size(), r.newEntries.size(), r.existingAdded, r.pagesSynced,
			state.getSyncedPages().size(), structure.getPages().size());
		return r;
	}

	private String lastDebug;

	private void debugOnce(String msg)
	{
		if (!msg.equals(lastDebug))
		{
			lastDebug = msg;
			log.debug("Collection log page read skipped: {}", msg);
		}
	}

	/**
	 * The game sometimes draws a log item under another id (a variant of the same item). Adds the
	 * log's own id for those, matched by item name (within {@code scope} if given).
	 */
	private Map<Integer, Integer> matchByName(Map<Integer, Integer> drawn, List<Integer> scope)
	{
		Map<Integer, Integer> out = new LinkedHashMap<>(drawn);
		List<String> matched = new ArrayList<>();
		for (Map.Entry<Integer, Integer> e : drawn.entrySet())
		{
			int id = e.getKey();
			if (scope == null ? structure.contains(id) : scope.contains(id))
			{
				continue;
			}
			String name = client.getItemDefinition(id).getName();
			Integer target = null;
			for (int candidate : structure.idsNamed(name))
			{
				if ((scope == null || scope.contains(candidate)) && !drawn.containsKey(candidate) && !out.containsKey(candidate))
				{
					target = candidate;
					break;
				}
			}
			if (target != null)
			{
				out.put(target, e.getValue());
			}
			matched.add(id + " '" + name + "' -> " + target);
		}
		if (!matched.isEmpty())
		{
			log.debug("Collection log ids matched by name: {}", matched);
		}
		return out;
	}

	/** Item ids whose inventory count went up since the last call (none on the first call). */
	public List<Integer> inventoryGains(ItemContainer inv)
	{
		Map<Integer, Integer> now = new HashMap<>();
		for (Item i : inv.getItems())
		{
			if (i.getId() > 0)
			{
				now.merge(i.getId(), Math.max(1, i.getQuantity()), Integer::sum);
			}
		}
		List<Integer> gains = new ArrayList<>();
		if (lastInventory != null)
		{
			for (Map.Entry<Integer, Integer> e : now.entrySet())
			{
				if (e.getValue() > lastInventory.getOrDefault(e.getKey(), 0))
				{
					gains.add(e.getKey());
				}
			}
		}
		lastInventory = now;
		return gains;
	}
}
