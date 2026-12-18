package com.randommaxing.ui;

import com.randommaxing.pathway.PathwayId;
import com.randommaxing.pathway.SwitchMode;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * Pathways tab: Random Roll (the original system) on its own at the top, then every
 * Progression Pathway as an expandable card with description, settings, a behavior preview and a
 * button to follow it.
 */
final class PathwaysView extends JPanel
{
	private static final String RANDOM_ROLL = "RANDOM_ROLL";
	private static final int TEXT_WIDTH = 160;

	private final SkillIcons icons;
	private final BiConsumer<String, SwitchMode> onSwitch;
	private PanelSnapshot last;
	private java.util.function.Consumer<PathSetup> onSetup = s -> { };
	/** Unsaved Setup choices for the expanded card ({@link #draftFor}). */
	private PathSetup draft;
	private String draftFor;
	/** Expanded card: a PathwayId name, RANDOM_ROLL, or null. */
	private String expanded;

	PathwaysView(SkillIcons icons, BiConsumer<String, SwitchMode> onSwitch)
	{
		this.icons = icons;
		this.onSwitch = onSwitch;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
	}

	void setOnSetup(java.util.function.Consumer<PathSetup> onSetup)
	{
		this.onSetup = onSetup;
	}

	/** Saves one option (config key, value) edited on the active card or in Change path. */
	private BiConsumer<String, Object> onOption = (k, v) -> { };

	void setOnOption(BiConsumer<String, Object> onOption)
	{
		this.onOption = onOption;
	}

	void update(PanelSnapshot snap)
	{
		last = snap;
		removeAll();
		if (!snap.loggedIn || snap.paths == null)
		{
			JLabel l = UiKit.small("Log in to choose a pathway.");
			l.setBorder(BorderFactory.createEmptyBorder(10, 4, 0, 0));
			add(l);
			revalidate();
			repaint();
			return;
		}
		if (expanded == null)
		{
			expanded = snap.paths.activePathway == null ? RANDOM_ROLL : snap.paths.activePathway;
		}

		JLabel intro = UiKit.label(UiKit.wrap("Pick how your objectives are chosen. Your progress is kept when you switch.", TEXT_WIDTH), FontManager.getRunescapeFont(), UiKit.MUTED);
		intro.setBorder(BorderFactory.createEmptyBorder(6, 2, 0, 0));
		UiKit.stretch(intro);
		add(intro);
		if (snap.setupDraft != null)
		{
			JButton change = UiKit.button("Change path");
			change.setToolTipText("Walks you through picking a path again: the path, its skills and the Collection Log.");
			change.addActionListener(e -> SetupWizard.openPathChange(this, snap.setupDraft.copy(), snap.xp, f -> changed(snap, f)));
			JPanel row = new JPanel(new BorderLayout());
			row.setOpaque(false);
			row.setBorder(BorderFactory.createEmptyBorder(8, 0, 2, 0));
			row.add(change);
			UiKit.stretch(row);
			add(row);
		}

		add(UiKit.sectionHeader("Recommended"));
		add(randomRollCard(snap));
		add(Box.createVerticalStrut(3));
		for (PathwayId id : PathwayId.recommended())
		{
			add(pathwayCard(snap, id));
			add(Box.createVerticalStrut(3));
		}

		add(UiKit.sectionHeader("Other modes"));
		for (PathwayId id : PathwayId.others())
		{
			add(pathwayCard(snap, id));
			add(Box.createVerticalStrut(3));
		}
		revalidate();
		repaint();
	}

	private JPanel randomRollCard(PanelSnapshot snap)
	{
		boolean active = snap.paths.activePathway == null;
		boolean open = RANDOM_ROLL.equals(expanded);
		JPanel card = cardShell(active);
		card.add(header(UiKit.badge(null, 22), "Random Roll", "The original random assignments.", active, RANDOM_ROLL));
		addSaved(card, snap, null, active);
		if (open)
		{
			card.add(paragraph("A random amount of XP in a random skill that isn't 99."));
			card.add(subHeader("Settings"));
			if (active)
			{
				Map<String, Object> o = snap.paths.options;
				optCombo(card, "Objective type:", "mode", com.randommaxing.engine.RandomizationMode.values(), o.get("mode"));
				optCombo(card, "Difficulty:", "difficulty", com.randommaxing.engine.Difficulty.values(), o.get("difficulty"));
				card.add(line("XP amounts, levels and special challenges: Settings → Random Roll."));
			}
			else
			{
				card.add(line("Settings → Random Roll, XP amounts, Levels, Mixed mode, Special challenges"));
			}
			addSetup(card, snap, RANDOM_ROLL, false);
			card.add(selectButton(snap, null, active));
		}
		UiKit.stretch(card);
		return card;
	}

