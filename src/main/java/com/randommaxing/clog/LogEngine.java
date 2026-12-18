package com.randommaxing.clog;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Generates Collection Log objectives and measures them.
 *
 * <p>Count-based objectives (new entries overall or in a tab, completing a tab) use the game's own
 * counts, so they're exact without any syncing. Item-level objectives (a specific page, skilling
 * items, completing a page) count only items the game confirmed after the objective began.
 */
public final class LogEngine
{
	private final Random rng;

	public LogEngine(Random rng)
	{
		this.rng = rng;
	}

	/** A new objective, or null if nothing enabled can be assigned right now. */
	public LogObjective generate(LogSettings s, LogStructure structure, LogState state, long now)
	{
		LogCounts counts = state.getCounts();
		if (structure == null || !counts.isReady())
		{
			return null;
		}
		Map<LogObjectiveType, Supplier<LogObjective>> options = new EnumMap<>(LogObjectiveType.class);
		boolean logIncomplete = counts.getTotal() < counts.getMax();

		if (s.types.contains(LogObjectiveType.NEW_ANY) && logIncomplete)
		{
			options.put(LogObjectiveType.NEW_ANY, () -> new LogObjective(LogObjectiveType.NEW_ANY,
				"Obtain a new Collection Log entry", null, null, 1, counts.getTotal(), now));
		}
		if (s.types.contains(LogObjectiveType.NEW_MULTI) && logIncomplete)
		{
			List<Integer> fits = new ArrayList<>();
			for (int n : s.multiCounts)
			{
				if (n <= counts.getMax() - counts.getTotal())
				{
					fits.add(n);
				}
			}
			if (!fits.isEmpty())
			{
				options.put(LogObjectiveType.NEW_MULTI, () ->
				{
					int n = fits.get(rng.nextInt(fits.size()));
					return new LogObjective(LogObjectiveType.NEW_MULTI, "Obtain " + n + " new Collection Log entries", null, null, n,
						counts.getTotal(), now);
				});
			}
		}
		List<LogCategory> openCats = new ArrayList<>();
		for (LogCategory c : s.categories)
		{
			if (counts.get(c) < counts.getMax(c))
			{
				openCats.add(c);
			}
		}
		if (s.types.contains(LogObjectiveType.NEW_IN_CATEGORY) && !openCats.isEmpty())
		{
			options.put(LogObjectiveType.NEW_IN_CATEGORY, () ->
			{
				LogCategory c = openCats.get(rng.nextInt(openCats.size()));
				return new LogObjective(LogObjectiveType.NEW_IN_CATEGORY, categoryTitle(c), c.name(), null, 1, counts.get(c), now);
			});
		}
		if (s.types.contains(LogObjectiveType.COMPLETE_CATEGORY) && !openCats.isEmpty())
		{
			options.put(LogObjectiveType.COMPLETE_CATEGORY, () ->
			{
				LogCategory c = openCats.get(rng.nextInt(openCats.size()));
				return new LogObjective(LogObjectiveType.COMPLETE_CATEGORY, "Complete the " + c.getDisplayName() + " tab", c.name(), null,
					counts.getMax(c), counts.get(c), now);
			});
		}

		List<LogPage> skillingOpen = new ArrayList<>();
		List<LogPage> pageTargets = new ArrayList<>();
		List<LogPage> finishable = new ArrayList<>();
		for (LogPage p : structure.getPages())
		{
			if (!s.eligible(p) || p.getItems().isEmpty())
			{
				continue;
			}
			// The game's own counts say this page's tab is finished, synced or not.
			if (counts.getMax(p.getCategory()) > 0 && counts.get(p.getCategory()) >= counts.getMax(p.getCategory()))
			{
				continue;
			}
			int known = LogTracker.knownOnPage(state, p);
			boolean synced = LogTracker.isSynced(state, p);
			int missing = p.size() - known;
			if (p.isSkilling() && missing > 0)
			{
				skillingOpen.add(p);
			}
			// Page-specific objectives need to know the page isn't finished: synced, or not flagged complete by the game.
			if (missing > 0 && (synced || state.isFlagsRead()))
			{
				pageTargets.add(p);
			}
			// Finishing a page needs its exact missing count, so only synced pages.
			if (synced && missing > 0 && missing <= s.completePageMaxMissing)
			{
				finishable.add(p);
			}
		}
		if (s.types.contains(LogObjectiveType.NEW_SKILLING) && s.skilling && !skillingOpen.isEmpty())
		{
			options.put(LogObjectiveType.NEW_SKILLING, () -> new LogObjective(LogObjectiveType.NEW_SKILLING,
				"Obtain a new skilling collection item", null, null, 1, 0, now));
		}
		if (s.types.contains(LogObjectiveType.NEW_FROM_PAGE) && !pageTargets.isEmpty())
		{
			options.put(LogObjectiveType.NEW_FROM_PAGE, () ->
			{
				LogPage p = pageTargets.get(rng.nextInt(pageTargets.size()));
				return new LogObjective(LogObjectiveType.NEW_FROM_PAGE, "Obtain a new " + p.getName() + " entry", p.getCategory().name(),
					p.getName(), 1, 0, now);
			});
		}
		if (s.types.contains(LogObjectiveType.COMPLETE_PAGE) && !finishable.isEmpty())
		{
			options.put(LogObjectiveType.COMPLETE_PAGE, () ->
			{
				LogPage p = finishable.get(rng.nextInt(finishable.size()));
				return new LogObjective(LogObjectiveType.COMPLETE_PAGE, "Complete the " + p.getName() + " collection", p.getCategory().name(),
					p.getName(), p.size(), 0, now);
			});
		}

		if (options.isEmpty())
		{
			return null;
		}
		List<LogObjectiveType> types = new ArrayList<>(options.keySet());
		return options.get(types.get(rng.nextInt(types.size()))).get();
	}

