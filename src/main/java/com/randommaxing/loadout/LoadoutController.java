package com.randommaxing.loadout;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

/** Saves and loads an account's loadouts, apart from the rest of its progress. */
@Slf4j
public class LoadoutController
{
	public static final String STATE_KEY = "loadouts";
	public static final String BACKUP_KEY = "loadoutsUnreadable";

	private final ConfigManager configManager;
	private final Gson gson;
	private final String group;
	private String profileKey;
	private LoadoutState state;

	public LoadoutController(ConfigManager configManager, Gson gson, String group)
	{
		this.configManager = configManager;
		this.gson = gson;
		this.group = group;
	}

	/** Null while logged out. */
	public LoadoutState getState()
	{
		return state;
	}

	public void load(String key)
	{
		profileKey = key;
		String json = configManager.getConfiguration(group, key, STATE_KEY);
		state = parse(gson, json);
		if (state == null)
		{
			// Keep what couldn't be read, so it isn't lost when the next change is saved.
			configManager.setConfiguration(group, key, BACKUP_KEY, json);
			log.warn("Random Maxing: saved bank loadouts could not be read, starting fresh (the old text is kept)");
			state = new LoadoutState();
		}
	}

	/** An empty state for no save; null if the save can't be read. */
	static LoadoutState parse(Gson gson, String json)
	{
		if (json == null || json.trim().isEmpty())
		{
			return new LoadoutState();
		}
		try
		{
			LoadoutState s = gson.fromJson(json, LoadoutState.class);
			if (s != null)
			{
				s.repair();
			}
			return s;
		}
		catch (JsonParseException e)
		{
			return null;
		}
	}

	public void save()
	{
		if (state != null && profileKey != null)
		{
			configManager.setConfiguration(group, profileKey, STATE_KEY, gson.toJson(state));
		}
	}

	/** Deletes every loadout of this account. */
	public void clear()
	{
		state = new LoadoutState();
		save();
	}

	public void unload()
	{
		save();
		state = null;
		profileKey = null;
	}
}
