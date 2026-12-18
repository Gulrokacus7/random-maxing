package com.randommaxing.clog;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/**
 * The game's per-page "collection completed" flags (varbits COLLECTION_*_COMPLETED), which arrive at
 * login without opening the Collection Log. Each of the 126 flags was matched to its page from the
 * game cache (one flag per page, none shared); a page added by a later update simply has no flag
 * here and relies on syncing.
 */
public final class PageFlags
{
	private static final Map<Integer, String> FLAGS = new HashMap<>();

	static
	{
		flag(6642, "Phantom Muspah");
		flag(9595, "Scurrius");
		flag(9989, "Moons of Peril");
		flag(9990, "Fortis Colosseum");
		flag(9991, "Hunter Guild");
		flag(10941, "Tormented Demons");
		flag(11009, "Araxxor");
		flag(11287, "Mastering Mixology");
		flag(11288, "Amoxliatl");
		flag(11289, "The Hueycoatl");
		flag(11414, "Colossal Wyrm Agility");
		flag(11963, "Abyssal Sire");
		flag(11964, "Barrows Chests");
		flag(11965, "Bryophyta");
		flag(11966, "Callisto and Artio");
		flag(11967, "Cerberus");
		flag(11968, "Chaos Elemental");
		flag(11969, "Chaos Fanatic");
		flag(11970, "Commander Zilyana");
		flag(11971, "Corporeal Beast");
		flag(11972, "Crazy Archaeologist");
		flag(11973, "Dagannoth Kings");
		flag(11974, "General Graardor");
		flag(11975, "Giant Mole");
		flag(11976, "Grotesque Guardians");
		flag(11977, "Kalphite Queen");
		flag(11978, "King Black Dragon");
		flag(11979, "Kraken");
		flag(11980, "Kree'arra");
		flag(11981, "K'ril Tsutsaroth");
		flag(11982, "Obor");
		flag(11983, "Scorpia");
		flag(11984, "Skotizo");
		flag(11985, "Thermonuclear Smoke Devil");
		flag(11986, "The Inferno");
		flag(11987, "The Fight Caves");
		flag(11988, "Venenatis and Spindel");
		flag(11989, "Vet'ion and Calvar'ion");
		flag(11990, "Vorkath");
		flag(11991, "Wintertodt");
		flag(11992, "Zalcano");
		flag(11993, "Zulrah");
		flag(11994, "Theatre of Blood");
		flag(11995, "Chambers of Xeric");
		flag(11996, "Beginner Treasure Trails");
		flag(11997, "Easy Treasure Trails");
		flag(11998, "Medium Treasure Trails");
		flag(11999, "Hard Treasure Trails");
		flag(12000, "Elite Treasure Trails");
		flag(12001, "Master Treasure Trails");
		flag(12002, "Shared Treasure Trail Rewards");
		flag(12003, "Castle Wars");
		flag(12004, "Magic Training Arena");
		flag(12005, "Barbarian Assault");
		flag(12006, "Shades of Mort'ton");
		flag(12007, "Pest Control");
		flag(12008, "Temple Trekking");
		flag(12009, "Fishing Trawler");
		flag(12010, "Gnome Restaurant");
		flag(12011, "Hallowed Sepulchre");
		flag(12012, "Rogues' Den");
		flag(12013, "Trouble Brewing");
		flag(12014, "Tithe Farm");
		flag(12015, "Mahogany Homes");
		flag(12016, "Revenants");
		flag(12017, "Glough's Experiments");
		flag(12018, "Slayer");
		flag(12019, "Champion's Challenge");
		flag(12020, "Skilling Pets");
		flag(12021, "Motherlode Mine");
		flag(12022, "Shayzien Armour");
		flag(12023, "Cyclopes");
		flag(12024, "Elder Chaos Druids");
		flag(12025, "Miscellaneous");
		flag(12026, "All Pets");
		flag(12027, "TzHaar");
		flag(12028, "Chompy Bird Hunting");
		flag(12029, "Random Events");
		flag(12030, "Alchemical Hydra");
		flag(12031, "Sarachnis");
		flag(12032, "Aerial Fishing");
		flag(12033, "Hespori");
		flag(12034, "Creature Creation");
		flag(12035, "Rooftop Agility");
		flag(12036, "Fossil Island Notes");
		flag(12037, "My Notes");
		flag(12038, "The Gauntlet");
		flag(12039, "The Nightmare");
		flag(12040, "Monkey Backpacks");
		flag(12041, "Last Man Standing");
		flag(12042, "Volcanic Mine");
		flag(12043, "Brimhaven Agility Arena");
		flag(12044, "Hard Treasure Trails (Rare)");
		flag(12045, "Elite Treasure Trails (Rare)");
		flag(12046, "Master Treasure Trails (Rare)");
		flag(12047, "Soul Wars");
		flag(12048, "Shooting Stars");
		flag(12049, "Tempoross");
		flag(12129, "Camdozaal");
		flag(13191, "Nex");
		flag(13785, "Guardians of the Rift");
		flag(13957, "Giants' Foundry");
		flag(14475, "Tombs of Amascut");
		flag(14953, "Forestry");
		flag(15251, "Duke Sucellus");
		flag(15252, "The Whisperer");
		flag(15253, "The Leviathan");
		flag(15254, "Vardorvis");
		flag(15457, "Maggot King");
		flag(15458, "The Fractured Archive");
		flag(15752, "The Mad Angel");
		flag(16085, "Royal Titans");
		flag(16254, "Yama");
		flag(16559, "Deranged Archaeologist");
		flag(16609, "Scroll Cases");
		flag(16947, "Prison of R\u00e6un");
		flag(17794, "Doom of Mokhaiotl");
		flag(17795, "Vale Totems");
		flag(18183, "Shellbane Gryphon");
		flag(18184, "Lost Schematics");
		flag(18185, "Ocean Encounters");
		flag(18186, "Sea Treasures");
		flag(18187, "Barracuda Trials");
		flag(18188, "Boat Paints");
		flag(18189, "Sailing Miscellaneous");
		flag(20100, "Brutus");
	}

	private static void flag(int varbit, String page)
	{
		FLAGS.put(varbit, page);
	}

	private PageFlags()
	{
	}

	public static boolean isFlag(int varbitId)
	{
		return FLAGS.containsKey(varbitId);
	}

	public static Map<Integer, String> all()
	{
		return Collections.unmodifiableMap(FLAGS);
	}

	/** Pages whose flag is set (1 = completed), read through {@code varbits}. */
	public static Set<String> completed(IntUnaryOperator varbits)
	{
		Set<String> out = new HashSet<>();
		for (Map.Entry<Integer, String> e : FLAGS.entrySet())
		{
			if (varbits.applyAsInt(e.getKey()) == 1)
			{
				out.add(e.getValue());
			}
		}
		return out;
	}
}