	static String categoryTitle(LogCategory c)
	{
		switch (c)
		{
			case BOSSES:
				return "Obtain a new boss unique";
			case RAIDS:
				return "Obtain a new raid unique";
			case CLUES:
				return "Obtain a new clue reward";
			case MINIGAMES:
				return "Obtain a new minigame reward";
			default:
				return "Obtain a new entry from the Other tab";
		}
	}

	/** Items in an item-level objective's scope. */
	public static Set<Integer> scope(LogObjective o, LogStructure structure)
	{
		Set<Integer> ids = new LinkedHashSet<>();
		if (o.isHunting())
		{
			ids.addAll(o.getHunting());
		}
		else if (o.getItems() != null)
		{
			ids.addAll(o.getItems());
		}
		else if (o.getType() == LogObjectiveType.NEW_SKILLING)
		{
			ids.addAll(structure.skillingItems());
		}
		else if (o.getPage() != null && structure.page(o.getPage()) != null)
		{
			ids.addAll(structure.page(o.getPage()).getItems());
		}
		return ids;
	}

	/**
	 * Picks (or un-picks) a clog to hunt on a skilling clog goal. You can pick several; getting any one of
	 * them completes the goal. Un-picking the last one goes back to the normal goal. False if it can't
	 * be picked: not a skilling clog goal, or the item is already obtained.
	 */
	public static boolean toggleHunt(LogObjective o, int itemId, LogStructure structure, LogState state, String skillDisplay)
	{
		if (o == null || o.getType() != LogObjectiveType.SKILL_CLOG)
		{
			return false;
		}
		List<Integer> picked = new ArrayList<>(o.getHunting());
		if (picked.contains(itemId))
		{
			picked.remove(Integer.valueOf(itemId));
		}
		else
		{
			if (state.getObtained().containsKey(itemId))
			{
				return false;
			}
			picked.add(itemId);
		}
		String title = picked.size() == 1 ? "Obtain " + structure.name(picked.get(0)) + " (" + skillDisplay + ")"
			: "Obtain 1 of your " + picked.size() + " picked " + skillDisplay + " clogs";
		o.setHunting(picked, title);
		return true;
	}

	/**
	 * A skilling clog objective for {@code skillName}: one new item from a random activity (or pets /
	 * shared items group) of that skill that still has missing items. Null if nothing is missing.
	 */
	public LogObjective skillClog(String skillName, String skillDisplay, LogStructure structure, LogState state, long now)
	{
		return skillClog(skillName, skillDisplay, structure, state, true, SkillClogScope.ONE_ACTIVITY, now);
	}

	public LogObjective skillClog(String skillName, String skillDisplay, LogStructure structure, LogState state, boolean pets, long now)
	{
		return skillClog(skillName, skillDisplay, structure, state, pets, SkillClogScope.ONE_ACTIVITY, now);
	}

	/** As above; with {@code pets} false, pets are never the required item. */
	/**
	 * With {@link SkillClogScope#ANY_IN_SKILL} any missing clog from any of the skill's collections
	 * completes it; with ONE_ACTIVITY only the picked activity's missing clogs do.
	 */
	public LogObjective skillClog(String skillName, String skillDisplay, LogStructure structure, LogState state, boolean pets,
		SkillClogScope scope, long now)
	{
		return skillClog(skillName, skillDisplay, structure, state, pets, true, scope, now);
	}

