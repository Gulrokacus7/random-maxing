package com.randommaxing.ui;

import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ProgressionState;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.components.ProgressBar;

/** Main tab: the current objective, overall maxing progress and the journey grid. */
final class ObjectiveView extends JPanel
{
	private static final int MAX_ANY_ROWS = 5;
	/** Usable text width inside a card in the sidebar. */
	private static final int TEXT_WIDTH = 165;
	/** The setup card has form controls beside its text: wrap a little narrower. */
	private static final int SETUP_WIDTH = 148;

	private final SkillIcons icons;
	private final Runnable onNext;
	private final Runnable onReroll;

	private LogActions logActions = LogActions.NONE;
	private java.util.function.IntFunction<? extends java.awt.image.BufferedImage> itemIcons = id -> null;

	ObjectiveView(SkillIcons icons, Runnable onNext, Runnable onReroll)
	{
		this(icons, onNext, onReroll, LogActions.NONE, id -> null);
	}

	ObjectiveView(SkillIcons icons, Runnable onNext, Runnable onReroll, LogActions logActions,
		java.util.function.IntFunction<? extends java.awt.image.BufferedImage> itemIcons)
	{
		this.logActions = logActions;
		this.itemIcons = itemIcons;
		this.icons = icons;
		this.onNext = onNext;
		this.onReroll = onReroll;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
	}

	void update(PanelSnapshot snap)
	{
		removeAll();
		if (!snap.loggedIn)
		{
			add(message("Log in to start your random journey to max.", UiKit.TEXT));
			finish();
			return;
		}

		if (snap.firstRun != null)
		{
			addFirstRun(snap);
			finish();
			return;
		}
		firstRunDraft = null;
		SetupWizard.closeIfOpen();

		ProgressionState st = snap.state;
		Objective o = st.getCurrent();
		Set<Skill> active = EnumSet.noneOf(Skill.class);
		LogPanelData log = snap.log;
		// A primary Collection Log objective (e.g. a skilling clog) IS the current objective.
		boolean logIsCurrent = o == null && log != null && log.showOnHome() && log.state.isPrimary()
			&& log.state.getCurrent() != null;

		if (snap.xpBoxHidden || snap.bonusBoxHidden)
		{
			JPanel row = new JPanel(new GridLayout(0, 1, 0, 4));
			row.setOpaque(false);
			if (snap.xpBoxHidden)
			{
				row.add(showButton("Show XP box", snap.xpBoxHiddenText, false));
			}
			if (snap.bonusBoxHidden)
			{
				row.add(showButton("Show bonus box", snap.bonusBoxHiddenText, true));
			}
			UiKit.stretch(row);
			add(row);
			add(Box.createVerticalStrut(6));
		}
		add(UiKit.sectionHeader("Current objective"));
		add(systemStrip(snap));
		if (snap.maxed)
		{
			add(maxedBanner(st.getTotalCompleted()));
		}
		else if (o != null)
		{
			if (!o.isAnyOf())
			{
				for (ObjectiveTask t : o.getTasks())
				{
					active.add(t.getSkill());
				}
			}
			add(objectiveCard(snap, o));
		}
		else if (snap.clogDone != null)
		{
			add(clogDoneCard(snap.clogDone));
		}
		else if (logIsCurrent)
		{
			add(logCard(log, logActions, false));
		}
		else if (snap.noneEligible)
		{
			add(message("No objective available: no enabled skill below 99 fits the current system. "
				+ "Enable more skills in the settings or pick another pathway in the Paths tab.", UiKit.GOLD));
		}
		else
		{
			add(waitingCard(snap));
		}

		if (snap.bonus != null)
		{
			addBonus(snap);
		}

		if (log != null && log.showOnHome() && !logIsCurrent)
		{
			String head = log.state.isPrimary() ? "Collection Log objective" : log.mode == com.randommaxing.clog.LogMode.CHALLENGE
				? "Challenge: Collection Log part" : "Secondary objective";
			add(UiKit.sectionHeader(head));
			if (log.challengeHeld)
			{
				add(message("XP part done — finish the Collection Log part to complete this objective.", UiKit.GOLD));
			}
			add(logCard(log, logActions, false));
		}
		else if (log != null && !log.skillObjectives && o == null)
		{
			add(message("Skill objectives are turned off (Settings → Collection Log).", UiKit.TEXT));
		}

		add(UiKit.sectionHeader("Overall progress"));
		add(overallCard(snap));

		add(UiKit.sectionHeader("Maxing journey"));
		JourneyGrid grid = new JourneyGrid(icons, snap, active);
		grid.setAlignmentX(0f);
		add(grid);
		add(legend());
		if (log != null && log.enabled && log.structure != null && o != null && !o.isAnyOf())
		{
			for (ObjectiveTask t : o.getTasks())
			{
				addSkillCollections(t.getSkill(), log);
			}
		}
		else if (log != null && log.enabled && log.structure != null && log.state.isPrimary() && log.state.getCurrent() != null
			&& log.state.getCurrent().getSkill() != null)
		{
			// Skilling clog objective: show that skill's missing items.
			addSkillCollections(Skill.valueOf(log.state.getCurrent().getSkill()), log);
		}
		finish();
	}

	// ------------------------------------------------------------ CLog Based Skilling done

	private Runnable onShowPaths = () -> { };
	private Runnable onIncludeClogMaxed = () -> { };

	void setOnShowPaths(Runnable r)
	{
		onShowPaths = r;
	}

	void setOnIncludeClogMaxed(Runnable r)
	{
		onIncludeClogMaxed = r;
	}

