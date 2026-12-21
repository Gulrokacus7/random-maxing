package com.randommaxing;

import com.randommaxing.engine.Difficulty;
import com.randommaxing.engine.FixedIncrement;
import com.randommaxing.engine.RandomizationMode;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

/** Every setting is edited on the panel's Settings or Paths tab, so they're hidden from RuneLite's settings page. */
@ConfigGroup(RandomMaxingConfig.GROUP)
public interface RandomMaxingConfig extends Config
{
	String GROUP = "randommaxing";
	/** Per-skill toggle keys are this prefix + the skill's display name, e.g. "enableAgility". */
	String SKILL_KEY_PREFIX = "enable";

	String NOTE = "Most settings are in the Random Maxing side panel (the dice icon), under the Settings tab.";

	@ConfigItem(keyName = "settingsNote", name = "Note", position = 0, description = NOTE)
	default String settingsNote()
	{
		return NOTE;
	}

	@ConfigItem(keyName = "openSettingsTab", name = "Open the Settings tab", position = 1,
		description = "Click to open the settings in the side panel")
	default boolean openSettingsTab()
	{
		return false;
	}

	// Parts of the Settings tab's fine-tuning: SettingsView.FINE has their titles.

	String xpSection = "xp";
	String levelSection = "levels";
	String mixedSection = "mixed";
	String challengeSection = "challenges";
	String selectionSection = "selection";
	String pathwayObjectiveSection = "pathwayObjectives";
	String clogSection = "clogSection";
	String clogObjectiveSection = "clogObjectiveSection";
	String pathwayRuleSection = "pathwayRules";

	// ---- Objectives ----

	@ConfigItem(keyName = "mode", name = "Randomization mode", position = 0, hidden = true,
		description = "What each objective asks for. Mixed: a mix of the others.")
	default RandomizationMode mode()
	{
		return RandomizationMode.XP_RANGE;
	}

	@ConfigItem(keyName = "difficulty", name = "Difficulty", position = 1, hidden = true,
		description = "How big Random Roll objectives are. The Paths tab shows the XP for each choice.")
	default Difficulty difficulty()
	{
		return Difficulty.CUSTOM;
	}

	@ConfigItem(keyName = "autoNext", name = "Auto-generate next objective", position = 2, hidden = true,
		description = "Assign the next objective as soon as one is completed. Off: press Generate Next Objective in the panel.")
	default boolean autoNext()
	{
		return true;
	}

	@ConfigItem(keyName = "showXpRate", name = "Show XP/hr and time to finish", position = 3, hidden = true,
		description = "Show XP per hour on the current objective (logged-in time) and an estimate of the time left. Applies to every system.")
	default boolean showXpRate()
	{
		return true;
	}

	// ---- XP ----

	@ConfigItem(keyName = "fixedIncrement", name = "Fixed XP increment", position = 0, section = xpSection, hidden = true,
		description = "XP per objective in Fixed XP mode (My own amounts)")
	default FixedIncrement fixedIncrement()
	{
		return FixedIncrement.XP_50K;
	}

	@ConfigItem(keyName = "levelScaledXp", name = "XP by skill level", position = 3, section = xpSection, hidden = true,
		description = "Pathways take XP amounts from the XP table (edit it on the Settings tab), and Random Roll gives smaller ones below level 65. Off: always use your Minimum/Maximum XP.")
	default boolean levelScaledXp()
	{
		return true;
	}

	@Range(min = 1, max = 13_034_431)
	@Units(" xp")
	@ConfigItem(keyName = "minXp", name = "Minimum XP", position = 1, section = xpSection, hidden = true,
		description = "Smallest XP objective in Random XP range mode, Mixed mode and XP challenges (My own amounts)")
	default int minXp()
	{
		return 50_000;
	}

	@Range(min = 1, max = 13_034_431)
	@Units(" xp")
	@ConfigItem(keyName = "maxXp", name = "Maximum XP", position = 2, section = xpSection, hidden = true,
		description = "Largest XP objective in Random XP range mode, Mixed mode and XP challenges (My own amounts)")
	default int maxXp()
	{
		return 250_000;
	}

	@ConfigItem(keyName = "xpTable", name = "XP table", position = 4, hidden = true,
		description = "XP per objective by skill level. Empty: the built-in table.")
	default String xpTable()
	{
		return "";
	}

	// ---- Levels ----

	@Range(min = 1, max = 98)
	@ConfigItem(keyName = "minLevels", name = "Minimum levels", position = 0, section = levelSection, hidden = true,
		description = "Fewest levels in a Random levels objective (My own amounts)")
	default int minLevels()
	{
		return 1;
	}

	@Range(min = 1, max = 98)
	@ConfigItem(keyName = "maxLevels", name = "Maximum levels", position = 1, section = levelSection, hidden = true,
		description = "Most levels in a Random levels objective (My own amounts). Never goes past 99.")
	default int maxLevels()
	{
		return 3;
	}

