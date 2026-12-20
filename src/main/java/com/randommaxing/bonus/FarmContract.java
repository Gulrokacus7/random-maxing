package com.randommaxing.bonus;

import com.randommaxing.bonus.GuildCrops.Crop;
import com.randommaxing.bonus.GuildCrops.Growth;
import com.randommaxing.bonus.GuildCrops.Patch;
import com.randommaxing.bonus.GuildCrops.State;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/**
 * Farming Guild contracts. Works out the next thing to do from the contract and what is in the guild's
 * patches, and keeps one bonus objective in step with it: it is hidden while a crop grows, comes back
 * when there's something to do, and pays once the contract is handed in. If the next contract's crop is
 * already grown, that one comes up straight away.
 */
public final class FarmContract
{
	/** Snoozing a contract hides it for this long. */
	public static final long SNOOZE_MS = 60 * 60_000L;

	/** What to do next; from GROWING on there is nothing to do yet. */
	public enum Step
	{
		GET, HAND_IN, HARVEST, CURE, PLANT, CLEAR, VISIT, GROWING, BUSY, NONE;

		boolean canDoNow()
		{
			return ordinal() < GROWING.ordinal();
		}
	}

	/** A patch as last seen: its value in the game and when that was (epoch ms). */
	public static final class Seen
	{
		public final int value;
		public final long at;

		public Seen(int value, long at)
		{
			this.value = value;
			this.at = at;
		}

		/** Reads "value:epoch seconds" (how Time Tracking saves patches too), or null. */
		public static Seen parse(String s)
		{
			String[] f = s == null ? new String[0] : s.split(":");
			if (f.length != 2)
			{
				return null;
			}
			try
			{
				return new Seen(Integer.parseInt(f[0]), Long.parseLong(f[1]) * 1000);
			}
			catch (NumberFormatException e)
			{
				return null;
			}
		}

		public String save()
		{
			return value + ":" + at / 1000;
		}
	}

	/** One patch for the panel's list. */
	public static final class PatchInfo
	{
		public final String label;
		/** What's in it: "Ranarr", "Dead oak", "Empty", "Not seen yet". */
		public final String text;
		/** When it's grown; 0 = not growing. */
		public final long readyAt;
		/** The contract can use this patch. */
		public final boolean forContract;

		private PatchInfo(String label, String text, long readyAt, boolean forContract)
		{
			this.label = label;
			this.text = text;
			this.readyAt = readyAt;
			this.forContract = forContract;
		}
	}

	/** The contract right now. */
	public static final class Status
	{
		public Step step = Step.NONE;
		/** What to do, e.g. "harvest your ranarr". */
		public String text = "";
		/** The crop asked for, or null. */
		public String crop;
		/** GROWING or BUSY: when that changes. */
		public long readyAt;
		public List<PatchInfo> patches = Collections.emptyList();
	}

	private FarmContract()
	{
	}

	/**
	 * @param contract the crop number asked for (0 = no contract)
	 * @param complete the contract is done and can be handed in
	 * @param canGet   the account can take contracts (45 Farming)
	 * @param offset   farming tick offset in minutes for a tick length, or UNKNOWN_OFFSET
	 */
	public static Status status(int contract, boolean complete, boolean canGet, Map<Patch, Seen> seen, IntUnaryOperator offset, long now)
	{
		Status s = new Status();
		Crop crop = GuildCrops.contract(contract);
		s.crop = crop == null ? null : crop.noun();
		s.patches = new ArrayList<>();
		for (Patch p : Patch.values())
		{
			s.patches.add(info(p, seen.get(p), crop, offset));
		}
		if (complete)
		{
			s.step = Step.HAND_IN;
			s.text = "hand it in to Guildmaster Jane";
		}
		else if (crop != null)
		{
			// Any patch of the right kind will do (there are two allotments): take the one that's furthest along.
			int best = Integer.MAX_VALUE;
			for (Patch p : Patch.values())
			{
				if (p.type == crop.type)
				{
					best = consider(s, best, p, seen.get(p), crop, offset, now);
				}
			}
		}
		else if (contract == 0 && canGet)
		{
			s.step = Step.GET;
			s.text = "get one from Guildmaster Jane";
		}
		return s;
	}

	private static int consider(Status s, int best, Patch p, Seen seen, Crop want, IntUnaryOperator offset, long now)
	{
		State st = seen == null ? null : GuildCrops.state(p, seen.value);
		String plant = "plant " + a(want);
		Step step;
		String text;
		int rank;
		long readyAt = 0;
		if (seen == null)
		{
			step = Step.VISIT;
			text = plant + " (visit the guild so your patches can be read)";
			rank = 7;
		}
		else if (st == null)
		{
			step = Step.PLANT;
			text = plant;
			rank = 3;
		}
		else if (st.growth == Growth.DEAD)
		{
			step = Step.CLEAR;
			text = "clear the dead " + st.crop.noun() + ", then " + plant;
			rank = 4;
		}
		else
		{
			boolean ours = st.crop == want;
			boolean checked = p.type.healthCheck && st.growth == Growth.HARVESTABLE;
			readyAt = st.growth == Growth.GROWING ? grownAt(st, seen, offset) : 0;
			boolean growing = st.growth == Growth.GROWING && readyAt > now;
			if (ours && st.growth != Growth.DISEASED && !growing && !checked)
			{
				step = Step.HARVEST;
				text = (p.type.healthCheck ? "check the health of your " : "harvest your ") + want.noun();
				rank = 0;
			}
			else if (ours && growing)
			{
				step = Step.GROWING;
				text = want.noun();
				rank = 1;
			}
			else if (ours && st.growth == Growth.DISEASED)
			{
				step = Step.CURE;
				text = "cure your " + want.noun();
				rank = 2;
			}
			else if (growing)
			{
				// Something else is growing there: wait for it instead of asking you to dig it up.
				step = Step.BUSY;
				text = want.noun() + " after the " + st.crop.noun();
				rank = 6;
			}
			else
			{
				step = Step.CLEAR;
				text = "clear the " + st.crop.noun() + ", then " + plant;
				rank = 5;
			}
		}
		if (rank < best || (rank == best && readyAt < s.readyAt))
		{
			s.step = step;
			s.text = text;
			s.readyAt = step.canDoNow() ? 0 : readyAt;
			return rank;
		}
		return best;
	}

