package com.randommaxing.harvest;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;

/** What you can harvest. Names are saved, so keep them. */
public enum Produce
{
	GUAM(Group.HERB, "Guam", 199, 12.5, 11),
	MARRENTILL(Group.HERB, "Marrentill", 201, 15, 13.5),
	TARROMIN(Group.HERB, "Tarromin", 203, 18, 16),
	HARRALANDER(Group.HERB, "Harralander", 205, 24, 21.5),
	RANARR(Group.HERB, "Ranarr", 207, 30.5, 27),
	TOADFLAX(Group.HERB, "Toadflax", 3049, 38.5, 34),
	IRIT(Group.HERB, "Irit", 209, 48.5, 43),
	AVANTOE(Group.HERB, "Avantoe", 211, 61.5, 54.5),
	KWUARM(Group.HERB, "Kwuarm", 213, 78, 69),
	HUASCA(Group.HERB, "Huasca", 30094, 110, 86.5),
	SNAPDRAGON(Group.HERB, "Snapdragon", 3051, 98.5, 87.5),
	CADANTINE(Group.HERB, "Cadantine", 215, 120, 106.5),
	LANTADYME(Group.HERB, "Lantadyme", 2485, 151.5, 134.5),
	DWARF_WEED(Group.HERB, "Dwarf weed", 217, 192, 170.5),
	TORSTOL(Group.HERB, "Torstol", 219, 224.5, 199.5),
	POTATOES(Group.ALLOTMENT, "Potatoes", 1942),
	ONIONS(Group.ALLOTMENT, "Onions", 1957),
	CABBAGES(Group.ALLOTMENT, "Cabbages", 1965),
	TOMATOES(Group.ALLOTMENT, "Tomatoes", 1982),
	SWEETCORN(Group.ALLOTMENT, "Sweetcorn", 5986),
	STRAWBERRIES(Group.ALLOTMENT, "Strawberries", 5504),
	WATERMELONS(Group.ALLOTMENT, "Watermelons", 5982),
	SNAPE_GRASS(Group.ALLOTMENT, "Snape grass", 231),
	MARIGOLDS(Group.FLOWER, "Marigolds", 6010),
	ROSEMARY(Group.FLOWER, "Rosemary", 6014),
	NASTURTIUMS(Group.FLOWER, "Nasturtiums", 6012),
	WOAD_LEAVES(Group.FLOWER, "Woad leaves", 1793),
	LIMPWURT_ROOTS(Group.FLOWER, "Limpwurt roots", 225),
	WHITE_LILIES(Group.FLOWER, "White lilies", 22932),
	REDBERRIES(Group.BUSH, "Redberries", 1951),
	CADAVA_BERRIES(Group.BUSH, "Cadava berries", 753),
	DWELLBERRIES(Group.BUSH, "Dwellberries", 2126),
	JANGERBERRIES(Group.BUSH, "Jangerberries", 247),
	WHITE_BERRIES(Group.BUSH, "White berries", 239),
	POISON_IVY_BERRIES(Group.BUSH, "Poison ivy berries", 6018),
	CACTUS_SPINES(Group.CACTUS, "Cactus spines", 6016),
	POTATO_CACTI(Group.CACTUS, "Potato cacti", 3138),
	COOKING_APPLES(Group.FRUIT, "Cooking apples", 1955),
	BANANAS(Group.FRUIT, "Bananas", 1963),
	ORANGES(Group.FRUIT, "Oranges", 2108),
	CURRY_LEAVES(Group.FRUIT, "Curry leaves", 5970),
	PINEAPPLES(Group.FRUIT, "Pineapples", 2114),
	PAPAYAS(Group.FRUIT, "Papayas", 5972),
	COCONUTS(Group.FRUIT, "Coconuts", 5974),
	DRAGONFRUIT(Group.FRUIT, "Dragonfruit", 22929),
	CALQUAT_FRUIT(Group.FRUIT, "Calquat fruit", 5980),
	BARLEY(Group.HOPS, "Barley", 6006),
	HAMMERSTONE_HOPS(Group.HOPS, "Hammerstone hops", 5994),
	ASGARNIAN_HOPS(Group.HOPS, "Asgarnian hops", 5996),
	JUTE_FIBRE(Group.HOPS, "Jute fibre", 5931),
	YANILLIAN_HOPS(Group.HOPS, "Yanillian hops", 5998),
	KRANDORIAN_HOPS(Group.HOPS, "Krandorian hops", 6000),
	WILDBLOOD_HOPS(Group.HOPS, "Wildblood hops", 6002),
	GRAPES(Group.OTHER, "Grapes", 1987),
	ZAMORAK_GRAPES(Group.OTHER, "Zamorak grapes", 20749),
	GIANT_SEAWEED(Group.OTHER, "Giant seaweed", 21504),
	MUSHROOMS(Group.OTHER, "Mushrooms", 6004),
	NIGHTSHADE(Group.OTHER, "Nightshade", 2398),
	CELASTRUS_BARK(Group.OTHER, "Celastrus bark", 22935),
	COMPOST(Group.COMPOST, "Compost", 6032),
	SUPERCOMPOST(Group.COMPOST, "Supercompost", 6034),
	ULTRACOMPOST(Group.COMPOST, "Ultracompost", 21483);

	@RequiredArgsConstructor
	public enum Group
	{
		HERB("Herbs"), ALLOTMENT("Allotments"), FLOWER("Flowers"), BUSH("Bushes"), CACTUS("Cactus"), FRUIT("Fruit trees"),
		HOPS("Hops"), OTHER("Other crops"), COMPOST("Compost buckets");

		public final String label;
	}

	private static final Map<Integer, Produce> BY_ITEM = new HashMap<>();

	static
	{
		for (Produce p : values())
		{
			BY_ITEM.put(p.itemId, p);
		}
	}

	public final Group group;
	public final String label;
	public final int itemId;
	/** Herbs: Farming XP for one, and the planting XP that is paid with the last one. */
	private final double xp;
	private final double plantXp;

	Produce(Group group, String label, int itemId)
	{
		this(group, label, itemId, 0, 0);
	}

	Produce(Group group, String label, int itemId, double xp, double plantXp)
	{
		this.group = group;
		this.label = label;
		this.itemId = itemId;
		this.xp = xp;
		this.plantXp = plantXp;
	}

	public static Produce ofItem(int itemId)
	{
		return BY_ITEM.get(itemId);
	}

	/** An XP drop is one of this herb, the last one of a patch included. */
	boolean isOne(int gained)
	{
		// A point of slack for the last one: sources differ by half a point on planting XP.
		return within(gained, xp, 0) || within(gained, xp + plantXp, 1);
	}

	/** The farmer's outfit adds up to 2.5%, and drops are rounded either way. */
	private static boolean within(int gained, double xp, int slack)
	{
		return gained >= Math.floor(xp) - slack && gained <= Math.ceil(xp * 1.025);
	}

	/** The herb an XP drop is for, or null. One herb's own XP wins over another's last one. */
	static Produce herb(int gained)
	{
		Produce last = null;
		for (Produce p : values())
		{
			if (p.group == Group.HERB && within(gained, p.xp, 0))
			{
				return p;
			}
			if (p.group == Group.HERB && last == null && p.isOne(gained))
			{
				last = p;
			}
		}
		return last;
	}
}
