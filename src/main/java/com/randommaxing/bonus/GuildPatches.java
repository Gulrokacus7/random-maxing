package com.randommaxing.bonus;

import com.randommaxing.bonus.FarmContract.PatchInfo;
import com.randommaxing.bonus.FarmContract.Seen;
import com.randommaxing.bonus.GuildCrops.Growth;
import com.randommaxing.bonus.GuildCrops.Patch;
import com.randommaxing.bonus.GuildCrops.State;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/**
 * Farming Guild patches you picked to follow, apart from contracts: one bonus lists the ones that are
 * grown (or dead), and it pays once each has been seen to. It comes up by itself, or beside your next
 * run. The herb patch isn't one of them: it's part of a herb run.
 */
public final class GuildPatches
{
	/** The patches you can pick. */
	public static final Set<Patch> CHOICES = java.util.Collections.unmodifiableSet(EnumSet.complementOf(EnumSet.of(Patch.HERB)));

	/** The patches whose crops grow back after you pick them. */
	public static final Set<Patch> REGROWS = java.util.Collections.unmodifiableSet(EnumSet.of(Patch.BUSH, Patch.CACTUS, Patch.FRUIT_TREE));

	private enum Now
	{
		/** Grown or dead: something to do. */
		READY,
		/** Part of its fruit is there: not worth bringing up, but not finished either. */
		PARTLY,
		/** Still growing, or diseased: it wasn't ready after all. */
		NOT_YET,
		/** Harvested, checked, cleared or planted again. */
		DONE
	}

	private GuildPatches()
	{
	}

	/** Brings the guild patch bonus in line with the patches. Call before completing and refreshing bonuses. */
	public static void update(BonusSettings s, BonusState st, Map<Patch, Seen> seen, IntUnaryOperator offset, long now, long mainKey,
		Set<String> session)
	{
		if (!s.allows(BonusKind.GUILD_PATCHES))
		{
			st.setGuildView(null);
			st.setGuildTimers(null);
			return;
		}
		List<PatchInfo> view = new ArrayList<>();
		Map<String, Long> timers = new LinkedHashMap<>();
		List<String> ready = new ArrayList<>();
		for (Patch p : Patch.values())
		{
			PatchInfo info = FarmContract.info(p, seen.get(p), null, offset);
			view.add(info);
			if (!follows(s, p))
			{
				continue;
			}
			long at = readyAt(s, p, seen.get(p), offset);
			if (at > 0)
			{
				// Just picked: say it's growing back, so it doesn't read as if it wasn't ready before.
				State g = GuildCrops.state(p, seen.get(p).value);
				boolean again = g.growth == Growth.HARVESTABLE && g.crop.regrowMinutes > 0 && at > now;
				timers.put(name(p) + (again ? " (regrowing)" : ""), at);
			}
			if (now(s, p, seen.get(p), offset, now) == Now.READY)
			{
				ready.add(p.name());
			}
		}
		st.setGuildView(view);
		st.setGuildTimers(timers);

		BonusObjective b = st.open().stream().filter(x -> x.getKind() == BonusKind.GUILD_PATCHES).findFirst().orElse(null);
		if (b != null)
		{
			for (String n : b.guildLeft())
			{
				Patch p = Patch.valueOf(n);
				Now is = !follows(s, p) ? Now.NOT_YET : seen.get(p) == null ? Now.READY : now(s, p, seen.get(p), offset, now);
				if (is == Now.DONE)
				{
					b.guildDone(n);
				}
				else if (is == Now.NOT_YET)
				{
					b.guildDrop(n);
				}
			}
			b.guildAdd(ready);
			if (b.getRequired() == 0)
			{
				if (b == st.getCurrent())
				{
					st.setCurrent(null);
				}
				else
				{
					st.getQueue().remove(b);
				}
			}
			return;
		}
		String key = BonusKind.GUILD_PATCHES.name();
		Long ignoredFor = st.getIgnoredForObjective().get(key);
		if (!ready.isEmpty() && st.getSnoozedUntil().getOrDefault(key, 0L) <= now && (ignoredFor == null || ignoredFor != mainKey)
			&& !session.contains(key) && (!s.guildWithRuns || runIsOpen(s, st)))
		{
			st.getQueue().add(BonusEngine.timedCount(st.getQueue()), BonusObjective.guildPatches(ready, now));
		}
	}

	/** A run is open to come up beside, or no run is turned on, so there's nothing to wait for. */
	static boolean runIsOpen(BonusSettings s, BonusState st)
	{
		if (st.open().stream().anyMatch(x -> !x.runs().isEmpty()))
		{
			return true;
		}
		for (RunType t : RunType.values())
		{
			if (s.allows(BonusKind.forRun(t)))
			{
				return false;
			}
		}
		return true;
	}

	private static boolean follows(BonusSettings s, Patch p)
	{
		return CHOICES.contains(p) && s.guildPatches.contains(p);
	}

	/** When there's something to do at a patch, or 0 if nothing is coming. */
	private static long readyAt(BonusSettings s, Patch p, Seen seen, IntUnaryOperator offset)
	{
		State g = seen == null ? null : GuildCrops.state(p, seen.value);
		if (g == null || g.growth == Growth.DISEASED)
		{
			return 0;
		}
		if (g.growth == Growth.GROWING)
		{
			return FarmContract.grownAt(g, seen, offset);
		}
		if (g.growth == Growth.HARVESTABLE && p.type.healthCheck)
		{
			// Already checked: the next thing is its fruit growing back, if you follow that.
			return g.crop.regrowMinutes > 0 && s.guildRegrow.contains(p) ? FarmContract.fullAt(g, seen, offset) : 0;
		}
		return seen.at;
	}

	private static Now now(BonusSettings s, Patch p, Seen seen, IntUnaryOperator offset, long now)
	{
		long at = readyAt(s, p, seen, offset);
		if (at > 0 && at <= now)
		{
			return Now.READY;
		}
		State g = seen == null ? null : GuildCrops.state(p, seen.value);
		if (g == null)
		{
			return Now.DONE;
		}
		switch (g.growth)
		{
			case DISEASED:
				return Now.NOT_YET;
			case HARVESTABLE:
				// Some fruit left: keep it on the list until it's all picked.
				return at > 0 && g.stage > 0 ? Now.PARTLY : Now.DONE;
			default:
				// Only just planted: the old crop is gone. Further along: it was never ready.
				return g.stage == 0 ? Now.DONE : Now.NOT_YET;
		}
	}

	/** "redwood", "fruit tree". */
	static String name(Patch p)
	{
		return p.label.toLowerCase(Locale.ROOT);
	}
}
