package com.randommaxing.ui;

import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.EnumSet;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Skill-by-skill overview: level, XP to 99, objectives completed, progress toward 99. */
final class SkillsView extends JPanel
{
	private final SkillIcons icons;

	SkillsView(SkillIcons icons)
	{
		this.icons = icons;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
	}

	void update(PanelSnapshot snap)
	{
		removeAll();
		if (!snap.loggedIn)
		{
			JLabel l = UiKit.small("Log in to see your skills.");
			l.setBorder(BorderFactory.createEmptyBorder(10, 4, 0, 0));
			add(l);
			revalidate();
			repaint();
			return;
		}

		Set<Skill> active = EnumSet.noneOf(Skill.class);
		Objective o = snap.state.getCurrent();
		if (o != null && !o.isAnyOf())
		{
			for (ObjectiveTask t : o.getTasks())
			{
				active.add(t.getSkill());
			}
		}

		add(UiKit.sectionHeader("Skills (" + Skills.TRAINABLE.size() + ")"));
		JLabel note = UiKit.label(UiKit.wrap("Bar: progress toward 99.", 165), FontManager.getRunescapeFont(), UiKit.MUTED);
		note.setBorder(BorderFactory.createEmptyBorder(0, 2, 6, 0));
		UiKit.stretch(note);
		add(note);
		JPanel header = columns(UiKit.small("Skill"), UiKit.small("Lvl"), UiKit.small("To 99"), UiKit.small("Obj"));
		header.setBorder(BorderFactory.createEmptyBorder(0, 26, 2, 4));
		UiKit.stretch(header);
		add(header);

		for (Skill skill : Skills.TRAINABLE)
		{
			add(skillRow(snap, skill, active.contains(skill)));
		}
		revalidate();
		repaint();
	}

	private JPanel skillRow(PanelSnapshot snap, Skill skill, boolean active)
	{
		int xp = Skills.xp(snap.xp, skill);
		boolean maxed = Skills.isMaxed(xp);
		boolean enabled = snap.enabledSkills.contains(skill);
		int count = snap.state.getSkillObjectiveCounts().getOrDefault(skill.name(), 0);

		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBackground(active ? new Color(60, 45, 20) : ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 1, 0, ColorScheme.DARK_GRAY_COLOR),
			BorderFactory.createEmptyBorder(4, 4, 4, 4)));
		row.add(new JLabel(enabled || maxed ? icons.small(skill) : icons.dim(skill)), BorderLayout.WEST);

		Color nameColor = maxed ? UiKit.COMPLETE : active ? UiKit.ACTIVE : enabled ? Color.WHITE : UiKit.MUTED;
		JLabel name = UiKit.label(skill.getName(), FontManager.getRunescapeFont(), nameColor);
		JLabel lvl = UiKit.label(String.valueOf(Skills.level(xp)), FontManager.getRunescapeFont(), nameColor);
		JLabel left = UiKit.label(maxed ? "\u2713" : UiKit.compactNum(Skills.xpToMax(xp)), FontManager.getRunescapeFont(),
			maxed ? UiKit.COMPLETE : UiKit.TEXT);
		JLabel obj = UiKit.label(String.valueOf(count), FontManager.getRunescapeFont(), UiKit.TEXT);

		double norm = snap.paths == null ? Math.min(1.0, xp / (double) Skills.MAX_XP) : snap.paths.normalized.getOrDefault(skill, 0.0);
		JPanel center = new JPanel(new GridLayout(2, 1, 0, 2));
		center.setOpaque(false);
		center.add(columns(name, lvl, left, obj));
		JPanel barRow = new JPanel(new BorderLayout(4, 0));
		barRow.setOpaque(false);
		barRow.add(UiKit.bar(Math.round(norm * 1000), 1000, maxed ? UiKit.COMPLETE : active ? UiKit.ACTIVE : ColorScheme.MEDIUM_GRAY_COLOR, 4));
		JLabel pct = UiKit.label(Math.round(norm * 100) + "%", FontManager.getRunescapeFont(), UiKit.MUTED);
		pct.setPreferredSize(new Dimension(34, 10));
		pct.setHorizontalAlignment(SwingConstants.RIGHT);
		barRow.add(pct, BorderLayout.EAST);
		center.add(barRow);
		row.add(center, BorderLayout.CENTER);

		row.setToolTipText(String.format("<html><b>%s</b><br>XP: %s<br>XP to 99: %s<br>Normalized progress: %s<br>Objectives completed: %d%s</html>",
			skill.getName(), UiKit.num(xp), UiKit.num(Skills.xpToMax(xp)), UiKit.percent(norm), count,
			enabled ? "" : "<br><i>Excluded in settings</i>"));
		UiKit.stretch(row);
		return row;
	}

	/** Name column takes the slack; the three numeric columns are fixed and right-aligned. */
	private static JPanel columns(JLabel name, JLabel lvl, JLabel toMax, JLabel obj)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(name, BorderLayout.CENTER);
		JPanel nums = new JPanel();
		nums.setLayout(new BoxLayout(nums, BoxLayout.X_AXIS));
		nums.setOpaque(false);
		JLabel[] cols = {lvl, toMax, obj};
		int[] widths = {22, 44, 24};
		for (int i = 0; i < cols.length; i++)
		{
			JLabel l = cols[i];
			l.setHorizontalAlignment(SwingConstants.RIGHT);
			Dimension d = new Dimension(widths[i], l.getPreferredSize().height);
			l.setPreferredSize(d);
			l.setMinimumSize(d);
			l.setMaximumSize(d);
			nums.add(l);
		}
		p.add(nums, BorderLayout.EAST);
		return p;
	}
}