	private JPanel clogDoneCard(ClogDoneData d)
	{
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.add(UiKit.wrapped("CLog Based Skilling complete!", FontManager.getRunescapeBoldFont(), UiKit.COMPLETE, TEXT_WIDTH - 15));
		card.add(Box.createVerticalStrut(4));
		card.add(UiKit.wrapped("Every skill you're training has all its skilling clogs (pets aside).",
			FontManager.getRunescapeFont(), UiKit.TEXT, TEXT_WIDTH - 15));
		if (!d.maxedLeft.isEmpty())
		{
			card.add(Box.createVerticalStrut(6));
			card.add(UiKit.wrapped("Your 99s still have missing clogs: " + String.join(", ", d.maxedLeft) + ".",
				FontManager.getRunescapeFont(), UiKit.GOLD, TEXT_WIDTH - 15));
			JButton include = UiKit.button("Include my 99s");
			include.addActionListener(e -> onIncludeClogMaxed.run());
			card.add(UiKit.buttonRow(include));
		}
		JButton other = UiKit.button("Choose another path");
		other.addActionListener(e -> onShowPaths.run());
		card.add(UiKit.buttonRow(other));
		UiKit.stretch(card);
		return card;
	}

	// ------------------------------------------------------------ first-run setup

	private java.util.function.Consumer<FirstRun> onFirstRun = f -> { };
	private FirstRun firstRunDraft;
	private PanelSnapshot lastSnap;

	void setOnFirstRun(java.util.function.Consumer<FirstRun> onFirstRun)
	{
		this.onFirstRun = onFirstRun;
	}

	/** Welcome card: one button that opens the step-by-step setup window. */
	private void addFirstRun(PanelSnapshot snap)
	{
		lastSnap = snap;
		if (firstRunDraft == null)
		{
			firstRunDraft = snap.firstRun.copy();
		}
		FirstRun f = firstRunDraft;
		add(UiKit.sectionHeader("Setup"));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.add(UiKit.wrapped("Welcome to Random Maxing", FontManager.getRunescapeBoldFont(), UiKit.GOLD, SETUP_WIDTH));
		card.add(Box.createVerticalStrut(4));
		card.add(UiKit.wrapped("One objective at a time to guide you to max. A short setup gets you started; it takes about a minute.",
			FontManager.getRunescapeFont(), UiKit.TEXT, SETUP_WIDTH));
		card.add(Box.createVerticalStrut(10));
		JButton begin = UiKit.button("Begin setup");
		begin.addActionListener(e -> SetupWizard.open(this, f, snap.xp, start ->
		{
			firstRunDraft = null;
			onFirstRun.accept(start);
		}));
		card.add(fullWidth(begin));
		UiKit.stretch(card);
		add(card);
	}

	private void rerenderFirstRun()
	{
		if (lastSnap != null)
		{
			update(lastSnap);
		}
	}

	private void finish()
	{
		revalidate();
		repaint();
	}

	// ------------------------------------------------------------ cards

