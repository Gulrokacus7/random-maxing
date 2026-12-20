package com.randommaxing.ui;

import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.CompletedObjective;
import com.randommaxing.model.ProgressionState;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Points, statistics, the skill table and the objective history. */
final class StatsView extends JPanel
{
	private static final int HISTORY_ROWS = 50;

	private final SkillIcons icons;
	private final SkillsView skills;

	StatsView(SkillIcons icons)
	{
		this.icons = icons;
		this.skills = new SkillsView(icons);
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
	}

	/** Skill icons that fit beside a history row's text. */
	private static final int HISTORY_ICONS = 4;

	/** Room for a reason beside its points. */
	private static final int REASON_WIDTH = 165;

	private static final java.time.format.DateTimeFormatter DAY = java.time.format.DateTimeFormatter.ofPattern("MMM d");

	/** The points score: total, recent days, where it came from and the latest gains. */
	private void addPoints(PanelSnapshot snap)
	{
		com.randommaxing.model.PointsState p = snap.state.getPoints();
		long now = System.currentTimeMillis();
		add(UiKit.sectionHeader("Points"));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.add(UiKit.statRow("Total", UiKit.num(p.getEarned()), UiKit.GOLD));
		card.add(stat("Today", UiKit.num(com.randommaxing.engine.PointsEngine.lastDays(p, 1, now))));
		card.add(stat("Last 7 days", UiKit.num(com.randommaxing.engine.PointsEngine.lastDays(p, 7, now))));
		if (p.getBestDay() != null)
		{
			card.add(stat("Best day", UiKit.num(p.getBestDayPoints()) + " (" + java.time.LocalDate.parse(p.getBestDay()).format(DAY) + ")"));
		}
		int next10 = (snap.state.getCurrentStreak() / 10 + 1) * 10;
		card.add(stat("At a streak of " + next10, "+" + com.randommaxing.engine.PointsEngine.forObjective(next10)));
		if (p.getEarned() > 0)
		{
			card.add(UiKit.subHeader("From"));
			for (com.randommaxing.engine.PointsEngine.Source s : com.randommaxing.engine.PointsEngine.Source.values())
			{
				int n = p.getSources().getOrDefault(s.name(), 0);
				if (n > 0)
				{
					card.add(stat(s.getLabel(), UiKit.num(n)));
				}
			}
			int earlier = com.randommaxing.engine.PointsEngine.earlier(p);
			if (earlier > 0)
			{
				card.add(stat("Earlier", UiKit.num(earlier)));
			}
		}
		List<com.randommaxing.model.PointsState.PointsEntry> log = p.getLog();
		if (!log.isEmpty())
		{
			card.add(UiKit.subHeader("Latest"));
			for (int i = log.size() - 1, n = 0; i >= 0 && n < 5; i--, n++)
			{
				com.randommaxing.model.PointsState.PointsEntry e = log.get(i);
				JPanel row = new JPanel(new BorderLayout(6, 0));
				row.setOpaque(false);
				row.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
				JLabel reason = UiKit.label(e.getReason(), FontManager.getRunescapeFont(), UiKit.TEXT);
				if (reason.getPreferredSize().width > REASON_WIDTH)
				{
					// Too long for one line: wrap it, so it doesn't run under the points.
					reason.setText(UiKit.wrap(e.getReason(), REASON_WIDTH * 3 / 4));
				}
				row.add(reason, BorderLayout.CENTER);
				JLabel amount = UiKit.label("+" + e.getAmount(), FontManager.getRunescapeFont(),
					new Color(90, 200, 90));
				amount.setVerticalAlignment(javax.swing.SwingConstants.TOP);
				row.add(amount, BorderLayout.EAST);
				card.add(row);
			}
		}
		for (java.awt.Component c : card.getComponents())
		{
			if (c instanceof javax.swing.JComponent)
			{
				((javax.swing.JComponent) c).setAlignmentX(0f);
			}
			if (c instanceof JButton)
			{
				c.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
			}
		}
		UiKit.stretch(card);
		add(card);
	}

