package com.randommaxing.model;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * State one pathway keeps between objectives, stored per pathway so switching never loses it.
 * Each pathway uses only the fields it needs.
 */
public class PathwayData
{
	/** Skill Rotation / Seasonal: skills still owed an objective this rotation. */
	private List<String> rotationRemaining;
	@Getter
	@Setter
	private int rotationsCompleted;
	/** Skill Marathon: the skill being taken to 99. */
	@Getter
	@Setter
	private String marathonSkill;
	@Getter
	@Setter
	private int marathonsCompleted;
	/** Rogue: stacked skip penalties (each makes the next objective bigger). */
	@Getter
	@Setter
	private int roguePenalty;
	/** Boss: consecutive completions toward the next boss defeat, and defeats so far. */
	@Getter
	@Setter
	private int bossChain;
	@Getter
	@Setter
	private int bossDefeats;
	/** Seasonal: completion time of each chapter (index = chapter), 0 = not done. */
	private List<Long> chapterCompletedAt;

	/** Next Level: skills rerolled since the last finished objective. */
	private List<String> skipped;

	/** Independent copy, read without triggering lazy list creation on this object. */
	public PathwayData copy()
	{
		PathwayData c = new PathwayData();
		c.rotationRemaining = rotationRemaining == null ? null : new ArrayList<>(rotationRemaining);
		c.rotationsCompleted = rotationsCompleted;
		c.marathonSkill = marathonSkill;
		c.marathonsCompleted = marathonsCompleted;
		c.roguePenalty = roguePenalty;
		c.bossChain = bossChain;
		c.bossDefeats = bossDefeats;
		c.chapterCompletedAt = chapterCompletedAt == null ? null : new ArrayList<>(chapterCompletedAt);
		c.skipped = skipped == null ? null : new ArrayList<>(skipped);
		return c;
	}

	public List<String> getRotationRemaining()
	{
		if (rotationRemaining == null)
		{
			rotationRemaining = new ArrayList<>();
		}
		return rotationRemaining;
	}

	public List<String> getSkipped()
	{
		if (skipped == null)
		{
			skipped = new ArrayList<>();
		}
		return skipped;
	}

	public List<Long> getChapterCompletedAt()
	{
		if (chapterCompletedAt == null)
		{
			chapterCompletedAt = new ArrayList<>();
		}
		return chapterCompletedAt;
	}
}
