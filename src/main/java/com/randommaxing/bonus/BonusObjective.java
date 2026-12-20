package com.randommaxing.bonus;

import com.randommaxing.engine.Skills;
import java.util.Map;
import net.runelite.api.Skill;

/** An optional extra objective shown alongside the main one. It never affects the main objective. */
public class BonusObjective
{
	private BonusKind kind;
	private BonusTrigger trigger;
	private String title;
	/** Patches to plant (runs). */
	private int required;
	private int done;
	/** Herb + birdhouse run: the birdhouse part. */
	private int required2;
	private int done2;
	/** Skill bursts. */
	private String skill;
	private int startXp;
	private int targetXp;
	private long offeredAt;
	/** Stable id, so a bonus can never pay out twice (old saves get one on load). */
	private String id;
	/** Quests: the RuneLite quest id and its name. */
	private int questId = -1;
	private String questName;
	/** XP bursts: false while queued, so the XP counts from when it is shown. */
	private boolean started;
	/** Last planting counted (for runs where your patch count isn't known yet). */
	private long lastPlantAt;
	/** Same, for the second part (birdhouses in a herb + birdhouse run). */
	private long lastPlantAt2;

	/** Farming contracts: the crop asked for, and whether it's ready to hand in. */
	private String crop;
	private boolean handIn;

	/** Farming Guild patches: the ones still to do, and the ones done. */
	private java.util.List<String> guildLeft;
	private java.util.List<String> guildDone;

	/** A run with an unknown patch count finishes this long after your last planting. */
	public static final long LEARN_FINISH_MS = 10 * 60_000L;

	private static final java.util.concurrent.atomic.AtomicLong SEQ = new java.util.concurrent.atomic.AtomicLong();

	public BonusObjective()
	{
	}

	public static BonusObjective run(BonusKind kind, BonusTrigger trigger, int patches, long now)
	{
		BonusObjective b = new BonusObjective();
		b.kind = kind;
		b.trigger = trigger;
		b.required = Math.max(0, patches);
		b.title = kind.getRun().getDisplayName() + ": " + what(kind.getRun(), b.required);
		b.offeredAt = now;
		b.id = newId(kind(b), now);
		return b;
	}

	/** Herb run and birdhouse run together. */
	public static BonusObjective farmAndBirdhouse(BonusTrigger trigger, int patches, int birdhouses, long now)
	{
		BonusObjective b = new BonusObjective();
		b.kind = BonusKind.FARM_AND_BIRDHOUSE;
		b.trigger = trigger;
		b.required = Math.max(0, patches);
		b.required2 = Math.max(0, birdhouses);
		b.title = "Herb + birdhouse run: " + what(RunType.HERB, b.required) + " and " + what(RunType.BIRDHOUSE, b.required2);
		b.offeredAt = now;
		b.id = newId(kind(b), now);
		return b;
	}

	/**
	 * A herb run or a birdhouse run already under way becomes the two together, keeping what's been done.
	 * {@code other} is the other run if it was open too, else null.
	 */
	static BonusObjective join(BonusObjective one, BonusObjective other, int patches, int birdhouses, long now)
	{
		BonusObjective herbs = one.kind == BonusKind.HERB_RUN ? one : other;
		BonusObjective birds = one.kind == BonusKind.BIRDHOUSE_RUN ? one : other;
		BonusObjective b = farmAndBirdhouse(one.trigger, herbs != null ? herbs.required : patches,
			birds != null ? birds.required : birdhouses, now);
		if (herbs != null)
		{
			b.done = herbs.done;
			b.lastPlantAt = herbs.lastPlantAt;
		}
		if (birds != null)
		{
			b.done2 = birds.done;
			b.lastPlantAt2 = birds.lastPlantAt;
		}
		b.started = one.started;
		return b;
	}

	/** A farming contract at its current step. */
	static BonusObjective contract(FarmContract.Status c, long now)
	{
		BonusObjective b = new BonusObjective();
		b.kind = BonusKind.FARM_CONTRACT;
		b.trigger = BonusTrigger.READY;
		b.required = 1;
		b.offeredAt = now;
		b.id = newId(b.kind, now);
		b.contractStep(c);
		return b;
	}

	/** Farming Guild patches that are ready. */
	static BonusObjective guildPatches(java.util.List<String> ready, long now)
	{
		BonusObjective b = new BonusObjective();
		b.kind = BonusKind.GUILD_PATCHES;
		b.trigger = BonusTrigger.READY;
		b.offeredAt = now;
		b.id = newId(b.kind, now);
		b.guildLeft = new java.util.ArrayList<>();
		b.guildDone = new java.util.ArrayList<>();
		b.guildAdd(ready);
		return b;
	}