	// ---- Mixed ----

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "mixedXpWeight", name = "XP objective", position = 0, section = mixedSection, hidden = true,
		description = "Relative chance of a random-XP objective in Mixed mode")
	default int mixedXpWeight()
	{
		return 40;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "mixedLevelWeight", name = "Level objective", position = 1, section = mixedSection, hidden = true,
		description = "Relative chance of a random-levels objective in Mixed mode")
	default int mixedLevelWeight()
	{
		return 30;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "mixedMilestoneWeight", name = "Milestone objective", position = 2, section = mixedSection, hidden = true,
		description = "Relative chance of a next-milestone objective in Mixed mode")
	default int mixedMilestoneWeight()
	{
		return 20;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "mixedChallengeWeight", name = "Special challenge", position = 3, section = mixedSection, hidden = true,
		description = "Relative chance of a special challenge in Mixed mode (needs challenges enabled)")
	default int mixedChallengeWeight()
	{
		return 10;
	}

	// ---- Challenges ----

	@ConfigItem(keyName = "challenges", name = "Enable special challenges", position = 0, section = challengeSection, hidden = true,
		description = "Off by default. Occasionally assign challenges instead: XP in 2 or 3 skills, a level in any 2 skills, or a milestone (which can be as far as 99)")
	default boolean challenges()
	{
		return false;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "challengeChance", name = "Challenge chance", position = 1, section = challengeSection, hidden = true,
		description = "Chance that an objective is a challenge in the non-Mixed modes (Mixed mode uses its own weight)")
	default int challengeChance()
	{
		return 10;
	}

	// ---- Skill selection ----

	@ConfigItem(keyName = "avoidConsecutive", name = "No same skill twice in a row", position = 0, section = selectionSection, hidden = true,
		description = "Never assign the skill that was just assigned (relaxed only if nothing else is eligible)")
	default boolean avoidConsecutive()
	{
		return true;
	}

	@Range(max = 20)
	@ConfigItem(keyName = "recentExclusion", name = "Repeat cooldown", position = 1, section = selectionSection, hidden = true,
		description = "A skill can't come back until this many other assignments have passed. 0 = off.")
	default int recentExclusion()
	{
		return 0;
	}

	@ConfigItem(keyName = "favorLowSkills", name = "Favor low skills", position = 2, section = selectionSection, hidden = true,
		description = "Skills further from 99 are more likely to be picked")
	default boolean favorLowSkills()
	{
		return false;
	}

	@ConfigItem(keyName = "maxedSkills", name = "Include maxed skills", position = 0, hidden = true,
		description = "Keep assigning skills that are already 99: their objectives count XP towards 200M. "
			+ "Applies to Random Roll and every pathway.")
	default MaxedSkills maxedSkills()
	{
		return MaxedSkills.OFF;
	}

	@ConfigItem(keyName = "maxedChosen", name = "Chosen maxed skills", position = 1, hidden = true,
		description = "With 'Only the chosen skills': which 99s stay in rotation (Ctrl-click to pick several)")
	default java.util.Set<SkillOption> maxedChosen()
	{
		return java.util.Collections.emptySet();
	}

	@ConfigItem(keyName = "skillWeights", name = "Skill weights", position = 3, section = selectionSection, hidden = true,
		description = "Optional, e.g. 'Agility:2, Runecraft:0.5'. Unlisted skills weigh 1. 0 means never (unless nothing else is left).")
	default String skillWeights()
	{
		return "";
	}

	// ---- Notifications ----

	@ConfigItem(keyName = "notify", name = "Desktop notification", position = 0, hidden = true,
		description = "Send a RuneLite notification when an objective is completed")
	default boolean notifyOnComplete()
	{
		return true;
	}

	@ConfigItem(keyName = "chatMessage", name = "Chat message", position = 1, hidden = true,
		description = "Post a game chat message for new and completed objectives")
	default boolean chatMessage()
	{
		return true;
	}

	@ConfigItem(keyName = "sound", name = "Completion sound", position = 2, hidden = true,
		description = "Play an in-game sound when an objective is completed")
	default boolean sound()
	{
		return true;
	}

	// ---- Enabled skills (one toggle per skill) ----

	@ConfigItem(keyName = "includeCombat", name = "Include combat skills", position = -1, hidden = true,
		description = "Off: Attack, Strength, Defence, Hitpoints, Ranged and Magic are never assigned (Prayer and Slayer still are). "
			+ "On: they follow their checkboxes below.")
	default boolean includeCombat()
	{
		return false;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Attack", name = "Attack", position = 0, hidden = true,
		description = "Allow Attack objectives")
	default boolean enableAttack()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Defence", name = "Defence", position = 1, hidden = true,
		description = "Allow Defence objectives")
	default boolean enableDefence()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Strength", name = "Strength", position = 2, hidden = true,
		description = "Allow Strength objectives")
	default boolean enableStrength()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Hitpoints", name = "Hitpoints", position = 3, hidden = true,
		description = "Allow Hitpoints objectives")
	default boolean enableHitpoints()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Ranged", name = "Ranged", position = 4, hidden = true,
		description = "Allow Ranged objectives")
	default boolean enableRanged()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Prayer", name = "Prayer", position = 5, hidden = true,
		description = "Allow Prayer objectives")
	default boolean enablePrayer()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Magic", name = "Magic", position = 6, hidden = true,
		description = "Allow Magic objectives")
	default boolean enableMagic()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Cooking", name = "Cooking", position = 7, hidden = true,
		description = "Allow Cooking objectives")
	default boolean enableCooking()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Woodcutting", name = "Woodcutting", position = 8, hidden = true,
		description = "Allow Woodcutting objectives")
	default boolean enableWoodcutting()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Fletching", name = "Fletching", position = 9, hidden = true,
		description = "Allow Fletching objectives")
	default boolean enableFletching()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Fishing", name = "Fishing", position = 10, hidden = true,
		description = "Allow Fishing objectives")
	default boolean enableFishing()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Firemaking", name = "Firemaking", position = 11, hidden = true,
		description = "Allow Firemaking objectives")
	default boolean enableFiremaking()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Crafting", name = "Crafting", position = 12, hidden = true,
		description = "Allow Crafting objectives")
	default boolean enableCrafting()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Smithing", name = "Smithing", position = 13, hidden = true,
		description = "Allow Smithing objectives")
	default boolean enableSmithing()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Mining", name = "Mining", position = 14, hidden = true,
		description = "Allow Mining objectives")
	default boolean enableMining()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Herblore", name = "Herblore", position = 15, hidden = true,
		description = "Allow Herblore objectives")
	default boolean enableHerblore()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Agility", name = "Agility", position = 16, hidden = true,
		description = "Allow Agility objectives")
	default boolean enableAgility()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Thieving", name = "Thieving", position = 17, hidden = true,
		description = "Allow Thieving objectives")
	default boolean enableThieving()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Slayer", name = "Slayer", position = 18, hidden = true,
		description = "Allow Slayer objectives")
	default boolean enableSlayer()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Farming", name = "Farming", position = 19, hidden = true,
		description = "Allow Farming objectives")
	default boolean enableFarming()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Runecraft", name = "Runecraft", position = 20, hidden = true,
		description = "Allow Runecraft objectives")
	default boolean enableRunecraft()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Hunter", name = "Hunter", position = 21, hidden = true,
		description = "Allow Hunter objectives")
	default boolean enableHunter()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Construction", name = "Construction", position = 22, hidden = true,
		description = "Allow Construction objectives")
	default boolean enableConstruction()
	{
		return true;
	}

	@ConfigItem(keyName = SKILL_KEY_PREFIX + "Sailing", name = "Sailing", position = 23, hidden = true,
		description = "Allow Sailing objectives")
	default boolean enableSailing()
	{
		return true;
	}

	// ---- Pathway objectives ----

	@ConfigItem(keyName = "pathwayKind", name = "Objective type", position = 0, section = pathwayObjectiveSection, hidden = true,
		description = "What a pathway objective asks for.")
	default com.randommaxing.pathway.ObjectiveKind pathwayKind()
	{
		return com.randommaxing.pathway.ObjectiveKind.RANDOM_XP;
	}

	@ConfigItem(keyName = "pathwayDifficulty", name = "Pathway difficulty", position = 1, section = pathwayObjectiveSection, hidden = true,
		description = "Makes pathway objectives smaller or bigger. Normal leaves them as they are.")
	default com.randommaxing.pathway.PathwayDifficulty pathwayDifficulty()
	{
		return com.randommaxing.pathway.PathwayDifficulty.CUSTOM;
	}

	@Range(min = 1, max = 98)
	@ConfigItem(keyName = "fixedLevels", name = "Fixed levels", position = 2, section = pathwayObjectiveSection, hidden = true,
		description = "Levels per objective for the Fixed levels type")
	default int fixedLevels()
	{
		return 1;
	}

	@ConfigItem(keyName = "milestones", name = "Milestones", position = 3, section = pathwayObjectiveSection, hidden = true,
		description = "Milestone levels for the Next/Random milestone objective types. 99 is always added.")
	default String milestones()
	{
		return "10, 20, 30, 40, 50, 60, 70, 80, 90, 99";
	}

	@Range(min = 1, max = 3)
	@ConfigItem(keyName = "skillsPerAssignment", name = "Skills per assignment", position = 4, section = pathwayObjectiveSection, hidden = true,
		description = "Skills per objective for pathways that pick freely (2 or 3 replaces the old Duos/Trios). Marathon, Rogue and Boss decide their own count.")
	default int skillsPerAssignment()
	{
		return 1;
	}

	@Range(min = 2, max = 3)
	@ConfigItem(keyName = "multiSkillCount", name = "Multi-skill XP skills", position = 5, section = pathwayObjectiveSection, hidden = true,
		description = "How many skills a Multi-skill XP objective covers")
	default int multiSkillCount()
	{
		return 3;
	}

	// ---- Pathway rules ----

	@ConfigItem(keyName = "baselineMode", name = "Progress measured from", position = 0, section = pathwayRuleSection, hidden = true,
		description = "Normalized progress = (current XP - start) / (99 XP - start). Start is either your XP when the journey began, or 0.")
	default com.randommaxing.pathway.BaselineMode baselineMode()
	{
		return com.randommaxing.pathway.BaselineMode.JOURNEY_START;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "harmonizedThreshold", name = "Balance threshold", position = 1, section = pathwayRuleSection, hidden = true,
		description = "Harmonized / Reverse: skills within this much normalized progress of the lowest (or highest) are candidates")
	default int harmonizedThreshold()
	{
		return 5;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "harmonizedRandomness", name = "Harmonized randomness", position = 2, section = pathwayRuleSection, hidden = true,
		description = "Chance Harmonized picks from the whole lower half instead of only the least-progressed skills")
	default int harmonizedRandomness()
	{
		return 20;
	}

	@Range(max = 10)
	@ConfigItem(keyName = "weightedStrength", name = "Weighting strength", position = 3, section = pathwayRuleSection, hidden = true,
		description = "Weighted Random: 0 = equal chances, higher = lagging skills far more likely")
	default int weightedStrength()
	{
		return 3;
	}

	@ConfigItem(keyName = "dependencyGroups", name = "Skill groups", position = 4, section = pathwayRuleSection, hidden = true,
		description = "Dependency pathway groups, separated by ';', skills in a chain separated by '>'")
	default String dependencyGroups()
	{
		return com.randommaxing.pathway.PathwaySettings.DEFAULT_GROUPS;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "dependencyFollowChance", name = "Follow a link", position = 5, section = pathwayRuleSection, hidden = true,
		description = "Dependency: chance the next skill is related to the last one")
	default int dependencyFollowChance()
	{
		return 70;
	}

	@ConfigItem(keyName = "brackets", name = "Level brackets", position = 6, section = pathwayRuleSection, hidden = true,
		description = "Level Brackets pathway gates. 99 is always added.")
	default String brackets()
	{
		return "50, 60, 70, 80, 90, 99";
	}

	@ConfigItem(keyName = "rogueSkipPenalty", name = "Rogue skip penalty", position = 8, section = pathwayRuleSection, hidden = true,
		description = "Rogue: rerolling/abandoning makes the next objective bigger (stacks up to 3, cleared on completion)")
	default boolean rogueSkipPenalty()
	{
		return true;
	}

	@Range(min = 5, max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "rogueSkipPenaltyPercent", name = "Penalty size", position = 9, section = pathwayRuleSection, hidden = true,
		description = "Rogue: extra size per stacked penalty")
	default int rogueSkipPenaltyPercent()
	{
		return 25;
	}

	@ConfigItem(keyName = "rogueModifiers", name = "Rogue modifiers", position = 10, section = pathwayRuleSection, hidden = true,
		description = "Rogue: random Overcharged (x1.5), Double Down (+1 skill) and Lucky (x0.75) modifiers")
	default boolean rogueModifiers()
	{
		return true;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "rogueEliteChance", name = "Rogue ELITE chance", position = 11, section = pathwayRuleSection, hidden = true,
		description = "Rogue: chance of an ELITE objective (x2.5 size)")
	default int rogueEliteChance()
	{
		return 15;
	}

	@Range(min = 2, max = 10)
	@ConfigItem(keyName = "bossMultiplier", name = "Boss size multiplier", position = 12, section = pathwayRuleSection, hidden = true,
		description = "Boss Mode: how many times bigger boss objectives are")
	default int bossMultiplier()
	{
		return 3;
	}

	@Range(min = 1, max = 20)
	@ConfigItem(keyName = "bossChainLength", name = "Boss chain length", position = 13, section = pathwayRuleSection, hidden = true,
		description = "Boss Mode: boss objectives in a row needed to defeat a boss")
	default int bossChainLength()
	{
		return 5;
	}

	@ConfigItem(keyName = "mixPathways", name = "Mix of All: pathways", position = 14, section = pathwayRuleSection, hidden = true,
		description = "Which pathways Mix of All draws from (Ctrl-click to pick several). None selected = all of them.")
	default java.util.Set<com.randommaxing.pathway.MixPathway> mixPathways()
	{
		return java.util.Collections.emptySet();
	}

	@ConfigItem(keyName = "mixRandomRoll", name = "Mix of All: Random Roll", position = 15, section = pathwayRuleSection, hidden = true,
		description = "Mix of All can also hand a turn to Random Roll, using its own settings")
	default boolean mixRandomRoll()
	{
		return true;
	}

	@ConfigItem(keyName = "clogMaxed", name = "Skilling clogs: maxed skills", position = 16, hidden = true,
		description = "Whether CLog Based Skilling can pick skills that are already 99. Off by default; "
			+ "separate from 'Include maxed skills' (which is about XP).")
	default MaxedSkills clogMaxed()
	{
		return MaxedSkills.OFF;
	}

	@ConfigItem(keyName = "clogMaxedChosen", name = "Skilling clogs: chosen 99s", position = 17, hidden = true,
		description = "With 'Only the chosen skills': which 99s CLog Based Skilling can pick (Ctrl-click to pick several)")
	default java.util.Set<SkillOption> clogMaxedChosen()
	{
		return java.util.Collections.emptySet();
	}

	// ---------------------------------------------------------------- Collection Log

	@ConfigItem(keyName = "collectionLog", name = "Enable Collection Log", position = 0, hidden = true,
		description = "Track your Collection Log in the Log tab and (optionally) get Collection Log objectives")
	default boolean collectionLog()
	{
		return false;
	}

	@ConfigItem(keyName = "skillObjectives", name = "Skill objectives", position = 1, section = clogSection, hidden = true,
		description = "Turn off to use Collection Log tracking without skill objectives. Your skill history and stats are kept.")
	default boolean skillObjectives()
	{
		return true;
	}

	@ConfigItem(keyName = "logMode", name = "Integration mode", position = 2, hidden = true,
		description = "Independent: on its own. Secondary goal: always runs beside your skill objective. Combined: each objective is either kind. Challenge: each skill objective also needs a log one.")
	default com.randommaxing.clog.LogMode logMode()
	{
		return com.randommaxing.clog.LogMode.INDEPENDENT;
	}

	@Range(min = 5, max = 95)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "logCombinedChance", name = "Combined: log chance", position = 3, hidden = true,
		description = "Combined mode: chance each new objective is a Collection Log objective")
	default int logCombinedChance()
	{
		return 25;
	}

	@ConfigItem(keyName = "logNotify", name = "New entry notification", position = 4, hidden = true,
		description = "Desktop notification when a new Collection Log entry is detected")
	default boolean logNotify()
	{
		return true;
	}

	@ConfigItem(keyName = "logChat", name = "New entry chat message", position = 5, hidden = true,
		description = "Chat message with the entry's page and your updated completion")
	default boolean logChat()
	{
		return true;
	}

	@ConfigItem(keyName = "markUnsyncedPages", name = "Mark unsynced pages", position = 7, hidden = true,
		description = "In the game's Collection Log, put a blue dot beside each page Random Maxing hasn't synced yet. "
			+ "Opening a page syncs it.")
	default boolean markUnsyncedPages()
	{
		return true;
	}

	@ConfigItem(keyName = "logTrackPickups", name = "Note unconfirmed pickups", position = 6, section = clogSection, hidden = true,
		description = "List log items you pick up that the game hasn't confirmed as new entries (they never count as confirmed)")
	default boolean logTrackPickups()
	{
		return true;
	}

	@ConfigItem(keyName = "skillClogPets", name = "Pets required for skill log", position = 7, hidden = true,
		description = "Off: pets never come up as goals, but getting one still counts.")
	default boolean skillClogPets()
	{
		return false;
	}

	@ConfigItem(keyName = "skillClogRare", name = "Rare items required for skill log", position = 8, hidden = true,
		description = "Off: very rare clogs (evil chicken outfit, golden tench) never come up as goals, but getting one still counts.")
	default boolean skillClogRare()
	{
		return false;
	}

	@ConfigItem(keyName = "skillClogScope", name = "Skilling clog goal", position = 9, section = clogSection, hidden = true,
		description = "Any clog from the skill, or clogs from one activity at a time (e.g. only Wintertodt).")
	default com.randommaxing.clog.SkillClogScope skillClogScope()
	{
		return com.randommaxing.clog.SkillClogScope.ANY_IN_SKILL;
	}

	@ConfigItem(keyName = "logNewAny", name = "New entry", position = 0, section = clogObjectiveSection, hidden = true,
		description = "Obtain a new Collection Log entry from anything")
	default boolean logNewAny()
	{
		return true;
	}

	@ConfigItem(keyName = "logNewMulti", name = "Several new entries", position = 1, section = clogObjectiveSection, hidden = true,
		description = "Obtain several new entries (counts below)")
	default boolean logNewMulti()
	{
		return true;
	}

	@ConfigItem(keyName = "logMultiCounts", name = "Entry counts", position = 2, section = clogObjectiveSection, hidden = true,
		description = "How many entries 'Several new entries' can ask for, e.g. 3, 5")
	default String logMultiCounts()
	{
		return "3, 5";
	}

	@ConfigItem(keyName = "logNewCategory", name = "New entry in a tab", position = 3, section = clogObjectiveSection, hidden = true,
		description = "Obtain a new boss unique, raid unique, clue reward, minigame reward or Other entry")
	default boolean logNewCategory()
	{
		return true;
	}

	@ConfigItem(keyName = "logNewSkilling", name = "New skilling item", position = 4, section = clogObjectiveSection, hidden = true,
		description = "Obtain a new item from any skilling collection")
	default boolean logNewSkilling()
	{
		return true;
	}

	@ConfigItem(keyName = "logNewPage", name = "New entry from an activity", position = 5, section = clogObjectiveSection, hidden = true,
		description = "Obtain a new entry from one random boss or activity (needs that page synced)")
	default boolean logNewPage()
	{
		return true;
	}

	@ConfigItem(keyName = "logCompletePage", name = "Complete a collection", position = 6, section = clogObjectiveSection, hidden = true,
		description = "Finish one boss or activity collection that's nearly done (needs that page synced)")
	default boolean logCompletePage()
	{
		return true;
	}

	@Range(min = 1, max = 50)
	@ConfigItem(keyName = "logCompletePageMaxMissing", name = "Max items missing", position = 7, section = clogObjectiveSection, hidden = true,
		description = "'Complete a collection' only picks pages missing at most this many items")
	default int logCompletePageMaxMissing()
	{
		return 3;
	}

	@ConfigItem(keyName = "logCompleteCategory", name = "Complete a whole tab", position = 8, section = clogObjectiveSection, hidden = true,
		description = "Finish an entire tab (Bosses, Raids, Clues, Minigames or Other). Very long-term.")
	default boolean logCompleteCategory()
	{
		return false;
	}

	@ConfigItem(keyName = "logBosses", name = "Bosses", position = 9, section = clogObjectiveSection, hidden = true, description = "Use the Bosses tab")
	default boolean logBosses()
	{
		return true;
	}

	@ConfigItem(keyName = "logRaids", name = "Raids", position = 10, section = clogObjectiveSection, hidden = true, description = "Use the Raids tab")
	default boolean logRaids()
	{
		return true;
	}

	@ConfigItem(keyName = "logClues", name = "Clues", position = 11, section = clogObjectiveSection, hidden = true, description = "Use the Clues tab")
	default boolean logClues()
	{
		return true;
	}

	@ConfigItem(keyName = "logMinigames", name = "Minigames", position = 12, section = clogObjectiveSection, hidden = true, description = "Use the Minigames tab")
	default boolean logMinigames()
	{
		return true;
	}

	@ConfigItem(keyName = "logSkilling", name = "Skilling", position = 13, section = clogObjectiveSection, hidden = true,
		description = "Skilling collections wherever they are (Wintertodt, Tempoross, pets...). Follows this switch, not its tab's.")
	default boolean logSkilling()
	{
		return true;
	}

	@ConfigItem(keyName = "logOther", name = "Other / miscellaneous", position = 14, section = clogObjectiveSection, hidden = true,
		description = "Use the Other tab (its skilling pages follow the Skilling toggle)")
	default boolean logOther()
	{
		return true;
	}

	@ConfigItem(keyName = "logExcludedPages", name = "Excluded bosses/activities", position = 15, section = clogObjectiveSection, hidden = true,
		description = "Page names never used for objectives, comma separated, e.g. Corporeal Beast, The Inferno")
	default String logExcludedPages()
	{
		return "";
	}

	// ---- Bonus: timed activities ----

	@ConfigItem(keyName = "bonusOverlay", name = "Progress box in game", position = 4, hidden = true,
		description = "Your progress and bonus objective on the game screen. Right-click to hide it; it hides in combat.")
	default boolean bonusOverlay()
	{
		return true;
	}
	@ConfigItem(keyName = "bonusBox", name = "Bonus in game", position = 5, hidden = true,
		description = "Where a bonus objective shows on the game screen")
	default com.randommaxing.bonus.BonusBoxMode bonusBox()
	{
		return com.randommaxing.bonus.BonusBoxMode.TOGETHER;
	}

	@ConfigItem(keyName = "glowColor", name = "Glow color", position = 6, hidden = true,
		description = "The color a new bonus objective glows in")
	default com.randommaxing.bonus.GlowColor glowColor()
	{
		return com.randommaxing.bonus.GlowColor.GOLD;
	}

	@ConfigItem(keyName = "glowStrength", name = "Glow strength", position = 7, hidden = true,
		description = "How much a new bonus objective stands out")
	default com.randommaxing.bonus.GlowStrength glowStrength()
	{
		return com.randommaxing.bonus.GlowStrength.NORMAL;
	}

	@ConfigItem(keyName = "bonusSoonMinutes", name = "Ready soon note", position = 8, hidden = true,
		description = "While a bonus is on show, also mention runs that will be ready within this many minutes. 0 = off.")
	default int bonusSoonMinutes()
	{
		return 60;
	}

	// Before 1.2 one "bonusEnabled" switch covered both systems; RandomMaxingPlugin moves it to the two switches below.

	@ConfigItem(keyName = "bonusTimedEnabled", name = "Timed activities", position = 0, hidden = true,
		description = "Offer a farm or birdhouse run as a bonus objective whenever one you planted is ready. "
			+ "Never changes your main objective.")
	default boolean bonusTimedEnabled()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusHerbRuns", name = "Herb runs", position = 1, hidden = true,
		description = "Offer herb runs when your herbs are grown")
	default boolean bonusHerbRuns()
	{
		return true;
	}

	@ConfigItem(keyName = "bonusTreeRuns", name = "Tree runs", position = 2, hidden = true,
		description = "Offer tree runs when your trees are grown")
	default boolean bonusTreeRuns()
	{
		return true;
	}

	@ConfigItem(keyName = "bonusFruitTreeRuns", name = "Fruit tree runs", position = 3, hidden = true,
		description = "Offer fruit tree runs when your fruit trees are grown")
	default boolean bonusFruitTreeRuns()
	{
		return true;
	}

	@ConfigItem(keyName = "bonusHespori", name = "Hespori", position = 4, hidden = true,
		description = "Offer Hespori when it's grown (32 hours after planting the seed in the Farming Guild): fight it and plant a new seed")
	default boolean bonusHespori()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusFarmContracts", name = "Farming contracts", position = 4, hidden = true,
		description = "Follow your Farming Guild contract: what to plant, when it's ready, and when to hand it in")
	default boolean bonusFarmContracts()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusGuildPatches", name = "Guild patches", position = 4, hidden = true,
		description = "Remind me when the Farming Guild patches I picked are ready")
	default boolean bonusGuildPatches()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusGuildPatchList", name = "Guild patches to follow", position = 4, hidden = true,
		description = "Which Farming Guild patches to follow")
	default java.util.Set<com.randommaxing.bonus.GuildCrops.Patch> bonusGuildPatchList()
	{
		return com.randommaxing.bonus.GuildPatches.CHOICES;
	}

	@ConfigItem(keyName = "bonusGuildRegrow", name = "Guild patches to follow as they regrow", position = 4, hidden = true,
		description = "Guild patches to bring up each time they're full again, not only when newly grown")
	default java.util.Set<com.randommaxing.bonus.GuildCrops.Patch> bonusGuildRegrow()
	{
		return com.randommaxing.bonus.GuildPatches.REGROWS;
	}

	@ConfigItem(keyName = "bonusContractWithRuns", name = "Farming contracts with my runs", position = 4, hidden = true,
		description = "A contract waits and comes up beside the next farm or birdhouse run")
	default boolean bonusContractWithRuns()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusGuildWithRuns", name = "Guild patches with my runs", position = 4, hidden = true,
		description = "Ready guild patches wait and come up beside the next farm or birdhouse run")
	default boolean bonusGuildWithRuns()
	{
		return true;
	}

	@ConfigItem(keyName = "bonusBirdhouseRuns", name = "Birdhouse runs", position = 4, hidden = true,
		description = "Offer Fossil Island birdhouse runs when your birdhouses are done. Timed from filling a birdhouse with seeds")
	default boolean bonusBirdhouseRuns()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusRunsTogether", name = "Time herbs and birdhouses together", position = 5, hidden = true,
		description = "One reminder when both are ready, instead of one for each")
	default boolean bonusRunsTogether()
	{
		return false;
	}

	@Range(min = 0, max = 10)
	@ConfigItem(keyName = "bonusHerbPatches", name = "Herb patches per run", position = 6, hidden = true,
		description = "0 = learn it: your first run asks for all your herb patches and counts them, and later runs use that count. Or set your own number.")
	default int bonusHerbPatches()
	{
		return 0;
	}

	@Range(min = 0, max = 8)
	@ConfigItem(keyName = "bonusTreePatches", name = "Tree patches per run", position = 7, hidden = true,
		description = "0 = learn it: your first run asks for all your tree patches and counts them, and later runs use that count. Or set your own number.")
	default int bonusTreePatches()
	{
		return 0;
	}

	@Range(min = 0, max = 8)
	@ConfigItem(keyName = "bonusFruitTreePatches", name = "Fruit tree patches per run", position = 8, hidden = true,
		description = "0 = learn it: your first run asks for all your fruit tree patches and counts them, and later runs use that count. Or set your own number.")
	default int bonusFruitTreePatches()
	{
		return 0;
	}

	@Range(min = 0, max = 4)
	@ConfigItem(keyName = "bonusBirdhouses", name = "Birdhouses per run", position = 9, hidden = true,
		description = "0 = learn it: your first run asks for all your birdhouses and counts them, and later runs use that count. Or set your own number.")
	default int bonusBirdhouses()
	{
		return 0;
	}

	@Range(min = 5, max = 120)
	@ConfigItem(keyName = "bonusGroupingMinutes", name = "Same run within (min)", position = 10, hidden = true,
		description = "Patches planted this close together count as one run, ready when its slowest patch is")
	default int bonusGroupingMinutes()
	{
		return 30;
	}

	// ---- Bonus: random challenges ----

	@ConfigItem(keyName = "bonusChallengesEnabled", name = "Random challenges", position = 0, hidden = true,
		description = "Now and then, offer a quest, raid, combat achievement or XP burst as a bonus objective. "
			+ "Never changes your main objective.")
	default boolean bonusChallengesEnabled()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusQuests", name = "Quests", position = 1, hidden = true,
		description = "A specific quest you haven't done and meet the game's listed requirements for")
	default boolean bonusQuests()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusRaids", name = "Raids", position = 2, hidden = true,
		description = "Complete any raid (Chambers of Xeric, Theatre of Blood, Tombs of Amascut)")
	default boolean bonusRaids()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusCombatTasks", name = "Combat achievements", position = 3, hidden = true,
		description = "Complete any combat achievement task")
	default boolean bonusCombatTasks()
	{
		return false;
	}

	@ConfigItem(keyName = "bonusSkillBursts", name = "XP bursts", position = 4, hidden = true,
		description = "Gain a short burst of XP in a random skill")
	default boolean bonusSkillBursts()
	{
		return true;
	}

	@ConfigItem(keyName = "bonusBetween", name = "Roll on a new objective", position = 5, hidden = true,
		description = "Roll for a challenge when a main objective is finished and a new one starts")
	default boolean bonusBetween()
	{
		return true;
	}

	@ConfigItem(keyName = "bonusMidway", name = "Roll at halfway", position = 6, hidden = true,
		description = "Roll for a challenge when the main objective reaches halfway")
	default boolean bonusMidway()
	{
		return true;
	}

	@Range(min = 1, max = 10)
	@ConfigItem(keyName = "bonusChallengeFrequency", name = "How often (1 rare, 10 often)", position = 7,
		hidden = true, description = "1 is rare, 10 is often. Sets how likely a challenge is and how "
			+ "long you wait between them (5: about 1 objective in 4, at most every 20 minutes)")
	default int bonusChallengeFrequency()
	{
		return 5;
	}

	@Range(min = 10, max = 100)
	@Units("%")
	@ConfigItem(keyName = "bonusBurstSize", name = "XP burst size", position = 9, hidden = true,
		description = "Bursts as a percent of the biggest main objective for the skill's level.")
	default int bonusBurstSize()
	{
		return 25;
	}

	@ConfigItem(keyName = "bankLoadouts", name = "Bank loadouts tab", position = 20, hidden = true,
		description = "The dice tab in your bank, with the items for your objective and bonus")
	default boolean bankLoadouts()
	{
		return true;
	}

	@ConfigItem(keyName = "loadoutMain", name = "Objective items", position = 21, hidden = true,
		description = "Show the items for your objective")
	default boolean loadoutMain()
	{
		return true;
	}

	@ConfigItem(keyName = "loadoutBonus", name = "Bonus items", position = 22, hidden = true,
		description = "Show the items for the bonus on show")
	default boolean loadoutBonus()
	{
		return true;
	}

	// ------------------------------------------------------------ Activity alerts

	@ConfigItem(keyName = "alertsOn", name = "Activity alerts", position = 40, hidden = true,
		description = "The ON/OFF switch at the top of the progress box. Only you change it.")
	default boolean alertsOn()
	{
		return false;
	}

	@ConfigItem(keyName = "alertActivities", name = "Alert activities", position = 41, hidden = true,
		description = "The activities that alert you when you stop (comma-separated)")
	default String alertActivities()
	{
		return "MINING,FISHING,WOODCUTTING";
	}

	@ConfigItem(keyName = "alertDelay", name = "Alert after", position = 42, hidden = true,
		description = "How long you must be stopped before the alert")
	default com.randommaxing.alerts.AlertDelay alertDelay()
	{
		return com.randommaxing.alerts.AlertDelay.S5;
	}

	@ConfigItem(keyName = "alertSound", name = "Alert sound", position = 43, hidden = true,
		description = "Play a sound when an activity stops")
	default boolean alertSound()
	{
		return true;
	}

	@ConfigItem(keyName = "alertSoundChoice", name = "Which sound", position = 44, hidden = true,
		description = "The alert sound")
	default com.randommaxing.alerts.AlertSound alertSoundChoice()
	{
		return com.randommaxing.alerts.AlertSound.CHIME;
	}

	@ConfigItem(keyName = "alertVolume", name = "Alert volume", position = 45, hidden = true,
		description = "How loud the alert sound is")
	default com.randommaxing.alerts.AlertVolume alertVolume()
	{
		return com.randommaxing.alerts.AlertVolume.MEDIUM;
	}

	@ConfigItem(keyName = "alertFlash", name = "Alert flash", position = 46, hidden = true,
		description = "Glow the edges of the game screen when an activity stops")
	default boolean alertFlash()
	{
		return true;
	}

	@ConfigItem(keyName = "alertFlashColor", name = "Flash color", position = 47, hidden = true,
		description = "The color of the flash")
	default com.randommaxing.bonus.GlowColor alertFlashColor()
	{
		return com.randommaxing.bonus.GlowColor.GOLD;
	}

	@ConfigItem(keyName = "alertFlashLength", name = "Flash length", position = 48, hidden = true,
		description = "How long the flash lasts")
	default com.randommaxing.alerts.FlashLength alertFlashLength()
	{
		return com.randommaxing.alerts.FlashLength.MEDIUM;
	}

	@ConfigItem(keyName = "alertFlashStrength", name = "Flash strength", position = 49, hidden = true,
		description = "How strong the flash is")
	default com.randommaxing.alerts.FlashStrength alertFlashStrength()
	{
		return com.randommaxing.alerts.FlashStrength.SUBTLE;
	}

	@ConfigItem(keyName = "alertOnlyUnfocused", name = "Only when RuneLite isn't focused", position = 50, hidden = true,
		description = "No alerts while RuneLite is the active window")
	default boolean alertOnlyUnfocused()
	{
		return false;
	}
}
