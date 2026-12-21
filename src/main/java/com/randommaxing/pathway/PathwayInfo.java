package com.randommaxing.pathway;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.Skill;

/** The settings each pathway uses, as short "name: value" lines for the Pathways tab. */
public final class PathwayInfo
{
	private PathwayInfo()
	{
	}

	/** Milestone, Completionist and Next Level set their own objective type. */
	public static boolean ownKind(PathwayId id)
	{
		return id == PathwayId.MILESTONE || id == PathwayId.COMPLETIONIST || id == PathwayId.NEXT_LEVEL;
	}

	/** Pathways whose skills-per-objective you choose (the others fix their own count). */
	public static boolean freeCount(PathwayId id)
	{
		return id != PathwayId.DUOS && id != PathwayId.TRIOS && id != PathwayId.MARATHON
			&& id != PathwayId.ROGUE && id != PathwayId.BOSS && !id.isClogPath();
	}

	public static List<String> settingsSummary(PathwayId id, PathwaySettings s)
	{
		List<String> out = new ArrayList<>();
		if (id == PathwayId.SKILLING_CLOGS)
		{
			return out; // its choices are the clog ones, shown by the panel
		}
		if (id == PathwayId.SKILLING_CLOGS_XP)
		{
			out.add("Backup XP type: " + s.kind);
			out.add("Difficulty: " + s.difficulty.shortName());
			return out;
		}
		if (!ownKind(id))
		{
			out.add("Objective type: " + s.kind);
		}
		if (id != PathwayId.NEXT_LEVEL)
		{
			out.add("Difficulty: " + s.difficulty.shortName());
		}
		switch (id)
		{
			case HARMONIZED:
				out.add("Balance threshold: " + s.harmonizedThreshold + "%");
				out.add("Randomness: " + s.harmonizedRandomness + "%");
				break;
			case REVERSE:
				out.add("Balance threshold: " + s.harmonizedThreshold + "%");
				break;
			case WEIGHTED:
				out.add("Weighting strength: " + s.weightedStrength);
				break;
			case DEPENDENCY:
				out.add("Follow a link: " + s.dependencyFollowChance + "%");
				out.add("Groups: " + s.dependencyGroups.stream()
					.map(g -> g.stream().map(Skill::getName).collect(Collectors.joining(">")))
					.collect(Collectors.joining("; ")));
				break;
			case MILESTONE:
				out.add("Milestones: " + join(s.milestones));
				out.add("Type: " + (s.kind == ObjectiveKind.RANDOM_MILESTONE ? "random future milestone" : "next milestone"));
				break;
			case COMPLETIONIST:
				out.add("Gates (milestones): " + join(s.milestones));
				out.add("Challenge chance: " + s.completionistChallengeChance + "%");
				break;
			case BRACKETS:
				out.add("Brackets: " + join(s.brackets));
				break;
			case ROGUE:
				out.add("Skip penalty: " + (s.rogueSkipPenalty ? "+" + s.rogueSkipPenaltyPercent + "% each" : "off"));
				out.add("Modifiers: " + (s.rogueModifiers ? "on" : "off") + ", ELITE " + s.rogueEliteChance + "%");
				break;
			case BOSS:
				out.add("Size: x" + s.bossMultiplier + ", chain " + s.bossChainLength + " to defeat");
				break;
			case SEASONAL:
				out.add("Chapters: 40 / 60 / 80 / 92 / 99");
				break;
			default:
				break;
		}
		if (id == PathwayId.HARMONIZED || id == PathwayId.WEIGHTED || id == PathwayId.REVERSE
			|| id == PathwayId.CATCH_UP || id == PathwayId.SEASONAL)
		{
			out.add("Progress from: " + s.baseline);
		}
		if (freeCount(id))
		{
			out.add("Skills per assignment: " + (s.kind == ObjectiveKind.MULTI_SKILL_XP ? s.multiSkillCount : s.skillsPerAssignment));
		}
		return out;
	}

	private static String join(List<Integer> levels)
	{
		return levels.stream().map(String::valueOf).collect(Collectors.joining(", "));
	}
}
