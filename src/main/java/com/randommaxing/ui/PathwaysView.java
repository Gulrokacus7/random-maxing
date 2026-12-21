package com.randommaxing.ui;

import com.randommaxing.pathway.PathwayId;
import com.randommaxing.pathway.SwitchMode;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * Paths tab: the path you follow with its options on top, then every other mode as one line that opens to
 * an explanation and a Follow button. Combat skills and 99s are on the Settings tab.
 */
final class PathwaysView extends JPanel
{
	private static final String RANDOM_ROLL = "RANDOM_ROLL";
	private static final int TEXT_WIDTH = 160;

	private final BiConsumer<String, SwitchMode> onSwitch;
	private PanelSnapshot last;
	private java.util.function.Consumer<PathSetup> onSetup = s -> { };
	/** The opened mode: a PathwayId name, RANDOM_ROLL, or null. */
	private String expanded;

	PathwaysView(BiConsumer<String, SwitchMode> onSwitch)
	{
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
		PathwayId active = PathwayId.fromId(snap.paths.activePathway);
		add(UiKit.sectionHeader("Your path"));
		add(activeCard(snap, active));
		if (snap.setupDraft != null)
		{
			JButton change = UiKit.button("Change path");
			change.setToolTipText("Walks you through picking a path again: the path, its skills and the Collection Log.");
			change.addActionListener(e -> SetupWizard.openPathChange(this, snap.setupDraft.copy(), snap.xp, f -> changed(snap, f)));
			add(UiKit.buttonRow(change));
		}

		add(UiKit.sectionHeader("Recommended"));
		if (active != null)
		{
			add(modeRow(snap, null));
		}
		for (PathwayId id : PathwayId.recommended())
		{
			if (id != active)
			{
				add(modeRow(snap, id));
			}
		}
		add(UiKit.sectionHeader("Other modes"));
		for (PathwayId id : PathwayId.others())
		{
			if (id != active)
			{
				add(modeRow(snap, id));
			}
		}
		revalidate();
		repaint();
	}

	private static String name(PathwayId id)
	{
		return id == null ? "Random Roll" : id.getDisplayName();
	}

	private static String howItWorks(PathwayId id)
	{
		return id == null ? "A random amount of XP in a random skill that isn't 99." : id.getHowItWorks();
	}

	/** The path you follow: what it does and its options. */
	private JPanel activeCard(PanelSnapshot snap, PathwayId id)
	{
		JPanel card = cardShell(true);
		card.add(title(id, UiKit.ACTIVE));
		card.add(paragraph(howItWorks(id)));
		addOptions(card, snap, id);
		UiKit.stretch(card);
		return card;
	}