	/** The patches still to do (a copy). */
	java.util.List<String> guildLeft()
	{
		return guildLeft == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(guildLeft);
	}

	void guildAdd(java.util.List<String> ready)
	{
		for (String p : ready)
		{
			if (!guildLeft.contains(p) && !guildDone.contains(p))
			{
				guildLeft.add(p);
			}
		}
		guildCount();
	}

	void guildDone(String p)
	{
		guildLeft.remove(p);
		guildDone.add(p);
		guildCount();
	}

	void guildDrop(String p)
	{
		guildLeft.remove(p);
		guildCount();
	}

	private void guildCount()
	{
		done = guildDone.size();
		required = done + guildLeft.size();
		java.util.List<String> names = new java.util.ArrayList<>();
		for (String p : guildLeft.isEmpty() ? guildDone : guildLeft)
		{
			names.add(GuildPatches.name(GuildCrops.Patch.valueOf(p)));
		}
		title = "Farming Guild patches: " + String.join(", ", names);
	}

	void contractStep(FarmContract.Status c)
	{
		crop = c.crop;
		handIn = c.step == FarmContract.Step.HAND_IN;
		title = "Farming contract: " + c.text;
	}

	void contractHandedIn()
	{
		done = required;
		title = "Farming contract" + (crop == null ? "" : " (" + crop + ")");
	}

	boolean isHandIn()
	{
		return handIn;
	}

	/** "plant 5 herb patches", or "plant all your herb patches" when the count isn't known yet. */
	private static String what(RunType t, int n)
	{
		if (t == RunType.HESPORI)
		{
			return "fight it and plant a new seed";
		}
		boolean bird = t == RunType.BIRDHOUSE;
		String noun = bird ? "birdhouse" : t == RunType.HERB ? "herb patch" : t == RunType.TREE ? "tree patch" : "fruit tree patch";
		String plural = bird ? "birdhouses" : noun + "es";
		String verb = bird ? "set " : "plant ";
		return n <= 0 ? verb + "all your " + plural : verb + n + " " + (n == 1 ? noun : plural);
	}

	/** Brings a run's counts down to what's possible (4 birdhouses, 10 herb patches...) and retitles it. */
	void capPatches()
	{
		if (runs().isEmpty())
		{
			return;
		}
		RunType first = kind == BonusKind.FARM_AND_BIRDHOUSE ? RunType.HERB : kind.getRun();
		int a = Math.min(required, BonusSettings.max(first));
		int b = kind == BonusKind.FARM_AND_BIRDHOUSE ? Math.min(required2, BonusSettings.max(RunType.BIRDHOUSE)) : required2;
		if (a == required && b == required2)
		{
			return;
		}
		required = a;
		required2 = b;
		title = kind == BonusKind.FARM_AND_BIRDHOUSE
			? "Herb + birdhouse run: " + what(RunType.HERB, required) + " and " + what(RunType.BIRDHOUSE, required2)
			: kind.getRun().getDisplayName() + ": " + what(kind.getRun(), required);
	}

	/** This run's count for {@code t} isn't known yet. */
	public boolean unknown(RunType t)
	{
		if (kind == BonusKind.FARM_AND_BIRDHOUSE)
		{
			return t == RunType.BIRDHOUSE ? required2 <= 0 : required <= 0;
		}
		return kind.getRun() == t && required <= 0;
	}

	/** Counting up: the patch count isn't known yet for at least one part. */
	public boolean isLearning()
	{
		return getCategory() == BonusCategory.TIMED && (required <= 0 || (kind == BonusKind.FARM_AND_BIRDHOUSE && required2 <= 0));
	}

	/** One thing to finish once: any raid or any combat achievement task. */
	public static BonusObjective once(BonusKind kind, BonusTrigger trigger, long now)
	{
		BonusObjective b = new BonusObjective();
		b.kind = kind;
		b.trigger = trigger;
		b.required = 1;
		b.title = kind == BonusKind.RAID ? "Complete a raid (any: Chambers, Theatre or Tombs)"
			: kind == BonusKind.QUEST ? "Complete a quest" : "Complete a combat achievement task";
		b.offeredAt = now;
		b.id = newId(kind(b), now);
		return b;
	}

	public static BonusObjective burst(Skill skill, int startXp, int amount, BonusTrigger trigger, long now)
	{
		BonusObjective b = new BonusObjective();
		b.kind = BonusKind.SKILL_BURST;
		b.trigger = trigger;
		b.skill = skill.name();
		b.startXp = startXp;
		b.targetXp = (int) Math.min(Skills.XP_CAP, (long) startXp + amount);
		b.title = String.format("Gain %,d %s XP", b.targetXp - startXp, skill.getName());
		b.offeredAt = now;
		b.id = newId(kind(b), now);
		return b;
	}

