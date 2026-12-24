package com.randommaxing.ui;

import com.randommaxing.bonus.BonusKind;
import com.randommaxing.bonus.RunType;
import com.randommaxing.clog.LogMode;
import com.randommaxing.clog.SkillClogScope;
import java.util.*;

/** Choices on the first-run setup card (also shown again after "Delete all my data"). */
public final class FirstRun
{
	/** Pathway id, or null for Random Roll. */
	public String pathway;
	public PathSetup setup = new PathSetup();
	public boolean collectionLog;
	public boolean notify = true;
	public boolean chatMessage = true;
	public boolean sound = true;
	public boolean progressBox = true;
	public LogMode logMode = LogMode.INDEPENDENT;
	public boolean markPages = true;
	public SkillClogScope clogScope = SkillClogScope.ANY_IN_SKILL;
	public boolean clogPets;
	public boolean clogRare;
	/** Bonus timed activities (farm and birdhouse runs). */
	public boolean timedEnabled;
	/** Bonus random challenges (quests, raids, combat achievements, XP bursts). */
	public boolean challengesEnabled;
	/** Random challenges: how often, 1 (rare) to 10 (often). */
	public int challengeFrequency = 5;
	/** Timed activities: count the runs as ready now instead of waiting for the first planting. */
	public boolean startRunsNow = true;
	/** Patches (or birdhouses) you do per run; 0 = not sure, count my first run. */
	public Map<RunType, Integer> patches = new EnumMap<>(RunType.class);
	/** The patches ticked in setup (only for showing the lists again; the count is what's saved). */
	public Map<RunType, Set<String>> patchNames =
		new EnumMap<>(RunType.class);
	public Set<BonusKind> bonusKinds = EnumSet.noneOf(BonusKind.class);

	public FirstRun copy()
	{
		FirstRun c = new FirstRun();
		c.pathway = pathway;
		c.setup = setup.copy();
		c.collectionLog = collectionLog;
		c.notify = notify;
		c.chatMessage = chatMessage;
		c.sound = sound;
		c.progressBox = progressBox;
		c.logMode = logMode;
		c.markPages = markPages;
		c.clogScope = clogScope;
		c.clogPets = clogPets;
		c.clogRare = clogRare;
		c.timedEnabled = timedEnabled;
		c.challengesEnabled = challengesEnabled;
		c.challengeFrequency = challengeFrequency;
		c.startRunsNow = startRunsNow;
		c.patches = new EnumMap<>(RunType.class);
		c.patches.putAll(patches);
		c.patchNames = new EnumMap<>(RunType.class);
		for (Map.Entry<RunType, Set<String>> e : patchNames.entrySet())
		{
			c.patchNames.put(e.getKey(), new LinkedHashSet<>(e.getValue()));
		}
		c.bonusKinds = bonusKinds.isEmpty() ? EnumSet.noneOf(BonusKind.class)
			: EnumSet.copyOf(bonusKinds);
		return c;
	}
}
