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
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Statistics and the objective history. */
final class StatsView extends JPanel
{
	private static final int HISTORY_ROWS = 50;

	private final SkillIcons icons;
	private final Runnable onReset;
	private Runnable onFullReset = () -> { };

	void setOnFullReset(Runnable r)
	{
		onFullReset = r;
	}

	StatsView(SkillIcons icons, Runnable onReset)
	{
		this.icons = icons;
		this.onReset = onReset;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
	}

	private PointsActions pointsActions = PointsActions.NONE;

	void setPointsActions(PointsActions a)
	{
		pointsActions = a == null ? PointsActions.NONE : a;
	}

	/** Slayer-style points: balance, how to earn, what to spend on, recent transactions. */
	private void addPoints(PanelSnapshot snap)
	{
		com.randommaxing.model.PointsState p = snap.state.getPoints();
		add(UiKit.sectionHeader("Points"));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.add(stat("Balance", UiKit.num(p.getBalance())));
		card.add(stat("Earned / spent", UiKit.num(p.getEarned()) + " / " + UiKit.num(p.getSpent())));
		int streak = snap.state.getCurrentStreak();
		int next10 = (streak / 10 + 1) * 10;
		card.add(stat("Next streak bonus", "#" + next10 + ": +" + com.randommaxing.engine.PointsEngine.forObjective(next10)));
		card.add(Box.createVerticalStrut(4));
		card.add(UiKit.small(UiKit.wrap("10 per objective, more for streaks and bonuses.", 150)));
		card.add(Box.createVerticalStrut(6));

		String chosen = p.getChosenNext();
		if (chosen != null)
		{
			card.add(UiKit.small("Next objective: " + Skill.valueOf(chosen).getName()));
		}
		else
		{
			javax.swing.JComboBox<String> pick = new javax.swing.JComboBox<>();
			for (Skill s : Skills.TRAINABLE)
			{
				if (snap.enabledSkills.contains(s))
				{
					pick.addItem(s.getName());
				}
			}
			UiKit.styleCombo(pick);
			pick.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, pick.getPreferredSize().height));
			JButton choose = UiKit.button("Choose next skill (" + com.randommaxing.engine.PointsEngine.CHOOSE_NEXT_COST + ")");
			choose.setEnabled(p.getBalance() >= com.randommaxing.engine.PointsEngine.CHOOSE_NEXT_COST && pick.getItemCount() > 0);
			choose.addActionListener(e ->
			{
				Object sel = pick.getSelectedItem();
				for (Skill s : Skills.TRAINABLE)
				{
					if (s.getName().equals(sel))
					{
						pointsActions.chooseNext(s);
					}
				}
			});
			card.add(pick);
			card.add(Box.createVerticalStrut(3));
			card.add(choose);
		}
		for (com.randommaxing.engine.PointsEngine.Unlock u : com.randommaxing.engine.PointsEngine.Unlock.values())
		{
			card.add(Box.createVerticalStrut(4));
			boolean owned = p.getUnlocks().contains(u.name());
			JButton b = UiKit.button(owned ? u.getTitle() + " \u2713" : u.getTitle() + " (" + u.getCost() + ")");
			b.setToolTipText(u.getDescription());
			b.setEnabled(!owned && p.getBalance() >= u.getCost());
			b.addActionListener(e -> pointsActions.buy(u));
			card.add(b);
		}
		List<com.randommaxing.model.PointsState.PointsEntry> log = p.getLog();
		if (!log.isEmpty())
		{
			card.add(Box.createVerticalStrut(6));
			for (int i = log.size() - 1, n = 0; i >= 0 && n < 8; i--, n++)
			{
				com.randommaxing.model.PointsState.PointsEntry e = log.get(i);
				card.add(UiKit.statRow(e.getReason(), (e.getAmount() > 0 ? "+" : "") + e.getAmount(),
					e.getAmount() > 0 ? new Color(90, 200, 90) : UiKit.TEXT));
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

		add(UiKit.sectionHeader("Objectives by skill"));
		JPanel bySkill = new JPanel(new java.awt.GridLayout(0, 4, 2, 2));
		bySkill.setOpaque(false);
		for (Skill s : Skills.TRAINABLE)
		{
			int c = st.getSkillObjectiveCounts().getOrDefault(s.name(), 0);
			JLabel l = new JLabel(String.valueOf(c), icons.small(s), javax.swing.SwingConstants.LEFT);
			l.setFont(FontManager.getRunescapeFont());
			l.setForeground(c > 0 ? Color.WHITE : UiKit.MUTED);
			l.setToolTipText(s.getName() + ": " + c + " objective" + (c == 1 ? "" : "s"));
			bySkill.add(l);
		}
		JPanel bsWrap = new JPanel(new BorderLayout());
		bsWrap.setOpaque(false);
		bsWrap.add(bySkill, BorderLayout.NORTH);
		UiKit.stretch(bsWrap);
		add(bsWrap);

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

		add(Box.createVerticalStrut(12));
		JButton reset = UiKit.danger("Reset\u2026");
		reset.addActionListener(e ->
		{
			Object[] options = {"Delete my progress", "Reset everything", "Cancel"};
			int answer = JOptionPane.showOptionDialog(this,
				"<html><body style='width:260px'><b>Delete my progress</b>: this account's objectives, history, points, "
					+ "bonus timers and Collection Log tracking. Settings stay.<br><br>"
					+ "<b>Reset everything</b>: all settings back to default, and progress deleted for every account.<br><br>"
					+ "Either way the setup shows again. This can't be undone.</body></html>",
				"Random Maxing", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[2]);
			if (answer == 0)
			{
				onReset.run();
			}
			else if (answer == 1)
			{
				onFullReset.run();
			}
		});
		add(UiKit.buttonRow(reset));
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
		for (String name : c.getSkills())
		{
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