	private static BonusKind kind(BonusObjective b)
	{
		return b.kind;
	}

	static String newId(BonusKind kind, long now)
	{
		return kind.name() + "-" + now + "-" + SEQ.incrementAndGet();
	}

	/** A specific quest. */
	public static BonusObjective quest(int questId, String questName, BonusTrigger trigger, long now)
	{
		BonusObjective b = new BonusObjective();
		b.kind = BonusKind.QUEST;
		b.trigger = trigger;
		b.required = 1;
		b.questId = questId;
		b.questName = questName;
		b.title = "Complete " + questName;
		b.offeredAt = now;
		b.id = newId(BonusKind.QUEST, now);
		return b;
	}

	/** Called when this objective is shown. XP bursts start counting from the XP the player has then. */
	public void start(Map<Skill, Integer> xp)
	{
		if (kind == BonusKind.SKILL_BURST && !started && skill != null)
		{
			int amount = targetXp - startXp;
			startXp = Skills.xp(xp, Skill.valueOf(skill));
			targetXp = (int) Math.min(Skills.XP_CAP, (long) startXp + amount);
		}
		started = true;
	}

	void markStarted()
	{
		started = true;
	}

	public boolean isStarted()
	{
		return started;
	}

	/** Gives old saves an id. */
	public void ensureId()
	{
		if (id == null)
		{
			id = newId(kind, offeredAt);
		}
	}

	public BonusCategory getCategory()
	{
		return kind.getCategory();
	}

	/**
	 * What snoozing and ignoring apply to: the runs of a timed activity (so the herb + birdhouse run and
	 * a plain herb run share their herb timer), or the kind of a random challenge.
	 */
	public java.util.List<String> keys()
	{
		java.util.List<String> out = new java.util.ArrayList<>();
		for (RunType t : kind.runs())
		{
			out.add(t.name());
		}
		if (out.isEmpty())
		{
			out.add(kind.name());
		}
		return out;
	}

	public boolean isComplete(Map<Skill, Integer> xp)
	{
		if (kind == BonusKind.SKILL_BURST)
		{
			return skill != null && Skills.xp(xp, Skill.valueOf(skill)) >= targetXp;
		}
		if (isLearning())
		{
			return false;
		}
		return done >= required && done2 >= required2;
	}

	/** As above; a counting-up run finishes once you've planted and stopped for a while. */
	public boolean isComplete(Map<Skill, Integer> xp, long now)
	{
		if (isLearning())
		{
			boolean parts = (required > 0 ? done >= required : done >= 1)
				&& (kind != BonusKind.FARM_AND_BIRDHOUSE || (required2 > 0 ? done2 >= required2 : done2 >= 1));
			long last = Math.max(lastPlantAt, lastPlantAt2);
			return parts && last > 0 && now - last >= LEARN_FINISH_MS;
		}
		return isComplete(xp);
	}

	/** 0..1 */
	public double fraction(Map<Skill, Integer> xp)
	{
		if (kind == BonusKind.SKILL_BURST)
		{
			int need = targetXp - startXp;
			return need <= 0 ? 1 : Math.max(0, Math.min(1, (Skills.xp(xp, Skill.valueOf(skill)) - startXp) / (double) need));
		}
		if (kind == BonusKind.FARM_CONTRACT && handIn && done < required)
		{
			return 0.9;
		}
		if (isLearning())
		{
			return done + done2 > 0 ? 0.5 : 0;
		}
		return Math.min(1, (Math.min(done, required) + Math.min(done2, required2)) / (double) (required + required2));
	}

	public String progressText(Map<Skill, Integer> xp)
	{
		if (kind == BonusKind.SKILL_BURST)
		{
			int have = Math.max(0, Math.min(targetXp, Skills.xp(xp, Skill.valueOf(skill))) - startXp);
			return String.format("%,d / %,d XP", have, targetXp - startXp);
		}
		if (kind == BonusKind.FARM_AND_BIRDHOUSE)
		{
			return part(done, required, "herbs") + " \u00b7 " + part(done2, required2, "birdhouses");
		}
		if (kind == BonusKind.RAID || kind == BonusKind.COMBAT_TASK || kind == BonusKind.QUEST)
		{
			return done >= required ? "Done" : "Not yet";
		}
		if (kind == BonusKind.FARM_CONTRACT)
		{
			return done >= 1 ? "Done" : handIn ? "Ready to hand in" : crop == null ? "No contract" : "In progress";
		}
		if (kind == BonusKind.HESPORI_RUN)
		{
			return done >= 1 ? "Planted" : "Not yet";
		}
		return part(done, required, kind == BonusKind.BIRDHOUSE_RUN ? "birdhouses" : "patches");
	}