	private static String a(Crop c)
	{
		String n = c.noun();
		if (!c.type.healthCheck || n.endsWith("ivy"))
		{
			return n;
		}
		return ("aeiou".indexOf(n.charAt(0)) >= 0 ? "an " : "a ") + n;
	}

	/** When a growing crop is grown: it moves up a stage on each farming tick after it was last seen. */
	static long grownAt(State st, Seen seen, IntUnaryOperator offset)
	{
		return after(st.crop.stages - 1 - st.stage, st.crop.tickMinutes, seen, offset);
	}

	/** When a harvested patch that regrows has all its fruit (berries, spines) back. */
	static long fullAt(State st, Seen seen, IntUnaryOperator offset)
	{
		return after(st.crop.full - st.stage, st.crop.regrowMinutes, seen, offset);
	}

	private static long after(int left, int tickMinutes, Seen seen, IntUnaryOperator offset)
	{
		if (left <= 0)
		{
			return seen.at;
		}
		long tick = tickMinutes * 60_000L;
		int off = offset.applyAsInt(tickMinutes);
		// Offset not known: count full ticks from when it was seen, which is never too early.
		long from = off < 0 ? seen.at : seen.at - (seen.at + off * 60_000L) % tick;
		return from + left * tick;
	}

	static PatchInfo info(Patch p, Seen seen, Crop want, IntUnaryOperator offset)
	{
		boolean mine = want != null && want.type == p.type;
		if (seen == null)
		{
			return new PatchInfo(p.label, "Not seen yet", 0, mine);
		}
		State st = GuildCrops.state(p, seen.value);
		if (st == null)
		{
			return new PatchInfo(p.label, p == Patch.COMPOST && seen.value > 0 ? "Not started" : "Empty", 0, mine);
		}
		String name = st.crop.name;
		switch (st.growth)
		{
			case DEAD:
				return new PatchInfo(p.label, "Dead " + name.toLowerCase(Locale.ROOT), 0, mine);
			case DISEASED:
				return new PatchInfo(p.label, "Diseased " + name.toLowerCase(Locale.ROOT), 0, mine);
			case HARVESTABLE:
				return st.crop.regrowMinutes > 0 ? new PatchInfo(p.label, name, fullAt(st, seen, offset), mine)
					: p.type.healthCheck ? new PatchInfo(p.label, name + " (checked)", 0, mine)
					: new PatchInfo(p.label, name, seen.at, mine);
			default:
				return new PatchInfo(p.label, name, grownAt(st, seen, offset), mine);
		}
	}

	/** Brings the contract bonus in line with the contract. Call before completing and refreshing bonuses. */
	public static void update(BonusSettings s, BonusState st, Status c, long now, long mainKey, Set<String> session)
	{
		if (!s.allows(BonusKind.FARM_CONTRACT))
		{
			st.setContract(null);
			return;
		}
		Status last = st.getContract();
		if (last != null && last.crop != null && !last.crop.equals(c.crop))
		{
			// Handed in: a snooze was for that contract, not for Jane's next one.
			st.getSnoozedUntil().remove(BonusKind.FARM_CONTRACT.name());
		}
		st.setContract(c);
		BonusObjective b = find(st);
		if (b == null)
		{
			String key = BonusKind.FARM_CONTRACT.name();
			Long snooze = st.getSnoozedUntil().get(key);
			Long ignoredFor = st.getIgnoredForObjective().get(key);
			if (c.step.canDoNow() && (snooze == null || snooze <= now) && (ignoredFor == null || ignoredFor != mainKey)
				&& !session.contains(key) && (!s.contractWithRuns || GuildPatches.runIsOpen(s, st)))
			{
				st.getQueue().add(BonusEngine.timedCount(st.getQueue()), BonusObjective.contract(c, now));
			}
		}
		else if (b.isHandIn() && c.step != Step.HAND_IN)
		{
			b.contractHandedIn();
		}
		else if (c.step.canDoNow())
		{
			b.contractStep(c);
		}
		else if (b == st.getCurrent())
		{
			// Growing: nothing to do until it's ready.
			st.setCurrent(null);
		}
		else
		{
			st.getQueue().remove(b);
		}
	}

	private static BonusObjective find(BonusState st)
	{
		if (st.getCurrent() != null && st.getCurrent().getKind() == BonusKind.FARM_CONTRACT)
		{
			return st.getCurrent();
		}
		for (BonusObjective b : st.getQueue())
		{
			if (b.getKind() == BonusKind.FARM_CONTRACT)
			{
				return b;
			}
		}
		return null;
	}

	/** The newer of two sightings of each patch (ours, and Time Tracking's). */
	public static Map<Patch, Seen> newest(Map<Patch, Seen> a, Map<Patch, Seen> b)
	{
		Map<Patch, Seen> out = new EnumMap<>(Patch.class);
		out.putAll(a);
		b.forEach((p, s) -> out.merge(p, s, (x, y) -> y.at > x.at ? y : x));
		return out;
	}
}