	private JPanel pathwayCard(PanelSnapshot snap, PathwayId id)
	{
		boolean active = id.name().equals(snap.paths.activePathway);
		boolean open = id.name().equals(expanded);
		JPanel card = cardShell(active);
		card.add(header(UiKit.badge(id, 22), id.getDisplayName(), id.getSummary(), active, id.name()));
		addSaved(card, snap, id.name(), active);
		if (open)
		{
			card.add(paragraph(id.getHowItWorks()));
			card.add(subHeader("Settings"));
			if (active)
			{
				addOptions(card, snap, id);
			}
			else
			{
				if (id.isClogPath())
				{
					clogLines(card, snap.paths.options);
				}
				for (String s : snap.paths.settings.getOrDefault(id, Collections.emptyList()))
				{
					card.add(line(s));
				}
				card.add(line("Follow this path to change these here."));
			}
			card.add(subHeader("Preview: next assignments"));
			card.add(preview(snap.paths.previews.getOrDefault(id, Collections.emptyList())));
			addSetup(card, snap, id.name(), id.isClogPath());
			card.add(selectButton(snap, id.name(), active));
		}
		UiKit.stretch(card);
		return card;
	}

	private JPanel cardShell(boolean active)
	{
		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(active ? new Color(48, 40, 24) : ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 3, 0, 0, active ? UiKit.ACTIVE : ColorScheme.DARKER_GRAY_COLOR),
			BorderFactory.createEmptyBorder(6, 6, 6, 6)));
		card.setAlignmentX(0f);
		return card;
	}

	private JPanel header(JComponent badge, String name, String summary, boolean active, String key)
	{
		JPanel h = new JPanel(new BorderLayout(6, 0));
		h.setOpaque(false);
		JPanel b = new JPanel(new BorderLayout());
		b.setOpaque(false);
		b.add(badge, BorderLayout.NORTH);
		h.add(b, BorderLayout.WEST);
		JPanel text = new JPanel(new BorderLayout());
		text.setOpaque(false);
		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		top.add(UiKit.label(name, FontManager.getRunescapeBoldFont(), Color.WHITE), BorderLayout.WEST);
		if (active)
		{
			top.add(UiKit.label("ACTIVE", FontManager.getRunescapeSmallFont(), UiKit.ACTIVE), BorderLayout.EAST);
		}
		text.add(top, BorderLayout.NORTH);
		text.add(UiKit.label(UiKit.wrap(summary, TEXT_WIDTH - 28), FontManager.getRunescapeFont(), UiKit.MUTED), BorderLayout.CENTER);
		h.add(text, BorderLayout.CENTER);
		h.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		h.setToolTipText("Click for details");
		h.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				expanded = key.equals(expanded) ? "" : key;
				if (last != null)
				{
					update(last);
				}
			}
		});
		UiKit.stretch(h);
		return h;
	}

	private static JComponent paragraph(String text)
	{
		JLabel l = UiKit.label(UiKit.wrap(text, TEXT_WIDTH - 2), FontManager.getRunescapeFont(), UiKit.TEXT);
		l.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		return left(l);
	}

	private static JComponent subHeader(String text)
	{
		return UiKit.subHeader(text);
	}

	/** "Saved: ..." on a mode's card when an objective is waiting there. */
	private static void addSaved(JPanel card, PanelSnapshot snap, String id, boolean active)
	{
		String t = active ? null : snap.state.savedTitle(id);
		if (t != null)
		{
			card.add(left(UiKit.label(UiKit.wrap("Saved: " + t, TEXT_WIDTH - 2), FontManager.getRunescapeFont(), UiKit.GOLD)));
		}
	}

	private static JComponent line(String text)
	{
		return left(UiKit.label(UiKit.wrap("• " + text, TEXT_WIDTH - 2), FontManager.getRunescapeFont(), Color.WHITE));
	}

	private static JComponent left(JComponent c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(c, BorderLayout.WEST);
		UiKit.stretch(p);
		return p;
	}

	/** Grid of upcoming assignments; each cell shows that assignment's skill icons. */
	private JComponent preview(List<List<Skill>> upcoming)
	{
		if (upcoming.isEmpty())
		{
			return line("Nothing to preview: no eligible skills.");
		}
		JPanel grid = new JPanel(new GridLayout(0, 3, 3, 3));
		grid.setOpaque(false);
		int n = 1;
		for (List<Skill> skills : upcoming)
		{
			JLabel cell = new JLabel(n++ + "", composite(skills), SwingConstants.LEFT);
			cell.setFont(FontManager.getRunescapeFont());
			cell.setForeground(UiKit.MUTED);
			cell.setOpaque(true);
			cell.setBackground(ColorScheme.DARK_GRAY_COLOR);
			cell.setBorder(BorderFactory.createEmptyBorder(2, 3, 2, 3));
			StringBuilder tip = new StringBuilder();
			for (Skill s : skills)
			{
				tip.append(tip.length() == 0 ? "" : ", ").append(s.getName());
			}
			cell.setToolTipText(tip.toString());
			grid.add(cell);
		}
		JPanel wrap = new JPanel(new BorderLayout());
		wrap.setOpaque(false);
		wrap.add(grid, BorderLayout.NORTH);
		UiKit.stretch(wrap);
		return wrap;
	}

	private ImageIcon composite(List<Skill> skills)
	{
		int size = skills.size() == 1 ? 16 : 13;
		int shown = Math.min(3, skills.size());
		BufferedImage img = new BufferedImage(Math.max(1, shown * (size + 1)), size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		for (int i = 0; i < shown; i++)
		{
			ImageIcon icon = icons.small(skills.get(i));
			if (icon.getIconWidth() > 0)
			{
				g.drawImage(icon.getImage(), i * (size + 1), 0, size, size, null);
			}
		}
		g.dispose();
		return new ImageIcon(img);
	}

	private JComponent selectButton(PanelSnapshot snap, String id, boolean active)
	{
		JButton b = UiKit.button(active ? "Currently following" : "Follow " + (id == null ? "Random Roll" : PathwayId.fromId(id).getDisplayName()));
		boolean dirty = draft != null && snap.paths.setup != null && !same(draft, snap.paths.setup);
		if (active && dirty)
		{
			b = UiKit.button("Save setup");
			b.addActionListener(e -> onSetup.accept(draft.copy()));
		}
		else
		{
			b.setEnabled(!active);
			b.addActionListener(e -> choose(snap, id));
		}
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
		p.add(b);
		UiKit.stretch(p);
		return p;
	}

	// ------------------------------------------------------------ options

	/** The active path's options, editable. Saved at once; they shape your next objective. */
	private void addOptions(JPanel card, PanelSnapshot snap, PathwayId id)
	{
		Map<String, Object> o = snap.paths.options;
		if (id.isClogPath())
		{
			optCombo(card, "Clog goal:", "skillClogScope", com.randommaxing.clog.SkillClogScope.values(), o.get("skillClogScope"));
			optCheck(card, "Pets are required", "skillClogPets", o.get("skillClogPets"));
			optCheck(card, "Rare items are required too", "skillClogRare", o.get("skillClogRare"));
			if (id == PathwayId.SKILLING_CLOGS_XP)
			{
				optCombo(card, "Backup XP type:", "pathwayKind", com.randommaxing.pathway.ObjectiveKind.values(), o.get("pathwayKind"));
				optCombo(card, "Difficulty:", "pathwayDifficulty", com.randommaxing.pathway.PathwayDifficulty.values(), o.get("pathwayDifficulty"));
			}
		}
		else
		{
			if (!com.randommaxing.pathway.PathwayInfo.ownKind(id))
			{
				optCombo(card, "Objective type:", "pathwayKind", com.randommaxing.pathway.ObjectiveKind.values(), o.get("pathwayKind"));
			}
			optCombo(card, "Difficulty:", "pathwayDifficulty", com.randommaxing.pathway.PathwayDifficulty.values(), o.get("pathwayDifficulty"));
			if (com.randommaxing.pathway.PathwayInfo.freeCount(id))
			{
				if (o.get("pathwayKind") == com.randommaxing.pathway.ObjectiveKind.MULTI_SKILL_XP)
				{
					optCombo(card, "Skills per objective:", "multiSkillCount", new Integer[]{2, 3}, o.get("multiSkillCount"));
				}
				else
				{
					optCombo(card, "Skills per objective:", "skillsPerAssignment", new Integer[]{1, 2, 3}, o.get("skillsPerAssignment"));
				}
			}
			boolean extra = false;
			for (String s : snap.paths.settings.getOrDefault(id, Collections.emptyList()))
			{
				if (!s.startsWith("Objective type:") && !s.startsWith("Difficulty:") && !s.startsWith("Skills per assignment:"))
				{
					card.add(line(s));
					extra = true;
				}
			}
			if (extra)
			{
				card.add(line("More in Settings → Pathway rules."));
			}
		}
	}

	private static void clogLines(JPanel card, Map<String, Object> o)
	{
		card.add(line("Clog goal: " + o.get("skillClogScope")));
		card.add(line("Pets required: " + (Boolean.TRUE.equals(o.get("skillClogPets")) ? "yes" : "no")));
		card.add(line("Rare items required: " + (Boolean.TRUE.equals(o.get("skillClogRare")) ? "yes" : "no")));
	}

	private <E> void optCombo(JPanel card, String label, String key, E[] values, Object current)
	{
		JLabel l = UiKit.label(label, FontManager.getRunescapeFont(), Color.WHITE);
		l.setBorder(BorderFactory.createEmptyBorder(4, 0, 1, 0));
		card.add(left(l));
		javax.swing.JComboBox<E> c = new javax.swing.JComboBox<>(values);
		if (current != null)
		{
			c.setSelectedItem(current);
		}
		UiKit.styleCombo(c);
		c.addActionListener(e ->
		{
			Object v = c.getSelectedItem();
			if (v != null && !v.equals(current))
			{
				onOption.accept(key, v);
			}
		});
		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.add(c);
		UiKit.stretch(row);
		card.add(row);
	}

	private void optCheck(JPanel card, String label, String key, Object current)
	{
		javax.swing.JCheckBox c = check(label, Boolean.TRUE.equals(current));
		c.addActionListener(e -> onOption.accept(key, c.isSelected()));
		card.add(left(c));
	}

	/** Change path finished: save its choices, then switch (asking about the active objective). */
	private void changed(PanelSnapshot snap, FirstRun f)
	{
		onOption.accept("collectionLog", f.collectionLog);
		onOption.accept("logMode", f.logMode);
		onOption.accept("markUnsyncedPages", f.markPages);
		onOption.accept("skillClogScope", f.clogScope);
		onOption.accept("skillClogPets", f.clogPets);
		onOption.accept("skillClogRare", f.clogRare);
		draft = f.setup.copy();
		draftFor = f.pathway == null ? RANDOM_ROLL : f.pathway;
		expanded = draftFor;
		if (java.util.Objects.equals(f.pathway, snap.paths.activePathway))
		{
			onSetup.accept(draft.copy());
		}
		else
		{
			choose(snap, f.pathway);
		}
	}

	// ------------------------------------------------------------ setup

	/** Combat and 99 choices for this pathway, saved when it's followed (or with Save setup). */
	private void addSetup(JPanel card, PanelSnapshot snap, String key, boolean clogs)
	{
		if (snap.paths.setup == null)
		{
			return;
		}
		if (!key.equals(draftFor) || draft == null)
		{
			draft = snap.paths.setup.copy();
			draftFor = key;
		}
		card.add(subHeader("Setup"));

		javax.swing.JCheckBox combat = check("Include combat skills", draft.includeCombat);
		combat.setToolTipText("Attack, Strength, Defence, Hitpoints, Ranged and Magic. Prayer and Slayer are always in.");
		combat.addActionListener(e ->
		{
			draft.includeCombat = combat.isSelected();
			refresh();
		});
		card.add(left(combat));

		card.add(left(UiKit.label(clogs ? "Skills at 99 (clogs only):" : "Skills at 99:", FontManager.getRunescapeFont(), Color.WHITE)));
		javax.swing.JComboBox<com.randommaxing.MaxedSkills> mode = new javax.swing.JComboBox<>(com.randommaxing.MaxedSkills.values());
		mode.setSelectedItem(clogs ? draft.clogMaxed : draft.maxed);
		UiKit.styleCombo(mode);
		mode.addActionListener(e ->
		{
			com.randommaxing.MaxedSkills m = (com.randommaxing.MaxedSkills) mode.getSelectedItem();
			if (clogs)
			{
				draft.clogMaxed = m;
			}
			else
			{
				draft.maxed = m;
			}
			refresh();
		});
		JPanel modeRow = new JPanel(new BorderLayout());
		modeRow.setOpaque(false);
		modeRow.add(mode);
		UiKit.stretch(modeRow);
		card.add(modeRow);

		com.randommaxing.MaxedSkills m = clogs ? draft.clogMaxed : draft.maxed;
		java.util.Set<Skill> chosen = clogs ? draft.clogChosen : draft.maxedChosen;
		if (m == com.randommaxing.MaxedSkills.CHOSEN)
		{
			List<Skill> nines = new java.util.ArrayList<>();
			for (Skill s : com.randommaxing.engine.Skills.TRAINABLE)
			{
				if (com.randommaxing.engine.Skills.isMaxed(com.randommaxing.engine.Skills.xp(snap.xp, s)))
				{
					nines.add(s);
				}
			}
			if (nines.isEmpty())
			{
				card.add(line("You have no 99s yet."));
			}
			else
			{
				JPanel grid = new JPanel(new GridLayout(0, 2, 2, 0));
				grid.setOpaque(false);
				for (Skill s : nines)
				{
					javax.swing.JCheckBox c = check(s.getName(), chosen.contains(s));
					c.addActionListener(e ->
					{
						if (c.isSelected())
						{
							chosen.add(s);
						}
						else
						{
							chosen.remove(s);
						}
						refresh();
					});
					grid.add(c);
				}
				UiKit.stretch(grid);
				card.add(grid);
			}
		}
		else if (m == com.randommaxing.MaxedSkills.ALL)
		{
			card.add(line(clogs ? "99s with missing clogs can be picked." : "99s stay in rotation, counting XP towards 200M."));
		}
	}

	private static javax.swing.JCheckBox check(String text, boolean on)
	{
		return UiKit.check(text, on);
	}

	private void refresh()
	{
		if (last != null)
		{
			update(last);
		}
	}

	private static boolean same(PathSetup a, PathSetup b)
	{
		return a.includeCombat == b.includeCombat && a.maxed == b.maxed && a.clogMaxed == b.clogMaxed
			&& a.maxedChosen.equals(b.maxedChosen) && a.clogChosen.equals(b.clogChosen);
	}

	/** Saves this card's setup, then switches. */
	private void go(String id, SwitchMode mode)
	{
		if (draft != null)
		{
			onSetup.accept(draft.copy());
		}
		onSwitch.accept(id, mode);
	}

	/** Asks what to do with the active objective, then switches. */
	private void choose(PanelSnapshot snap, String id)
	{
		String name = id == null ? "Random Roll" : PathwayId.fromId(id).getDisplayName();
		if (snap.state.getCurrent() == null)
		{
			// Nothing to ask about; a CLog Based Skilling goal (if any) is saved for later.
			go(id, SwitchMode.SAVE);
			return;
		}
		String waiting = snap.state.savedTitle(id);
		Object[] options = {"Save for later", "Keep working on it", "Abandon", "Cancel"};
		int answer = JOptionPane.showOptionDialog(this,
			"<html><body style='width:260px'>Switch to <b>" + name + "</b>?<br><br>"
				+ "You have an active objective: " + snap.state.getCurrent().getTitle() + ".<br><br>"
				+ "<b>Save for later</b>: it's stored with this mode and comes back when you switch back. No streak penalty.<br>"
				+ "<b>Keep working on it</b>: finish it first; " + name + " picks the objective after it.<br>"
				+ "<b>Abandon</b>: drop it as a skip. Your streak resets (and Rogue/Boss skip rules apply).<br><br>"
				+ (waiting != null ? "Saved in " + name + ": " + waiting + ". It resumes when you switch.<br><br>" : "")
				+ "History and statistics are kept either way.</body></html>",
			"Random Maxing", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
		if (answer == 0)
		{
			go(id, SwitchMode.SAVE);
		}
		else if (answer == 1)
		{
			go(id, SwitchMode.KEEP);
		}
		else if (answer == 2)
		{
			go(id, SwitchMode.ABANDON);
		}
	}
}