	private static String part(int done, int required, String noun)
	{
		return required <= 0 ? done + " " + noun + " so far" : Math.min(done, required) + "/" + required + " " + noun;
	}

	void addDone()
	{
		done++;
	}

	void addDone2()
	{
		done2++;
	}

	/** You said this part of the run is finished. Returns true if none of its plantings were seen. */
	boolean markDone(RunType part, long now)
	{
		if (kind == BonusKind.FARM_AND_BIRDHOUSE && part == RunType.BIRDHOUSE)
		{
			done2 = Math.max(done2, required2);
			boolean unseen = lastPlantAt2 == 0;
			lastPlantAt2 = unseen ? now : lastPlantAt2;
			return unseen;
		}
		done = Math.max(done, required);
		boolean unseen = lastPlantAt == 0;
		lastPlantAt = unseen ? now : lastPlantAt;
		return unseen;
	}

	void plantedAt(long now)
	{
		lastPlantAt = now;
	}

	void plantedAt2(long now)
	{
		lastPlantAt2 = now;
	}

	/**
	 * An unfinished run whose crops have grown again starts over: what you planted last time is ready
	 * to pick, so it doesn't count towards this run any more. Each part (herbs, birdhouses) separately.
	 * Returns true if anything was reset.
	 */
	boolean resetGrown(BonusState st, long now)
	{
		if (runs().isEmpty())
		{
			return false;
		}
		boolean changed = false;
		RunType first = kind == BonusKind.FARM_AND_BIRDHOUSE ? RunType.HERB : kind.getRun();
		if (done > 0 && lastPlantAt > 0 && now - lastPlantAt >= TimedActivities.cycleMs(st, first))
		{
			done = 0;
			lastPlantAt = 0;
			changed = true;
		}
		if (kind == BonusKind.FARM_AND_BIRDHOUSE && done2 > 0 && lastPlantAt2 > 0
			&& now - lastPlantAt2 >= TimedActivities.cycleMs(st, RunType.BIRDHOUSE))
		{
			done2 = 0;
			lastPlantAt2 = 0;
			changed = true;
		}
		return changed;
	}

	/**
	 * You told us your patch count (or planted more than asked): the run now asks for that many.
	 * Only raises a known count; a run still counting up gets the number.
	 */
	void setPatches(RunType t, int n)
	{
		if (n <= 0)
		{
			return;
		}
		boolean second = kind == BonusKind.FARM_AND_BIRDHOUSE && t == RunType.BIRDHOUSE;
		boolean first = kind == BonusKind.FARM_AND_BIRDHOUSE ? t == RunType.HERB : kind.getRun() == t;
		if (first && (required <= 0 || n > required))
		{
			required = n;
		}
		else if (second && (required2 <= 0 || n > required2))
		{
			required2 = n;
		}
		else
		{
			return;
		}
		title = kind == BonusKind.FARM_AND_BIRDHOUSE
			? "Herb + birdhouse run: " + what(RunType.HERB, required) + " and " + what(RunType.BIRDHOUSE, required2)
			: kind.getRun().getDisplayName() + ": " + what(kind.getRun(), required);
	}

	/** The runs this objective is made of (for snoozing their timers). */
	public java.util.List<RunType> runs()
	{
		return kind.runs();
	}

	public BonusObjective copy()
	{
		BonusObjective b = new BonusObjective();
		b.kind = kind;
		b.trigger = trigger;
		b.title = title;
		b.required = required;
		b.done = done;
		b.required2 = required2;
		b.done2 = done2;
		b.lastPlantAt = lastPlantAt;
		b.lastPlantAt2 = lastPlantAt2;
		b.skill = skill;
		b.startXp = startXp;
		b.targetXp = targetXp;
		b.offeredAt = offeredAt;
		b.id = id;
		b.questId = questId;
		b.questName = questName;
		b.crop = crop;
		b.handIn = handIn;
		b.guildLeft = guildLeft == null ? null : new java.util.ArrayList<>(guildLeft);
		b.guildDone = guildDone == null ? null : new java.util.ArrayList<>(guildDone);
		b.started = started;
		return b;
	}

	public String getId()
	{
		return id;
	}

	/** XP burst size (target minus start). */
	public int getBurstXp()
	{
		return targetXp - startXp;
	}

	public int getQuestId()
	{
		return questId;
	}

	public String getQuestName()
	{
		return questName;
	}

	public BonusKind getKind()
	{
		return kind;
	}

	public BonusTrigger getTrigger()
	{
		return trigger;
	}

	public String getTitle()
	{
		return title;
	}

	public int getDone()
	{
		return done;
	}

	public int getRequired()
	{
		return required;
	}

	public String getSkill()
	{
		return skill;
	}

	public long getOfferedAt()
	{
		return offeredAt;
	}
}