	private JPanel objectiveCard(PanelSnapshot snap, Objective o)
	{
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

		String typeText = o.getType().getLabel().toUpperCase();
		if (o.getDifficulty() != null && !"Custom".equals(o.getDifficulty()))
		{
			typeText += " \u00B7 " + o.getDifficulty().toUpperCase();
		}
		JLabel type = UiKit.label(typeText, FontManager.getRunescapeSmallFont(), UiKit.ACTIVE);
		type.setAlignmentX(0f);
		card.add(type);
		if (o.getTag() != null)
		{
			JLabel tag = UiKit.label(UiKit.wrap(o.getTag(), TEXT_WIDTH), FontManager.getRunescapeFont(), UiKit.GOLD);
			UiKit.stretch(tag);
			card.add(tag);
		}

		if (!o.isMultiTask())
		{
			ObjectiveTask t = o.getTasks().get(0);
			int cur = Skills.xp(snap.xp, t.getSkill());

			JPanel head = new JPanel(new BorderLayout(8, 0));
			head.setOpaque(false);
			head.add(new JLabel(icons.large(t.getSkill())), BorderLayout.WEST);
			JPanel names = new JPanel();
			names.setLayout(new BoxLayout(names, BoxLayout.Y_AXIS));
			names.setOpaque(false);
			names.add(UiKit.label(t.getSkill().getName().toUpperCase(), FontManager.getRunescapeBoldFont(), Color.WHITE));
			// Wrapped so long titles ("Milestone challenge: reach level 99") aren't cut off beside the icon.
			names.add(UiKit.label(UiKit.wrap(o.getTitle(), TEXT_WIDTH - 50), FontManager.getRunescapeFont(), UiKit.GOLD));
			head.add(names, BorderLayout.CENTER);
			head.setBorder(BorderFactory.createEmptyBorder(4, 0, 6, 0));
			UiKit.stretch(head);
			card.add(head);

			addBar(card, t.getProgress(cur), t.getRequiredXp(), o.getProgressFraction(snap.xp));
			card.add(Box.createVerticalStrut(4));
			card.add(row("Level", Skills.level(cur) + (t.getTargetLevel() > 0 ? " → " + t.getTargetLevel() : ""), UiKit.TEXT));
		}
		else
		{
			JLabel title = UiKit.label(UiKit.wrap(o.getTitle(), TEXT_WIDTH), FontManager.getRunescapeBoldFont(), UiKit.GOLD);
			title.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
			UiKit.stretch(title);
			card.add(title);

			int done = o.countCompletedTasks(snap.xp);
			card.add(row(o.isAnyOf() ? "Skills done" : "Tasks done",
				done + " / " + o.getRequiredCount() + (o.isAnyOf() ? " (any)" : ""), Color.WHITE));
			addBar(card, o.getProgressXp(snap.xp), o.getRequiredXp(snap.xp), o.getProgressFraction(snap.xp));
			card.add(Box.createVerticalStrut(6));

			List<ObjectiveTask> shown = o.isAnyOf() ? closest(o, snap) : o.getTasks();
			if (o.isAnyOf())
			{
				card.add(leftLabel(UiKit.small("Closest to a level:")));
			}
			for (ObjectiveTask t : shown)
			{
				card.add(taskRow(snap, t));
			}
			if (o.isAnyOf() && o.getTasks().size() > shown.size())
			{
				card.add(leftLabel(UiKit.small("Any enabled skill counts (" + o.getTasks().size() + " total).")));
			}
		}

		card.add(Box.createVerticalStrut(4));
		card.add(row("Time on objective", UiKit.duration(snap.currentObjectiveMillis()), UiKit.TEXT));
		if (snap.showXpRate)
		{
			long rate = snap.xpPerHour();
			long eta = snap.millisToFinish();
			card.add(row("XP/hr", rate > 0 ? UiKit.num(rate) : "\u2013", Color.WHITE));
			card.add(row("Time to finish", eta >= 0 ? "~" + UiKit.duration(eta) : "\u2013", UiKit.TEXT));
		}
		card.add(Box.createVerticalStrut(8));

		JButton reroll = UiKit.button("Reroll objective");
		reroll.setToolTipText("Replace this objective with a new random one. Resets your streak.");
		reroll.addActionListener(e ->
		{
			int answer = JOptionPane.showConfirmDialog(this,
				"Reroll this objective? Your current streak will reset to 0.",
				"Random Maxing", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (answer == JOptionPane.YES_OPTION)
			{
				onReroll.run();
			}
		});
		card.add(fullWidth(reroll));

		UiKit.stretch(card);
		return card;
	}

	/** Which system is active: Random Roll or a pathway, with the pathway's status line. */
	private JPanel systemStrip(PanelSnapshot snap)
	{
		JPanel strip = new JPanel(new BorderLayout(6, 0));
		strip.setOpaque(false);
		strip.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
		com.randommaxing.pathway.PathwayId active = snap.paths == null ? null : snap.paths.active();
		strip.add(UiKit.badge(active, 20), BorderLayout.WEST);
		JPanel text = new JPanel(new GridLayout(0, 1));
		text.setOpaque(false);
		text.add(UiKit.label(active == null ? "Random Roll" : active.getDisplayName(), FontManager.getRunescapeBoldFont(), Color.WHITE));
		String status = active == null ? "Classic random assignments" : snap.paths.status;
		if (status != null)
		{
			text.add(UiKit.label(UiKit.wrap(status, TEXT_WIDTH - 40), FontManager.getRunescapeFont(), UiKit.MUTED));
		}
		strip.add(text, BorderLayout.CENTER);
		UiKit.stretch(strip);
		return strip;
	}

	private JPanel waitingCard(PanelSnapshot snap)
	{
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		JLabel l = UiKit.label(UiKit.wrap("Objective complete! Ready for your next random assignment?", TEXT_WIDTH),
			FontManager.getRunescapeFont(), UiKit.COMPLETE);
		UiKit.stretch(l);
		card.add(l);
		card.add(Box.createVerticalStrut(8));
		JButton next = UiKit.button("Generate Next Objective");
		next.addActionListener(e -> onNext.run());
		card.add(fullWidth(next));
		UiKit.stretch(card);
		return card;
	}

	private JPanel overallCard(PanelSnapshot snap)
	{
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		double frac = ProgressionService.maxProgress(snap.xp);
		long remaining = ProgressionService.xpToMaxTotal(snap.xp);
		long total = (long) Skills.MAX_XP * Skills.TRAINABLE.size();
		JPanel barWrap = new JPanel(new BorderLayout());
		barWrap.setOpaque(false);
		ProgressBar bar = UiKit.bar(total - remaining, total, UiKit.COMPLETE, 16);
		bar.setCenterLabel(UiKit.percent(frac));
		barWrap.add(bar);
		UiKit.stretch(barWrap);
		card.add(barWrap);
		card.add(Box.createVerticalStrut(4));
		card.add(row("Skills at 99", ProgressionService.maxedCount(snap.xp) + " / " + Skills.TRAINABLE.size(), Color.WHITE));
		card.add(row("XP to max", UiKit.num(remaining), Color.WHITE));
		card.add(row("Objectives completed", UiKit.num(snap.state.getTotalCompleted()), Color.WHITE));
		card.add(row("Current streak", String.valueOf(snap.state.getCurrentStreak()), Color.WHITE));
		com.randommaxing.model.PointsState points = snap.state.getPoints();
		int today = com.randommaxing.engine.PointsEngine.lastDays(points, 1, System.currentTimeMillis());
		card.add(row("Points", UiKit.num(points.getEarned()) + (today > 0 ? " (+" + UiKit.num(today) + " today)" : ""), Color.WHITE));
		UiKit.stretch(card);
		return card;
	}

	private JPanel maxedBanner(int completed)
	{
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(new Color(40, 34, 10));
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(UiKit.GOLD, 2), BorderFactory.createEmptyBorder(14, 8, 14, 8)));
		JLabel big = UiKit.label("MAXED!", FontManager.getRunescapeBoldFont().deriveFont(28f), UiKit.GOLD);
		big.setAlignmentX(0.5f);
		card.add(big);
		JLabel sub = UiKit.label("<html><center>Every skill is level 99.<br>"
			+ UiKit.num(completed) + " objectives completed.</center></html>", FontManager.getRunescapeFont(), Color.WHITE);
		sub.setAlignmentX(0.5f);
		sub.setHorizontalAlignment(SwingConstants.CENTER);
		card.add(sub);
		UiKit.stretch(card);
		return card;
	}

	// ------------------------------------------------------------ rows

	private void addBar(JPanel card, long value, long max, double fraction)
	{
		// Full numbers get their own row: next to a percentage inside the bar they get truncated.
		card.add(row("Progress", UiKit.num(value) + " / " + UiKit.num(max) + " XP", Color.WHITE));
		card.add(Box.createVerticalStrut(3));
		ProgressBar bar = UiKit.bar(value, max, fraction >= 1 ? UiKit.COMPLETE : UiKit.ACTIVE, 16);
		bar.setCenterLabel(UiKit.percent(fraction));
		JPanel wrap = new JPanel(new BorderLayout());
		wrap.setOpaque(false);
		wrap.add(bar);
		UiKit.stretch(wrap);
		card.add(wrap);
	}

	private JPanel taskRow(PanelSnapshot snap, ObjectiveTask t)
	{
		int cur = Skills.xp(snap.xp, t.getSkill());
		boolean complete = t.isComplete(cur);
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
		row.add(new JLabel(icons.small(t.getSkill())), BorderLayout.WEST);

		JPanel right = new JPanel(new GridLayout(2, 1, 0, 2));
		right.setOpaque(false);
		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		String target = t.getTargetLevel() > 0 ? "\u2192 " + t.getTargetLevel() : "+" + UiKit.shortNum(t.getRequiredXp());
		top.add(UiKit.label(t.getSkill().getName() + "  " + target, FontManager.getRunescapeFont(),
			complete ? UiKit.COMPLETE : Color.WHITE), BorderLayout.WEST);
		row.setToolTipText(String.format("%s: %s / %s XP (target %s XP)", t.getSkill().getName(),
			UiKit.num(t.getProgress(cur)), UiKit.num(t.getRequiredXp()), UiKit.num(t.getTargetXp())));
		top.add(UiKit.label(complete ? "Done" : UiKit.shortNum(t.getRemaining(cur)) + " left", FontManager.getRunescapeFont(),
			complete ? UiKit.COMPLETE : UiKit.TEXT), BorderLayout.EAST);
		right.add(top);
		right.add(UiKit.bar(t.getProgress(cur), t.getRequiredXp(), complete ? UiKit.COMPLETE : UiKit.ACTIVE, 6));
		row.add(right, BorderLayout.CENTER);
		UiKit.stretch(row);
		return row;
	}

	private List<ObjectiveTask> closest(Objective o, PanelSnapshot snap)
	{
		List<ObjectiveTask> sorted = new ArrayList<>(o.getTasks());
		sorted.sort((a, b) -> Double.compare(
			fraction(b, snap), fraction(a, snap)));
		return sorted.subList(0, Math.min(MAX_ANY_ROWS, sorted.size()));
	}

	private static double fraction(ObjectiveTask t, PanelSnapshot snap)
	{
		int req = t.getRequiredXp();
		return req <= 0 ? 1 : t.getProgress(Skills.xp(snap.xp, t.getSkill())) / (double) req;
	}

	private static JPanel row(String name, String value, Color color)
	{
		JPanel r = UiKit.statRow(name, value, color);
		UiKit.stretch(r);
		return r;
	}

	private static JPanel leftLabel(JLabel l)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		p.add(l, BorderLayout.WEST);
		UiKit.stretch(p);
		return p;
	}

	private static JPanel fullWidth(JButton b)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(b);
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, b.getPreferredSize().height));
		p.setAlignmentX(0f);
		return p;
	}

	private JPanel legend()
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 0));
		JLabel l = UiKit.label("<html><font color='#5DA35D'>■</font> 99 &nbsp; <font color='#DC8A00'>■</font> active"
			+ " &nbsp; bar = progress to 99</html>", FontManager.getRunescapeFont(), UiKit.MUTED);
		p.add(l, BorderLayout.WEST);
		UiKit.stretch(p);
		return p;
	}

	private static JPanel message(String text, Color color)
	{
		JPanel card = UiKit.card();
		card.setLayout(new BorderLayout());
		card.add(UiKit.label(UiKit.wrap(text, TEXT_WIDTH), FontManager.getRunescapeFont(), color));
		UiKit.stretch(card);
		return card;
	}

	/** Card for the current Collection Log objective, shared by Home and the Log tab. */
	private java.util.function.BiConsumer<com.randommaxing.bonus.BonusAction, String> onBonusAction = (a, id) -> { };
	private java.util.function.IntConsumer onHunt = id -> { };
	private Runnable onStartRuns = () -> { };
	private java.util.function.BiConsumer<Integer, Boolean> onOptional = (id, opt) -> { };
	private java.util.function.BiConsumer<com.randommaxing.bonus.RunType, Integer> onPatchCount = (t, n) -> { };

	public void setPatchCountAction(java.util.function.BiConsumer<com.randommaxing.bonus.RunType, Integer> c)
	{
		onPatchCount = c == null ? (t, n) -> { } : c;
	}

	public void setOptionalAction(java.util.function.BiConsumer<Integer, Boolean> c)
	{
		onOptional = c == null ? (id, opt) -> { } : c;
	}

	public void setStartRuns(Runnable r)
	{
		onStartRuns = r == null ? () -> { } : r;
	}

	public void setHuntAction(java.util.function.IntConsumer c)
	{
		onHunt = c == null ? id -> { } : c;
	}

	private java.util.function.Consumer<Boolean> onShowBox = bonus -> { };

	void setShowBox(java.util.function.Consumer<Boolean> c)
	{
		onShowBox = c == null ? bonus -> { } : c;
	}

	/** "Show XP box (hidden 12m)": why is in the label when it's short, and always in the tooltip. */
	static String showLabel(String text, String why)
	{
		String s = why == null ? null
			: why.equals("hidden until next login") ? "until login"
			: why.startsWith("hidden until") ? null
			: why.startsWith("hidden ") ? why.substring(7) + " left" : null;
		return s == null || s.length() > 12 ? text : text + " (" + s + ")";
	}

	private JButton showButton(String text, String why, boolean bonus)
	{
		JButton b = UiKit.button(showLabel(text, why));
		b.setToolTipText(why == null ? "You hid it from its Shift+right-click menu in game."
			: "Hidden from its Shift+right-click menu in game: " + why + ".");
		b.addActionListener(e -> onShowBox.accept(bonus));
		return b;
	}

	void setBonusAction(java.util.function.BiConsumer<com.randommaxing.bonus.BonusAction, String> c)
	{
		onBonusAction = c == null ? (a, id) -> { } : c;
	}

	static final String DISABLE_CONFIRM = "Stop this bonus objective from coming up?\n\nYou can turn it back on any time in the Settings tab, under Bonus objectives.";
	static final String IGNORE_SESSION_CONFIRM = "Ignore this bonus objective until you log out?\n\n"
		+ "Next time you log in it can come back, if it is still due.";

	/** The bonus objective card, what's waiting, and the run timers. */
	private void addBonus(PanelSnapshot snap)
	{
		com.randommaxing.bonus.BonusState st = snap.bonus.state;
		com.randommaxing.bonus.BonusObjective b = st.getCurrent();
		long now = snap.bonus.now;
		java.util.List<String[]> timers = new java.util.ArrayList<>();
		com.randommaxing.bonus.BonusSettings on = snap.bonus.settings;
		for (com.randommaxing.bonus.RunType t : com.randommaxing.bonus.RunType.values())
		{
			Long ready = st.getReadyAt().get(t.name());
			if (ready != null && (on == null || on.allows(com.randommaxing.bonus.BonusKind.forRun(t))))
			{
				long left = ready - now;
				String crop = t == com.randommaxing.bonus.RunType.HERB ? "Herbs" : t == com.randommaxing.bonus.RunType.TREE ? "Trees"
					: t == com.randommaxing.bonus.RunType.BIRDHOUSE ? "Birdhouses" : t == com.randommaxing.bonus.RunType.HESPORI ? "Hespori"
					: "Fruit trees";
				Long snoozed = st.getSnoozedUntil().get(t.name());
				com.randommaxing.bonus.RunType waits = on == null ? null : com.randommaxing.bonus.TimedActivities.waitsFor(st, on, t, now);
				timers.add(new String[]{crop, left > 0 ? UiKit.duration(left)
					: snoozed != null && snoozed > now ? "snoozed " + UiKit.duration(snoozed - now)
					: waits != null ? "waiting for " + (waits == com.randommaxing.bonus.RunType.HERB ? "herbs" : "birdhouses") : "ready"});
			}
		}
		com.randommaxing.bonus.FarmContract.Status contract = st.getContract();
		if (contract != null && (contract.step == com.randommaxing.bonus.FarmContract.Step.GROWING
			|| contract.step == com.randommaxing.bonus.FarmContract.Step.BUSY))
		{
			timers.add(new String[]{"Contract", contract.text + ", " + UiKit.duration(Math.max(0, contract.readyAt - now))});
		}
		for (java.util.Map.Entry<String, Long> g : st.getGuildTimers().entrySet())
		{
			long left = g.getValue() - now;
			timers.add(new String[]{"Guild " + g.getKey(), left > 0 ? UiKit.duration(left) : "ready"});
		}
		java.util.List<com.randommaxing.bonus.FarmContract.PatchInfo> patches = contract != null ? contract.patches : st.getGuildView();
		if (b == null && timers.isEmpty() && st.getQueue().isEmpty() && patches == null)
		{
			// Nothing to show yet: say what starts it, so an empty panel doesn't look broken.
			if (snap.bonus.timedOn)
			{
				add(UiKit.sectionHeader("Bonus objective"));
				JPanel card = CollectionLogView.card();
				card.add(CollectionLogView.text("Your runs aren't being timed yet.", Color.WHITE));
				card.add(CollectionLogView.text("Timing starts when you do a herb, tree, fruit tree or birdhouse run with the plugin "
					+ "on. After that it reminds you here each time the run is ready again.", UiKit.MUTED));
				card.add(CollectionLogView.text("Haven't done your runs in a while? Start now and they show up as ready to do.", UiKit.MUTED));
				JButton start = UiKit.button("Start tracking now");
				start.setToolTipText(UiKit.tooltip("Start tracking now",
					"Every run you turned on counts as ready now. Do it, and the timers carry on from there."));
				start.addActionListener(e -> onStartRuns.run());
				card.add(UiKit.buttonRow(start));
				add(card);
			}
			else if (snap.bonus.challengesOn)
			{
				add(UiKit.sectionHeader("Bonus objective"));
				JPanel card = CollectionLogView.card();
				card.add(CollectionLogView.text("Nothing yet. A random challenge can turn up when you start a new objective "
					+ "or get halfway through one.", UiKit.MUTED));
				add(card);
			}
			return;
		}
		add(UiKit.sectionHeader("Bonus objective"));
		JPanel card = CollectionLogView.card();
		java.util.List<com.randommaxing.bonus.BonusObjective> open = st.open();
		for (int i = 0; i < open.size(); i++)
		{
			if (i > 0)
			{
				add(card);
				add(Box.createVerticalStrut(6));
				card = CollectionLogView.card();
			}
			fillBonus(card, open.get(i), snap);
		}
		if (!open.isEmpty())
		{
			card.add(Box.createVerticalStrut(2));
		}
		else
		{
			card.add(CollectionLogView.text("No bonus objective right now.", UiKit.MUTED));
		}
		java.util.List<com.randommaxing.bonus.BonusObjective> waiting = new java.util.ArrayList<>(st.getQueue());
		waiting.removeAll(open);
		if (!waiting.isEmpty())
		{
			java.util.List<String> names = new java.util.ArrayList<>();
			for (com.randommaxing.bonus.BonusObjective q : waiting)
			{
				names.add(q.getTitle());
			}
			card.add(Box.createVerticalStrut(4));
			card.add(CollectionLogView.text("Up next: " + String.join(" \u00b7 ", names), UiKit.MUTED));
		}
		if (!timers.isEmpty())
		{
			card.add(Box.createVerticalStrut(4));
			JPanel rows = new JPanel(new GridLayout(0, 1, 0, 2));
			rows.setOpaque(false);
			rows.setAlignmentX(0f);
			for (String[] t : timers)
			{
				JPanel row = new JPanel(new java.awt.BorderLayout(6, 0));
				row.setOpaque(false);
				row.add(UiKit.label(t[0], FontManager.getRunescapeSmallFont(), UiKit.MUTED), java.awt.BorderLayout.WEST);
				row.add(UiKit.label(t[1], FontManager.getRunescapeSmallFont(), t[1].equals("ready") ? UiKit.ACTIVE : UiKit.TEXT),
					java.awt.BorderLayout.EAST);
				rows.add(row);
			}
			rows.setMaximumSize(new Dimension(Integer.MAX_VALUE, rows.getPreferredSize().height));
			card.add(rows);
		}
		if (patches != null)
		{
			addGuildPatches(card, patches, now);
		}
		add(card);
	}

	/** One bonus: what to do, its progress, and its snooze and ignore buttons. */
	private void fillBonus(JPanel card, com.randommaxing.bonus.BonusObjective b, PanelSnapshot snap)
	{
		com.randommaxing.bonus.BonusState st = snap.bonus.state;
		long now = snap.bonus.now;
		boolean timed = b.getCategory() == com.randommaxing.bonus.BonusCategory.TIMED;
		card.add(UiKit.label(b.getCategory().getLabel().toUpperCase(), FontManager.getRunescapeSmallFont(), UiKit.ACTIVE));
		JLabel title = UiKit.label(UiKit.wrap(b.getTitle(), TEXT_WIDTH), FontManager.getRunescapeFont(), UiKit.GOLD);
		UiKit.stretch(title);
		card.add(title);
		String progress = b.progressText(snap.xp);
		if (progress.length() > 16)
		{
			// Too long to sit beside the label: its own line.
			card.add(CollectionLogView.text("Progress: " + progress, UiKit.TEXT));
		}
		else
		{
			card.add(CollectionLogView.row("Progress", progress));
		}
		card.add(CollectionLogView.bar((long) Math.round(b.fraction(snap.xp) * 1000), 1000));
		boolean farmContract = b.getKind() == com.randommaxing.bonus.BonusKind.FARM_CONTRACT || b.getKind() == com.randommaxing.bonus.BonusKind.GUILD_PATCHES;
		long cycle = farmContract ? com.randommaxing.bonus.FarmContract.SNOOZE_MS : 0;
		if (timed)
		{
			long readySince = 0;
			for (com.randommaxing.bonus.RunType t : b.runs())
			{
				readySince = Math.max(readySince, st.getReadyAt().getOrDefault(t.name(), 0L));
				cycle = Math.max(cycle, com.randommaxing.bonus.TimedActivities.cycleMs(st, t));
			}
			if (readySince > 0 && readySince <= now)
			{
				card.add(CollectionLogView.row("Ready for", UiKit.duration(now - readySince)));
			}
		}
		else
		{
			card.add(CollectionLogView.row("Came up", b.getTrigger().getLabel().toLowerCase()));
		}
		card.add(CollectionLogView.row("Reward", "+" + snap.bonus.points + " points"));
		if (b.isLearning())
		{
			// Count not known yet: ask, instead of only counting the run.
			card.add(Box.createVerticalStrut(4));
			card.add(CollectionLogView.text("How many do you do per run? Not sure: this run counts them.", UiKit.MUTED));
			for (com.randommaxing.bonus.RunType t : b.runs())
			{
				if (b.unknown(t))
				{
					JPanel row = new JPanel(new GridLayout(1, 2, 6, 0));
					row.setOpaque(false);
					row.add(UiKit.label(SetupWizard.patchNoun(t) + ":", FontManager.getRunescapeSmallFont(), UiKit.TEXT));
					row.add(SetupWizard.patchCombo(t, 0, n -> onPatchCount.accept(t, n)));
					row.setAlignmentX(0f);
					row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
					card.add(row);
				}
			}
		}

		// Snooze = remind me later; Dismiss = stop reminding me about this one. Same words as the box menu.
		JButton snooze = UiKit.smallButton("Snooze \u25BE");
		snooze.setToolTipText(UiKit.tooltip("Snooze", "Not now, but I'll do it. No points, not a dismissal."
			+ (timed ? " Your planting times aren't changed." : "")));
		javax.swing.JPopupMenu snoozeMenu = new javax.swing.JPopupMenu();
		javax.swing.JMenuItem hour = new javax.swing.JMenuItem("1 hour");
		hour.addActionListener(e -> onBonusAction.accept(com.randommaxing.bonus.BonusAction.SNOOZE_HOUR, b.getId()));
		snoozeMenu.add(hour);
		if (timed && !farmContract)
		{
			javax.swing.JMenuItem nextCycle = new javax.swing.JMenuItem("Until next cycle (" + UiKit.duration(cycle) + ")");
			nextCycle.setToolTipText("Skip this time: it comes back after one growth cycle if the run is still waiting.");
			nextCycle.addActionListener(e -> onBonusAction.accept(com.randommaxing.bonus.BonusAction.SNOOZE, b.getId()));
			snoozeMenu.add(nextCycle);
		}
		snooze.addActionListener(e -> snoozeMenu.show(snooze, 0, snooze.getHeight()));

		JButton ignore = UiKit.smallButton("Dismiss \u25BE");
		ignore.setToolTipText(UiKit.tooltip("Dismiss", "Stop reminding me about this objective, until I log out or for good."));
		javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
		javax.swing.JMenuItem forTask = new javax.swing.JMenuItem("For this task");
		forTask.setToolTipText("Not again until your next main task. It can come back then if it's still due.");
		forTask.addActionListener(e -> onBonusAction.accept(com.randommaxing.bonus.BonusAction.IGNORE_FOR_OBJECTIVE, b.getId()));
		javax.swing.JMenuItem untilLogout = new javax.swing.JMenuItem("Until logout");
		untilLogout.setToolTipText("Not again this login. Next time you log in it can come back if it's still due.");
		untilLogout.addActionListener(e ->
		{
			if (confirm(IGNORE_SESSION_CONFIRM))
			{
				onBonusAction.accept(com.randommaxing.bonus.BonusAction.IGNORE_FOR_SESSION, b.getId());
			}
		});
		javax.swing.JMenuItem disable = new javax.swing.JMenuItem("Disable permanently\u2026");
		disable.setToolTipText("Turns this kind off in the Settings tab (Bonus objectives); one tick there brings it back.");
		disable.addActionListener(e ->
		{
			if (confirm(DISABLE_CONFIRM))
			{
				onBonusAction.accept(com.randommaxing.bonus.BonusAction.DISABLE, b.getId());
			}
		});
		menu.add(forTask);
		menu.add(untilLogout);
		menu.add(disable);
		ignore.addActionListener(e -> menu.show(ignore, 0, ignore.getHeight()));
		card.add(UiKit.buttonsRow(snooze, ignore));
		if (!b.runs().isEmpty() && !b.isLearning())
		{
			card.add(UiKit.buttonsRow(didThis(b)));
		}
	}

	private java.util.function.BiConsumer<String, com.randommaxing.bonus.RunType> onRunDone = (id, part) -> { };

	void setOnRunDone(java.util.function.BiConsumer<String, com.randommaxing.bonus.RunType> action)
	{
		onRunDone = action;
	}

	/** For a run the plugin didn't see all of: mark it, or one part of it, finished. */
	private JButton didThis(com.randommaxing.bonus.BonusObjective b)
	{
		java.util.List<com.randommaxing.bonus.RunType> parts = b.runs();
		JButton done = UiKit.smallButton(parts.size() > 1 ? "I did this \u25BE" : "I did this");
		done.setToolTipText(UiKit.tooltip("I did this", "Use it if the count missed some, for example because the client closed."));
		if (parts.size() == 1)
		{
			done.addActionListener(e -> onRunDone.accept(b.getId(), parts.get(0)));
			return done;
		}
		javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
		for (com.randommaxing.bonus.RunType t : parts)
		{
			javax.swing.JMenuItem item = new javax.swing.JMenuItem("All my " + SetupWizard.patchNoun(t).toLowerCase());
			item.addActionListener(e -> onRunDone.accept(b.getId(), t));
			menu.add(item);
		}
		done.addActionListener(e -> menu.show(done, 0, done.getHeight()));
		return done;
	}

	private boolean guildOpen;

	/** What's in each Farming Guild patch, folded away until clicked. */
	private void addGuildPatches(JPanel card, java.util.List<com.randommaxing.bonus.FarmContract.PatchInfo> patches, long now)
	{
		JPanel list = new JPanel(new GridLayout(0, 1, 0, 2));
		list.setOpaque(false);
		list.setAlignmentX(0f);
		for (com.randommaxing.bonus.FarmContract.PatchInfo p : patches)
		{
			boolean ready = p.readyAt > 0 && p.readyAt <= now;
			String text = p.readyAt == 0 ? p.text : p.text + (ready ? ", ready" : ", " + UiKit.duration(p.readyAt - now));
			JPanel row = new JPanel(new java.awt.BorderLayout(6, 0));
			row.setOpaque(false);
			row.add(UiKit.label(p.label, FontManager.getRunescapeSmallFont(), p.forContract ? UiKit.GOLD : UiKit.MUTED),
				java.awt.BorderLayout.WEST);
			row.add(UiKit.label(text, FontManager.getRunescapeSmallFont(), ready ? UiKit.ACTIVE : UiKit.TEXT),
				java.awt.BorderLayout.EAST);
			list.add(row);
		}
		list.setMaximumSize(new Dimension(Integer.MAX_VALUE, list.getPreferredSize().height));
		list.setVisible(guildOpen);
		JButton toggle = UiKit.smallButton(guildOpen ? "Guild patches \u25B4" : "Guild patches \u25BE");
		toggle.setToolTipText(UiKit.tooltip("Guild patches",
			"What's growing in the Farming Guild. A crop that's ready can finish your next contract straight away."));
		toggle.addActionListener(e ->
		{
			guildOpen = !guildOpen;
			list.setVisible(guildOpen);
			toggle.setText(guildOpen ? "Guild patches \u25B4" : "Guild patches \u25BE");
			card.revalidate();
		});
		card.add(Box.createVerticalStrut(4));
		card.add(UiKit.buttonsRow(toggle));
		card.add(Box.createVerticalStrut(3));
		card.add(list);
	}

	void openGuildPatches()
	{
		guildOpen = true;
	}

	private boolean confirm(String text)
	{
		return JOptionPane.showConfirmDialog(this, text, "Random Maxing", JOptionPane.YES_NO_OPTION,
			JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
	}

	static JPanel logCard(LogPanelData d, LogActions actions, boolean offerNew)
	{
		JPanel card = CollectionLogView.card();
		com.randommaxing.clog.LogObjective o = d.state.getCurrent();
		if (o == null)
		{
			card.add(CollectionLogView.text("No Collection Log objective.", UiKit.MUTED));
			if (offerNew)
			{
				JButton b = UiKit.button("New Collection Log objective");
				b.addActionListener(e -> actions.newObjective());
				card.add(UiKit.buttonRow(b));
			}
			return card;
		}
		JLabel type = UiKit.label(o.getType().getLabel().toUpperCase(), FontManager.getRunescapeSmallFont(), UiKit.ACTIVE);
		card.add(type);
		JLabel title = UiKit.label(UiKit.wrap(o.getTitle(), TEXT_WIDTH), FontManager.getRunescapeFont(), UiKit.GOLD);
		UiKit.stretch(title);
		card.add(title);
		if (d.progress != null)
		{
			card.add(CollectionLogView.row("Progress", d.progress.have + " / " + d.progress.need));
			card.add(CollectionLogView.bar(d.progress.have, d.progress.need));
		}
		if (o.hasXpBackup())
		{
			int need = o.getBackupTargetXp() - o.getBackupStartXp();
			int have = Math.max(0, Math.min(need, d.backupXpNow - o.getBackupStartXp()));
			card.add(Box.createVerticalStrut(4));
			card.add(CollectionLogView.text("Or the XP backup, if you go dry:", UiKit.MUTED));
			card.add(CollectionLogView.row("Backup XP", String.format("%,d / %,d", have, need)));
			card.add(CollectionLogView.bar(have, need));
		}
		JButton reroll = UiKit.button(o.getType() == com.randommaxing.clog.LogObjectiveType.SKILL_CLOG
			? "Reroll skilling clog" : "Reroll Collection Log objective");
		reroll.addActionListener(e -> actions.reroll());
		card.add(UiKit.buttonRow(reroll));
		return card;
	}

	/** Right-click a clog: copy its name, or open its OSRS Wiki page in your browser. */
	static void addClogMenu(JLabel l, int itemId, String name)
	{
		javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
		javax.swing.JMenuItem copy = new javax.swing.JMenuItem("Copy name");
		copy.addActionListener(e -> java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new java.awt.datatransfer.StringSelection(name), null));
		javax.swing.JMenuItem wiki = new javax.swing.JMenuItem("Open wiki page");
		wiki.addActionListener(e -> net.runelite.client.util.LinkBrowser.browse(com.randommaxing.clog.ClogSheet.wikiUrl(itemId)));
		menu.add(copy);
		menu.add(wiki);
		l.setComponentPopupMenu(menu);
	}

	/** Missing Collection Log items you can get by training this skill (information only). */
	private void addSkillCollections(Skill skill, LogPanelData log)
	{
		List<com.randommaxing.clog.SkillCollections.Group> groups =
			com.randommaxing.clog.SkillCollections.forSkill(skill.name(), log.structure, log.state);
		if (groups.isEmpty())
		{
			return;
		}
		add(UiKit.sectionHeader("CLog based skilling \u00B7 " + skill.getName()));
		JPanel card = CollectionLogView.card();
		java.util.Set<Integer> pets = log.petsRequired ? java.util.Collections.emptySet()
			: com.randommaxing.clog.SkillCollections.pets(log.structure);
		java.util.Set<Integer> rare = log.rareRequired ? java.util.Collections.emptySet()
			: com.randommaxing.clog.SkillCollections.rare(log.structure);
		java.util.Set<Integer> optionalIds = com.randommaxing.clog.SkillCollections.optional(log.structure, log.state,
			log.petsRequired, log.rareRequired);
		com.randommaxing.clog.LogObjective goal = log.state.getCurrent();
		// Items can be picked to hunt only while this skill's skilling clog is the goal.
		boolean canHunt = goal != null && goal.getType() == com.randommaxing.clog.LogObjectiveType.SKILL_CLOG
			&& skill.name().equals(goal.getSkill());
		java.util.List<Integer> hunting = canHunt ? goal.getHunting() : java.util.Collections.emptyList();
		if (canHunt)
		{
			card.add(CollectionLogView.text(hunting.isEmpty()
				? "Want a specific one? Click items to go for just those."
				: "Going for the items with a gold box. Click one again to drop it.", UiKit.MUTED));
			card.add(Box.createVerticalStrut(4));
		}
		int done = 0;
		boolean unsynced = false;
		for (com.randommaxing.clog.SkillCollections.Group g : groups)
		{
			List<Integer> missing = g.missing(log.state);
			if (g.synced && missing.isEmpty())
			{
				done++;
				continue;
			}
			unsynced |= !g.synced;
			boolean optional = optionalIds.containsAll(missing);
			String count = !g.synced ? "not synced" : missing.size() + " missing" + (optional ? " (optional)" : "");
			card.add(CollectionLogView.row(g.title, count));
			JPanel icons = new JPanel(new GridLayout(0, 6, 2, 2));
			icons.setOpaque(false);
			for (int id : missing)
			{
				JLabel l = new JLabel();
				l.setPreferredSize(new Dimension(32, 30));
				l.setHorizontalAlignment(SwingConstants.CENTER);
				String name = log.structure.name(id);
				String status = name + (g.synced ? " (missing)" : " (not confirmed)")
					+ (!optionalIds.contains(id) ? (log.state.getMarkedRequired().contains(id) ? " \u00B7 required (your choice)" : "")
						: log.state.getMarkedOptional().contains(id) ? " \u00B7 optional (your choice)"
						: pets.contains(id) ? " \u00B7 pet: optional" : " \u00B7 very rare: optional");
				String hint = com.randommaxing.clog.ClogSheet.hint(id);
				boolean hunted = hunting.contains(id);
				if (canHunt)
				{
					String click = hunted ? "Click to stop going for this one." : "Click to go for this one. You can pick more than one.";
					hint = hint == null ? click : hint + " " + click;
					l.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
					if (hunted)
					{
						l.setBorder(javax.swing.BorderFactory.createLineBorder(UiKit.GOLD, 2));
					}
					l.addMouseListener(new java.awt.event.MouseAdapter()
					{
						@Override
						public void mouseClicked(java.awt.event.MouseEvent e)
						{
							if (javax.swing.SwingUtilities.isLeftMouseButton(e))
							{
								onHunt.accept(id);
							}
						}
					});
				}
				boolean isOptional = optionalIds.contains(id);
				String need = isOptional ? status + " \u00b7 optional" : status + " \u00b7 needed";
				l.setToolTipText(hint == null ? need : UiKit.tooltip(need, hint));
				addClogMenu(l, id, name);
				javax.swing.JMenuItem toggle = new javax.swing.JMenuItem(isOptional ? "Make required" : "Make optional");
				toggle.setToolTipText(isOptional ? "Goals can ask for this one." : "Goals never ask for this one, but getting it still counts.");
				toggle.addActionListener(e -> onOptional.accept(id, !isOptional));
				l.getComponentPopupMenu().addSeparator();
				l.getComponentPopupMenu().add(toggle);
				java.awt.image.BufferedImage img = itemIcons.apply(id);
				if (img != null)
				{
					l.setIcon(new ClogIcon(img, isOptional));
					if (img instanceof net.runelite.client.util.AsyncBufferedImage)
					{
						((net.runelite.client.util.AsyncBufferedImage) img).onLoaded(l::repaint);
					}
				}
				else
				{
					l.setText("?");
					l.setForeground(UiKit.MUTED);
				}
				icons.add(l);
			}
			icons.setAlignmentX(0f);
			card.add(icons);
			card.add(Box.createVerticalStrut(4));
		}
		if (done > 0)
		{
			card.add(CollectionLogView.text(done + (done == 1 ? " collection" : " collections") + " complete \u2713", UiKit.COMPLETE));
		}
		if (unsynced)
		{
			card.add(CollectionLogView.text("Not synced: open that page in your Collection Log.", UiKit.MUTED));
		}
		add(card);
	}
}
