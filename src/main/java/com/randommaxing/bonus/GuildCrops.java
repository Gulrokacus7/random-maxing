package com.randommaxing.bonus;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

/** What grows in the Farming Guild: its patches, crops, and what each patch's value in the game means. */
@Slf4j
public final class GuildCrops
{
	/** The map region holding every patch a contract can ask for. */
	public static final int REGION = 4922;

	/** The kinds of patch. The ones with a health check finish a contract when checked, not when harvested. */
	enum Type
	{
		ALLOTMENT(false), FLOWER(false), HERB(false), BUSH(true), TREE(true), FRUIT_TREE(true), CACTUS(true), CELASTRUS(true),
		REDWOOD(true), COMPOST(false);

		final boolean healthCheck;

		Type(boolean healthCheck)
		{
			this.healthCheck = healthCheck;
		}
	}

	/** The patches, with the varbit that holds what's in each (only right while you're there). */
	public enum Patch
	{
		HERB(4775, Type.HERB, "Herb"),
		ALLOTMENT_NORTH(4773, Type.ALLOTMENT, "Allotment north"),
		ALLOTMENT_SOUTH(4774, Type.ALLOTMENT, "Allotment south"),
		FLOWER(7906, Type.FLOWER, "Flower"),
		BUSH(4772, Type.BUSH, "Bush"),
		CACTUS(7904, Type.CACTUS, "Cactus"),
		TREE(7905, Type.TREE, "Tree"),
		FRUIT_TREE(7909, Type.FRUIT_TREE, "Fruit tree"),
		CELASTRUS(7910, Type.CELASTRUS, "Celastrus"),
		REDWOOD(7907, Type.REDWOOD, "Redwood"),
		COMPOST(7912, Type.COMPOST, "Compost bin");

		public final int varbit;
		final Type type;
		public final String label;

		Patch(int varbit, Type type, String label)
		{
			this.varbit = varbit;
			this.type = type;
			this.label = label;
		}
	}

	enum Growth
	{
		GROWING, HARVESTABLE, DISEASED, DEAD
	}

	static final class Crop
	{
		final String id;
		final String name;
		final Type type;
		final int contract;
		final int tickMinutes;
		final int stages;
		/** Minutes to grow one item back (0 = it doesn't), and the harvest stage of a full patch. */
		final int regrowMinutes;
		final int full;

		private Crop(String[] f)
		{
			id = f[1];
			name = f[2];
			type = Type.valueOf(f[3]);
			contract = Integer.parseInt(f[4]);
			tickMinutes = Integer.parseInt(f[5]);
			stages = Integer.parseInt(f[6]);
			regrowMinutes = f.length > 8 ? Integer.parseInt(f[7]) : 0;
			full = f.length > 8 ? Integer.parseInt(f[8]) - 1 : 0;
		}

		/** "ranarr", "potatoes", "oak tree". */
		String noun()
		{
			String n = name.toLowerCase(Locale.ROOT);
			switch (type)
			{
				case TREE:
				case FRUIT_TREE:
				case CELASTRUS:
				case REDWOOD:
					return n + " tree";
				case BUSH:
					return "poison ivy".equals(n) ? n : n + " bush";
				case ALLOTMENT:
				case FLOWER:
					switch (n)
					{
						case "potato":
						case "tomato":
							return n + "es";
						case "strawberry":
							return "strawberries";
						case "white lily":
							return "white lilies";
						case "onion":
						case "cabbage":
						case "watermelon":
						case "marigold":
						case "nasturtium":
							return n + "s";
						default:
							return n;
					}
				default:
					return n;
			}
		}
	}

	static final class State
	{
		final Crop crop;
		final Growth growth;
		final int stage;

		private State(Crop crop, Growth growth, int stage)
		{
			this.crop = crop;
			this.growth = growth;
			this.stage = stage;
		}
	}

	private static final Map<String, Crop> CROPS = new HashMap<>();
	private static final Map<Integer, Crop> CONTRACTS = new HashMap<>();
	private static final Map<String, State> STATES = new HashMap<>();

	static
	{
		try (InputStream in = GuildCrops.class.getResourceAsStream("guild-crops.txt");
			BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
		{
			String line;
			while ((line = r.readLine()) != null)
			{
				String[] f = line.split("\\|");
				if ("crop".equals(f[0]))
				{
					Crop c = new Crop(f);
					CROPS.put(c.id, c);
					if (c.contract > 0)
					{
						CONTRACTS.put(c.contract, c);
					}
				}
				else if ("state".equals(f[0]))
				{
					int first = Integer.parseInt(f[4]);
					int stage = Integer.parseInt(f[5]);
					for (int i = 0; i < Integer.parseInt(f[6]); i++)
					{
						STATES.put(f[1] + (first + i), new State(CROPS.get(f[2]), Growth.valueOf(f[3]), stage + i));
					}
				}
			}
		}
		catch (IOException e)
		{
			log.warn("Random Maxing: the Farming Guild crop list could not be read", e);
		}
	}

	private GuildCrops()
	{
	}

	/** What's in a patch, or null when it's empty (or only weeds). */
	static State state(Patch p, int value)
	{
		return STATES.get(p.type.name() + value);
	}

	/** The crop a contract asks for, or null. */
	static Crop contract(int value)
	{
		return CONTRACTS.get(value);
	}
}