	public LogObjective skillClog(String skillName, String skillDisplay, LogStructure structure, LogState state, boolean pets,
		boolean rare, SkillClogScope scope, long now)
	{
		// Pets and rare items always count towards the goal; when they're optional they're never what's
		// required, so a skill (or activity) whose only missing clogs are optional doesn't get a goal.
		java.util.Set<Integer> skip = SkillCollections.optional(structure, state, pets, rare);
		List<SkillCollections.Group> groups = SkillCollections.forSkill(skillName, structure, state);
		List<SkillCollections.Group> open = new ArrayList<>();
		for (SkillCollections.Group g : groups)
		{
			if (!g.missing(state, skip).isEmpty())
			{
				open.add(g);
			}
		}
		if (open.isEmpty())
		{
			return null;
		}
		if (scope == SkillClogScope.ANY_IN_SKILL)
		{
			java.util.LinkedHashSet<Integer> required = new java.util.LinkedHashSet<>();
			java.util.LinkedHashSet<Integer> all = new java.util.LinkedHashSet<>();
			for (SkillCollections.Group g : groups)
			{
				required.addAll(g.missing(state, skip));
				all.addAll(g.missing(state));
			}
			// Never names one item: you choose which clog to go for.
			String title = "Obtain any new " + skillDisplay + " clog";
			LogObjective o = new LogObjective(LogObjectiveType.SKILL_CLOG, title, null, null, 1, 0, now);
			o.setItems(new ArrayList<>(all));
			o.setSkill(skillName);
			return o;
		}
		SkillCollections.Group g = open.get(rng.nextInt(open.size()));
		List<Integer> required = g.missing(state, skip);
		List<Integer> missing = g.missing(state);
		LogPage page = structure.page(g.title);
		String what = "a new " + g.title + " clog";
		LogObjective o = new LogObjective(LogObjectiveType.SKILL_CLOG, "Obtain " + what + " (" + skillDisplay + ")",
			page == null ? null : page.getCategory().name(), g.title, 1, 0, now);
		o.setItems(new ArrayList<>(missing));
		o.setSkill(skillName);
		return o;
	}

	public static LogProgress progress(LogObjective o, LogStructure structure, LogState state)
	{
		LogCounts counts = state.getCounts();
		LogCategory cat = LogCategory.fromName(o.getCategory());
		switch (o.getType())
		{
			case NEW_ANY:
			case NEW_MULTI:
				return new LogProgress(counts.getTotal() - o.getStartCount(), o.getRequired());
			case NEW_IN_CATEGORY:
				return new LogProgress(cat == null ? 0 : counts.get(cat) - o.getStartCount(), o.getRequired());
			case COMPLETE_CATEGORY:
				return new LogProgress(cat == null ? 0 : counts.get(cat), cat == null ? o.getRequired() : Math.max(1, counts.getMax(cat)));
			case COMPLETE_PAGE:
			{
				LogPage p = structure == null ? null : structure.page(o.getPage());
				return p == null ? new LogProgress(0, o.getRequired()) : new LogProgress(LogTracker.knownOnPage(state, p), p.size());
			}
			default:
				return new LogProgress(structure == null ? 0 : newInScope(o, structure, state).size(), o.getRequired());
		}
	}

	/** Items in scope the game confirmed as new after the objective began. */
	public static List<Integer> newInScope(LogObjective o, LogStructure structure, LogState state)
	{
		List<Integer> out = new ArrayList<>();
		for (int id : scope(o, structure))
		{
			Long at = state.getObtained().get(id);
			if (at != null && at >= o.getAssignedAt() && at > 0)
			{
				out.add(id);
			}
		}
		return out;
	}

	/** Names of entries credited to an objective (best effort for count-based ones: recent new entries since it began). */
	public static List<String> creditedItems(LogObjective o, LogStructure structure, LogState state)
	{
		List<String> names = new ArrayList<>();
		if (o.getType().isItemLevel() && structure != null && o.getType() != LogObjectiveType.COMPLETE_PAGE)
		{
			for (int id : newInScope(o, structure, state))
			{
				names.add(structure.name(id));
			}
			return names;
		}
		LogCategory cat = LogCategory.fromName(o.getCategory());
		for (LogEntry e : state.getRecent())
		{
			if (e.getAt() >= o.getAssignedAt() && (cat == null || cat.name().equals(e.getCategory())))
			{
				names.add(e.getName());
			}
		}
		return names;
	}

	/** Records a finished objective. Returns the history entry. */
	public static CompletedLogObjective complete(LogState state, LogStructure structure, LogMode mode, long now)
	{
		LogObjective o = state.getCurrent();
		LogProgress p = progress(o, structure, state);
		int entries = o.getType() == LogObjectiveType.COMPLETE_PAGE || o.getType() == LogObjectiveType.COMPLETE_CATEGORY
			? Math.max(0, creditedItems(o, structure, state).size())
			: p.have;
		CompletedLogObjective done = new CompletedLogObjective(o, mode == null ? null : mode.name(), now, entries,
			creditedItems(o, structure, state));
		LogState.addCapped(state.getHistory(), done, LogState.HISTORY_LIMIT);
		state.setCompletedObjectives(state.getCompletedObjectives() + 1);
		state.setEntriesViaObjectives(state.getEntriesViaObjectives() + entries);
		if (o.getLinkedTo() != 0)
		{
			state.setLinkedDoneFor(o.getLinkedTo());
		}
		state.setCurrent(null);
		return done;
	}

	public static void reroll(LogState state)
	{
		state.setRerolls(state.getRerolls() + 1);
		state.setCurrent(null);
	}
}