	void update(PanelSnapshot snap)
	{
		removeAll();
		if (!snap.loggedIn)
		{
			JLabel l = UiKit.small("Log in to see your statistics.");
			l.setBorder(BorderFactory.createEmptyBorder(10, 4, 0, 0));
			add(l);
			revalidate();
			repaint();
			return;
		}
		ProgressionState st = snap.state;

		addPoints(snap);

		add(UiKit.sectionHeader("Statistics"));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		long time = st.getTotalActiveMillis();
		card.add(stat("Objectives completed", UiKit.num(st.getTotalCompleted())));
		card.add(stat("Objective XP earned", UiKit.num(st.getTotalObjectiveXp())));
		card.add(stat("Current streak", String.valueOf(st.getCurrentStreak())));
		card.add(stat("Longest streak", String.valueOf(st.getLongestStreak())));
		card.add(stat("Rerolls", String.valueOf(st.getRerolls())));
		card.add(stat("Time on objectives", UiKit.duration(time + snap.currentObjectiveMillis())));
		card.add(stat("Avg. time per objective", st.getTotalCompleted() == 0 ? "-" : UiKit.duration(time / st.getTotalCompleted())));
		card.add(stat("Skills at 99", ProgressionService.maxedCount(snap.xp) + " / " + Skills.TRAINABLE.size()));
		card.add(stat("XP to max", UiKit.num(ProgressionService.xpToMaxTotal(snap.xp))));
		card.add(stat("Overall progress", UiKit.percent(ProgressionService.maxProgress(snap.xp))));
		if (st.getStartedAt() > 0)
		{
			card.add(stat("Journey started", new SimpleDateFormat("MMM d, yyyy").format(new Date(st.getStartedAt()))));
		}
		UiKit.stretch(card);
		add(card);

		add(UiKit.sectionHeader("By path"));
		JPanel by = UiKit.card();
		by.setLayout(new BoxLayout(by, BoxLayout.Y_AXIS));
		if (st.getPathwayCompleted().isEmpty())
		{
			by.add(stat("No objectives completed yet", ""));
		}
		st.getPathwayCompleted().entrySet().stream()
			.sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
			.forEach(e -> by.add(stat(systemName(e.getKey()),
				e.getValue() + " \u00B7 " + UiKit.shortNum(st.getPathwayXp().getOrDefault(e.getKey(), 0L)) + " XP")));
		UiKit.stretch(by);
		add(by);

		if (snap.bonus != null && snap.bonus.state != null)
		{
			addBonusStats(snap.bonus.state);
		}

		if (snap.harvest != null)
		{
			addHarvest(snap.harvest);
		}

		skills.update(snap);
		UiKit.stretch(skills);
		add(skills);

		add(UiKit.sectionHeader("History"));
		List<CompletedObjective> history = st.getHistory();
		if (history.isEmpty())
		{
			JLabel l = UiKit.small("No objectives completed yet.");
			l.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 0));
			add(l);
		}
		int shown = 0;
		int number = st.getTotalCompleted();
		for (int i = history.size() - 1; i >= 0 && shown < HISTORY_ROWS; i--, shown++, number--)
		{
			add(historyRow(history.get(i), number));
		}

		revalidate();
		repaint();
	}

	static String systemName(String key)
	{
		com.randommaxing.pathway.PathwayId id = com.randommaxing.pathway.PathwayId.fromId(key);
		return id == null ? "Random Roll" : id.getDisplayName();
	}

	private static String shortSystem(String pathway)
	{
		com.randommaxing.pathway.PathwayId id = com.randommaxing.pathway.PathwayId.fromId(pathway);
		if (id == null)
		{
			return "Roll";
		}
		return id.getDisplayName().replace("Random ", "").replace("Skill ", "").replace(" Mode", "")
			.replace(" Maxing", "").replace(" Journey", "").replace("Weighted Random", "Weighted");
	}

	/** Full record: system, type, difficulty, dates, time, and each skill's start / target / end XP. */
	private static String historyTooltip(CompletedObjective c)
	{
		StringBuilder sb = new StringBuilder("<html><b>").append(c.getTitle()).append("</b><br>");
		sb.append(systemName(c.getPathway())).append(" \u00B7 ").append(c.getType().getLabel());
		if (c.getDifficulty() != null)
		{
			sb.append(" \u00B7 ").append(c.getDifficulty());
		}
		sb.append("<br>Completed ").append(new SimpleDateFormat("MMM d yyyy, HH:mm").format(new Date(c.getCompletedAt())));
		if (c.getActiveMillis() > 0)
		{
			sb.append(" \u00B7 took ").append(UiKit.duration(c.getActiveMillis()));
		}
		for (com.randommaxing.model.TaskRecord t : c.getTasks())
		{
			String name;
			try
			{
				name = Skill.valueOf(t.getSkill()).getName();
			}
			catch (IllegalArgumentException e)
			{
				name = t.getSkill();
			}
			sb.append("<br>").append(name).append(": ").append(UiKit.num(t.getStartXp())).append(" \u2192 ")
				.append(UiKit.num(t.getEndXp())).append(" (target ").append(UiKit.num(t.getTargetXp())).append(")");
		}
		return sb.append("</html>").toString();
	}

	/** Bonus objectives: totals, then per kind (timed activities and random challenges apart). */
	private void addHarvest(com.randommaxing.harvest.HarvestLog h)
	{
		add(UiKit.sectionHeader("Harvested"));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.add(h.getSince() == 0 ? stat("Nothing yet", "")
			: stat("Counting since", new SimpleDateFormat("MMM d, yyyy").format(new Date(h.getSince()))));
		for (com.randommaxing.harvest.Produce.Group g : com.randommaxing.harvest.Produce.Group.values())
		{
			if (h.of(g) > 0)
			{
				card.add(UiKit.subHeader(g.label + ": " + UiKit.num(h.of(g))));
				java.util.Arrays.stream(com.randommaxing.harvest.Produce.values()).filter(p -> p.group == g && h.of(p) > 0)
					.sorted((a, b) -> Integer.compare(h.of(b), h.of(a))).forEach(p -> card.add(stat(p.label, UiKit.num(h.of(p)))));
			}
		}
		if (h.getBirdhouses() > 0)
		{
			card.add(UiKit.subHeader("Birdhouses: " + UiKit.num(h.getBirdhouses())));
			card.add(stat("Nests", UiKit.num(h.getNests())));
			card.add(stat("Feathers", UiKit.num(h.getFeathers())));
		}
		UiKit.stretch(card);
		add(card);
	}

	private void addBonusStats(com.randommaxing.bonus.BonusState b)
	{
		add(UiKit.sectionHeader("Bonus objectives"));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.add(stat("Completed", String.valueOf(b.getCompleted())));
		card.add(stat("Snoozed", String.valueOf(b.getSnoozed())));
		card.add(stat("Ignored", String.valueOf(b.getIgnored())));
		if (b.getDismissed() > 0)
		{
			card.add(stat("Dismissed (older versions)", String.valueOf(b.getDismissed())));
		}
		for (com.randommaxing.bonus.BonusCategory c : com.randommaxing.bonus.BonusCategory.values())
		{
			boolean header = false;
			for (com.randommaxing.bonus.BonusKind k : com.randommaxing.bonus.BonusKind.values())
			{
				if (k.getCategory() != c)
				{
					continue;
				}
				int done = b.getCompletedByKind().getOrDefault(k.name(), 0);
				int snoozed = b.getSnoozedByKind().getOrDefault(k.name(), 0);
				int ignored = b.getIgnoredByKind().getOrDefault(k.name(), 0);
				if (done + snoozed + ignored == 0)
				{
					continue;
				}
				if (!header)
				{
					card.add(UiKit.subHeader(c == com.randommaxing.bonus.BonusCategory.TIMED ? "Timed activities" : "Random challenges"));
					header = true;
				}
				String extra = (snoozed > 0 ? " \u00b7 " + snoozed + " snoozed" : "") + (ignored > 0 ? " \u00b7 " + ignored + " ignored" : "");
				card.add(stat(k.getLabel(), done + " done" + extra));
			}
		}
		UiKit.stretch(card);
		add(card);
	}

	private static JPanel stat(String name, String value)
	{
		JPanel r = UiKit.statRow(name, value, Color.WHITE);
		UiKit.stretch(r);
		return r;
	}

	private JPanel historyRow(CompletedObjective c, int number)
	{
		JPanel row = new JPanel(new BorderLayout(4, 2));
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 1, 0, ColorScheme.DARK_GRAY_COLOR),
			BorderFactory.createEmptyBorder(5, 6, 5, 6)));

		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		top.add(UiKit.label("#" + number + "  " + c.getTitle(), FontManager.getRunescapeFont(), Color.WHITE), BorderLayout.CENTER);
		row.add(top, BorderLayout.NORTH);

		JPanel iconsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
		iconsRow.setOpaque(false);
		int shown = 0;
		for (String name : c.getSkills())
		{
			if (shown == HISTORY_ICONS && c.getSkills().size() > HISTORY_ICONS + 1)
			{
				// The rest are in the tooltip: more icons would run under the text beside them.
				iconsRow.add(UiKit.label("+" + (c.getSkills().size() - shown), FontManager.getRunescapeSmallFont(), UiKit.MUTED));
				break;
			}
			shown++;
			try
			{
				Skill s = Skill.valueOf(name);
				JLabel icon = new JLabel(icons.small(s));
				icon.setToolTipText(s.getName());
				iconsRow.add(icon);
			}
			catch (IllegalArgumentException ignored)
			{
				// skill renamed or removed from the API; skip the icon
			}
		}
		row.add(iconsRow, BorderLayout.WEST);

		String meta = shortSystem(c.getPathway()) + " \u00B7 " + UiKit.shortNum(c.getXpGained()) + " XP";
		if (c.getActiveMillis() > 0)
		{
			meta += " \u00B7 " + UiKit.duration(c.getActiveMillis());
		}
		JLabel m = UiKit.label(meta, FontManager.getRunescapeFont(), UiKit.MUTED);
		row.add(m, BorderLayout.EAST);
		row.setToolTipText(historyTooltip(c));
		UiKit.stretch(row);
		return row;
	}
}