	/** Another mode: its name, and once clicked what it does and a button to follow it. */
	private JPanel modeRow(PanelSnapshot snap, PathwayId id)
	{
		String key = id == null ? RANDOM_ROLL : id.name();
		boolean open = key.equals(expanded);
		JPanel card = cardShell(false);
		JComponent title = title(id, Color.WHITE);
		title.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		title.setToolTipText(UiKit.tooltip(name(id), howItWorks(id)));
		title.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				expanded = open ? null : key;
				if (last != null)
				{
					update(last);
				}
			}
		});
		card.add(title);
		String saved = snap.state.savedTitle(id == null ? null : id.name());
		if (saved != null)
		{
			card.add(left(UiKit.label(UiKit.wrap("Saved: " + saved, TEXT_WIDTH - 2), FontManager.getRunescapeFont(), UiKit.GOLD)));
		}
		if (open)
		{
			card.add(paragraph(howItWorks(id)));
			JButton follow = UiKit.button("Follow " + name(id));
			follow.addActionListener(e -> choose(snap, id == null ? null : id.name()));
			card.add(UiKit.buttonRow(follow));
		}
		UiKit.stretch(card);
		JPanel gap = new JPanel(new BorderLayout());
		gap.setOpaque(false);
		gap.setBorder(BorderFactory.createEmptyBorder(0, 0, 3, 0));
		gap.add(card);
		UiKit.stretch(gap);
		return gap;
	}

	private static JPanel cardShell(boolean active)
	{
		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(active ? new Color(48, 40, 24) : ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 3, 0, 0, active ? UiKit.ACTIVE : ColorScheme.DARKER_GRAY_COLOR),
			BorderFactory.createEmptyBorder(active ? 6 : 4, 6, active ? 8 : 4, 6)));
		card.setAlignmentX(0f);
		return card;
	}

	private static JComponent title(PathwayId id, Color color)
	{
		JPanel h = new JPanel(new BorderLayout(6, 0));
		h.setOpaque(false);
		h.add(UiKit.badge(id, 22), BorderLayout.WEST);
		h.add(UiKit.label(name(id), FontManager.getRunescapeBoldFont(), color), BorderLayout.CENTER);
		UiKit.stretch(h);
		return h;
	}

	private static JComponent paragraph(String text)
	{
		JLabel l = UiKit.label(UiKit.wrap(text, TEXT_WIDTH - 2), FontManager.getRunescapeFont(), UiKit.TEXT);
		l.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		return left(l);
	}

	private static JComponent left(JComponent c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(c, BorderLayout.WEST);
		UiKit.stretch(p);
		return p;
	}

	// ------------------------------------------------------------ options

	/** The active path's options, editable. Saved at once; they shape your next objective. */
	private void addOptions(JPanel card, PanelSnapshot snap, PathwayId id)
	{
		Map<String, Object> o = snap.paths.options;
		if (id == null)
		{
			optCombo(card, "Objective type:", "mode", com.randommaxing.engine.RandomizationMode.values(), o.get("mode"));
			rollSize(card, o);
		}
		else if (id.isClogPath())
		{
			optCombo(card, "Clog goal:", "skillClogScope", com.randommaxing.clog.SkillClogScope.values(), o.get("skillClogScope"));
			optCheck(card, "Pets are required", "skillClogPets", o.get("skillClogPets"));
			optCheck(card, "Rare items are required too", "skillClogRare", o.get("skillClogRare"));
			if (id == PathwayId.SKILLING_CLOGS_XP)
			{
				optCombo(card, "Backup XP type:", "pathwayKind", com.randommaxing.pathway.ObjectiveKind.values(), o.get("pathwayKind"));
				pathSize(card, o, (com.randommaxing.pathway.ObjectiveKind) o.get("pathwayKind"));
			}
		}
		else
		{
			if (!com.randommaxing.pathway.PathwayInfo.ownKind(id))
			{
				optCombo(card, "Objective type:", "pathwayKind", com.randommaxing.pathway.ObjectiveKind.values(), o.get("pathwayKind"));
			}
			if (id != PathwayId.NEXT_LEVEL) // always one level
			{
				pathSize(card, o, com.randommaxing.pathway.PathwayInfo.ownKind(id) ? null
					: (com.randommaxing.pathway.ObjectiveKind) o.get("pathwayKind"));
			}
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
		}
	}

	/** Random Roll: how big objectives are, with the real amounts, and where to change your own. */
	private void rollSize(JPanel card, Map<String, Object> o)
	{
		com.randommaxing.engine.RandomizationMode mode = (com.randommaxing.engine.RandomizationMode) o.get("mode");
		if (mode == com.randommaxing.engine.RandomizationMode.MILESTONE)
		{
			return; // the next milestone is the size
		}
		boolean levels = mode == com.randommaxing.engine.RandomizationMode.LEVELS;
		boolean fixed = mode == com.randommaxing.engine.RandomizationMode.FIXED_XP;
		List<com.randommaxing.engine.Difficulty> sizes = new java.util.ArrayList<>(
			java.util.Arrays.asList(com.randommaxing.engine.Difficulty.values()));
		Object size = o.get("difficulty");
		if (levels || fixed)
		{
			sizes.remove(com.randommaxing.engine.Difficulty.TABLE);
			size = size == com.randommaxing.engine.Difficulty.TABLE ? com.randommaxing.engine.Difficulty.CUSTOM : size;
		}
		String mine = levels ? levelRange(o) : fixed ? String.valueOf(o.get("fixedIncrement")) : xpRange(o);
		optCombo(card, "Size:", "difficulty", sizes.toArray(new com.randommaxing.engine.Difficulty[0]), size, d -> d.describe(mode, mine));
		if (size == com.randommaxing.engine.Difficulty.TABLE)
		{
			tableButton(card, o);
			return;
		}
		if (size == com.randommaxing.engine.Difficulty.CUSTOM)
		{
			if (fixed)
			{
				optCombo(card, "XP per objective:", "fixedIncrement", com.randommaxing.engine.FixedIncrement.values(), o.get("fixedIncrement"));
			}
			else
			{
				rangeButton(card, o, levels);
			}
		}
		if (!levels)
		{
			optCheck(card, "Less XP below level 65", "levelScaledXp", o.get("levelScaledXp"));
		}
	}

	/** Pathways: where the amounts come from, then easier or harder. {@code kind} null: the path decides its own. */
	private void pathSize(JPanel card, Map<String, Object> o, com.randommaxing.pathway.ObjectiveKind kind)
	{
		if (kind != null)
		{
			switch (kind)
			{
				case NEXT_MILESTONE:
				case RANDOM_MILESTONE:
					return; // the milestone is the size
				case FIXED_XP:
					optCombo(card, "XP per objective:", "fixedIncrement", com.randommaxing.engine.FixedIncrement.values(), o.get("fixedIncrement"));
					break;
				case FIXED_LEVELS:
					Integer[] counts = new Integer[98];
					java.util.Arrays.setAll(counts, i -> i + 1);
					optCombo(card, "Levels per objective:", "fixedLevels", counts, o.get("fixedLevels"));
					break;
				case RANDOM_LEVELS:
					rangeButton(card, o, true);
					break;
				default:
					optCombo(card, "XP amounts:", "levelScaledXp", new Boolean[]{true, false}, o.get("levelScaledXp"),
						b -> b ? "By level (XP table)" : "My own: " + xpRange(o));
					if (Boolean.FALSE.equals(o.get("levelScaledXp")))
					{
						rangeButton(card, o, false);
					}
					else
					{
						tableButton(card, o);
					}
			}
		}
		// Medium and Normal are the same, so only Normal is offered.
		Object now = o.get("pathwayDifficulty");
		com.randommaxing.pathway.PathwayDifficulty[] sizes = {
			com.randommaxing.pathway.PathwayDifficulty.EASY, com.randommaxing.pathway.PathwayDifficulty.CUSTOM,
			com.randommaxing.pathway.PathwayDifficulty.HARD, com.randommaxing.pathway.PathwayDifficulty.EXTREME};
		boolean levels = kind == com.randommaxing.pathway.ObjectiveKind.FIXED_LEVELS || kind == com.randommaxing.pathway.ObjectiveKind.RANDOM_LEVELS;
		optCombo(card, "Difficulty:", "pathwayDifficulty", sizes,
			now == com.randommaxing.pathway.PathwayDifficulty.MEDIUM ? com.randommaxing.pathway.PathwayDifficulty.CUSTOM : now,
			d -> levels ? d.toString().replace("the XP", "the levels") : d.toString());
	}

	private static int number(Map<String, Object> o, String key)
	{
		Object v = o.get(key);
		return v instanceof Integer ? (Integer) v : 1;
	}

	private static String xpRange(Map<String, Object> o)
	{
		return com.randommaxing.engine.Skills.shortXp(number(o, "minXp")) + "-"
			+ com.randommaxing.engine.Skills.shortXp(number(o, "maxXp")) + " XP";
	}

	private static String levelRange(Map<String, Object> o)
	{
		return number(o, "minLevels") + "-" + number(o, "maxLevels") + " levels";
	}

	private void tableButton(JPanel card, Map<String, Object> o)
	{
		JButton b = UiKit.smallButton("Edit XP table");
		b.setToolTipText("See and change the XP for each skill level, or copy and paste a table.");
		b.addActionListener(e -> XpTableEditor.open(this, (String) o.get("xpTable"), t -> onOption.accept("xpTable", t)));
		card.add(UiKit.buttonsRow(b));
	}

	private void rangeButton(JPanel card, Map<String, Object> o, boolean levels)
	{
		String lo = levels ? "minLevels" : "minXp";
		String hi = levels ? "maxLevels" : "maxXp";
		JButton b = UiKit.smallButton(levels ? "Edit: " + levelRange(o) : "Edit my amounts");
		b.addActionListener(e -> XpTableEditor.askRange(this, levels ? "Levels per objective" : "XP per objective",
			number(o, lo), number(o, hi), levels ? 98 : com.randommaxing.engine.Skills.MAX_XP, (a, z) ->
			{
				onOption.accept(lo, a);
				onOption.accept(hi, z);
			}));
		card.add(UiKit.buttonsRow(b));
	}

	private <E> void optCombo(JPanel card, String label, String key, E[] values, Object current)
	{
		optCombo(card, label, key, values, current, String::valueOf);
	}

	private <E> void optCombo(JPanel card, String label, String key, E[] values, Object current, java.util.function.Function<E, String> text)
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
		javax.swing.ListCellRenderer<? super E> base = c.getRenderer();
		c.setRenderer((list, value, index, selected, focus) ->
		{
			java.awt.Component x = base.getListCellRendererComponent(list, value, index, selected, focus);
			if (value != null && x instanceof JLabel)
			{
				((JLabel) x).setText(text.apply(value));
			}
			return x;
		});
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
		javax.swing.JCheckBox c = UiKit.check(label, Boolean.TRUE.equals(current));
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
		expanded = null;
		onSetup.accept(f.setup.copy());
		if (!java.util.Objects.equals(f.pathway, snap.paths.activePathway))
		{
			choose(snap, f.pathway);
		}
	}

	/** Asks what to do with the active objective, then switches. */
	private void choose(PanelSnapshot snap, String id)
	{
		String name = id == null ? "Random Roll" : PathwayId.fromId(id).getDisplayName();
		if (snap.state.getCurrent() == null)
		{
			// Nothing to ask about; a CLog Based Skilling goal (if any) is saved for later.
			onSwitch.accept(id, SwitchMode.SAVE);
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
			onSwitch.accept(id, SwitchMode.SAVE);
		}
		else if (answer == 1)
		{
			onSwitch.accept(id, SwitchMode.KEEP);
		}
		else if (answer == 2)
		{
			onSwitch.accept(id, SwitchMode.ABANDON);
		}
	}
}
