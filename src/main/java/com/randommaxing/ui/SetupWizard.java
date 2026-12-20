package com.randommaxing.ui;

import com.randommaxing.MaxedSkills;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.clog.SkillClogScope;
import com.randommaxing.engine.Skills;
import com.randommaxing.pathway.PathwayId;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Window;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The first-run setup as a small pop-out window, one topic per step, so a new user isn't faced with
 * every option at once. Closing the window keeps the choices made so far for next time.
 */
final class SetupWizard
{
	/** Text width inside the window. */
	static final int W = 330;
	/** HTML wrap width (Swing renders HTML px about a third wider than real pixels). */
	private static final int TW = 240;
	static final String[] STEPS = {"Welcome", "Objectives", "Skills", "Collection Log", "Bonus objectives", "Ready"};
	/** "Change path" from the Paths tab: only the steps about the path. */
	static final String[] PATH_STEPS = {"Objectives", "Skills", "Collection Log", "Ready"};

	private static JDialog open;

	private final FirstRun f;
	private final Map<Skill, Integer> xp;
	private final Consumer<FirstRun> onStart;
	private final Runnable onClose;
	private int step;
	private final String[] steps;
	private final boolean pathOnly;

	final JPanel root = new JPanel(new BorderLayout());
	private final JPanel body = new JPanel();
	private final JPanel nav = new JPanel(new BorderLayout(6, 0));

	SetupWizard(FirstRun draft, Map<Skill, Integer> xp, Consumer<FirstRun> onStart, Runnable onClose)
	{
		this(draft, xp, onStart, onClose, false);
	}

	SetupWizard(FirstRun draft, Map<Skill, Integer> xp, Consumer<FirstRun> onStart, Runnable onClose, boolean pathOnly)
	{
		this.pathOnly = pathOnly;
		this.steps = pathOnly ? PATH_STEPS : STEPS;
		this.f = draft;
		this.xp = xp;
		this.onStart = onStart;
		this.onClose = onClose;
		root.setBackground(ColorScheme.DARK_GRAY_COLOR);
		root.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.setOpaque(false);
		nav.setOpaque(false);
		nav.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
		root.add(body, BorderLayout.NORTH);
		root.add(nav, BorderLayout.SOUTH);
		show(0);
	}

	/** Opens the window, or brings it to the front if it is already open. */
	static void open(Component parent, FirstRun draft, Map<Skill, Integer> xp, Consumer<FirstRun> onStart)
	{
		open(parent, draft, xp, onStart, false);
	}

	/** Opens the window with only the path steps (Change path on the Paths tab). */
	static void openPathChange(Component parent, FirstRun draft, Map<Skill, Integer> xp, Consumer<FirstRun> onDone)
	{
		open(parent, draft, xp, onDone, true);
	}

	private static void open(Component parent, FirstRun draft, Map<Skill, Integer> xp, Consumer<FirstRun> onStart, boolean pathOnly)
	{
		if (open != null && open.isDisplayable())
		{
			open.toFront();
			return;
		}
		Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
		JDialog d = new JDialog(owner, pathOnly ? "Random Maxing: change path" : "Random Maxing setup");
		d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		SetupWizard w = new SetupWizard(draft, xp, start ->
		{
			d.dispose();
			onStart.accept(start);
		}, d::dispose, pathOnly);
		d.setContentPane(w.root);
		d.setResizable(false);
		w.repack = () ->
		{
			d.pack();
			d.setSize(new Dimension(W + 40, Math.max(d.getHeight(), 420)));
		};
		w.repack.run();
		d.setLocationRelativeTo(owner);
		open = d;
		d.setVisible(true);
	}

	static void closeIfOpen()
	{
		if (open != null)
		{
			open.dispose();
			open = null;
		}
	}

	private Runnable repack = () -> { };

	/** Shows a step (also used by the preview renderer). */
	void show(int s)
	{
		step = Math.max(0, Math.min(steps.length - 1, s));
		body.removeAll();
		body.add(progress());
		switch (steps[step])
		{
			case "Welcome": welcome(); break;
			case "Objectives": objectives(); break;
			case "Skills": skills(); break;
			case "Collection Log": collectionLog(); break;
			case "Bonus objectives": bonus(); break;
			default: ready(); break;
		}
		buildNav();
		root.revalidate();
		root.repaint();
		repack.run();
	}

	private void redraw()
	{
		show(step);
	}

	// ------------------------------------------------------------ layout bits

	private JComponent progress()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		p.add(UiKit.wrapped("STEP " + (step + 1) + " OF " + steps.length, FontManager.getRunescapeSmallFont(), UiKit.MUTED, TW));
		JPanel dots = new JPanel(new GridLayout(1, steps.length, 4, 0));
		dots.setOpaque(false);
		for (int i = 0; i < steps.length; i++)
		{
			JPanel d = new JPanel();
			d.setBackground(i <= step ? UiKit.ACTIVE : ColorScheme.MEDIUM_GRAY_COLOR);
			d.setPreferredSize(new Dimension(10, 4));
			dots.add(d);
		}
		p.add(Box.createVerticalStrut(4));
		p.add(UiKit.fill(dots));
		p.add(Box.createVerticalStrut(10));
		p.add(UiKit.wrapped(steps[step], FontManager.getRunescapeBoldFont(), UiKit.GOLD, TW));
		p.add(Box.createVerticalStrut(6));
		p.setAlignmentX(0f);
		return p;
	}

	private void buildNav()
	{
		nav.removeAll();
		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setOpaque(false);
		JButton back = UiKit.button(step == 0 ? (pathOnly ? "Cancel" : "Later") : "Back");
		back.setToolTipText(step == 0 && !pathOnly ? "Close this window. Your choices are kept; click Begin setup to carry on." : null);
		back.addActionListener(e ->
		{
			if (step == 0)
			{
				onClose.run();
			}
			else
			{
				show(step - 1);
			}
		});
		boolean last = step == steps.length - 1;
		JButton next = UiKit.button(last ? (pathOnly ? "Switch" : "Start") : step == 0 && !pathOnly ? "Let's go" : "Next");
		next.addActionListener(e ->
		{
			if (last)
			{
				onStart.accept(f.copy());
			}
			else
			{
				show(step + 1);
			}
		});
		buttons.add(back);
		buttons.add(next);
		nav.add(buttons, BorderLayout.CENTER);
	}

	private void text(String s)
	{
		body.add(UiKit.wrapped(s, FontManager.getRunescapeFont(), UiKit.TEXT, TW));
	}

	private void muted(String s)
	{
		body.add(UiKit.wrapped(s, FontManager.getRunescapeFont(), UiKit.MUTED, TW));
	}

	private void gap(int h)
	{
		body.add(Box.createVerticalStrut(h));
	}

	private void add(JComponent c)
	{
		body.add(UiKit.fill(c));
	}

	// ------------------------------------------------------------ steps

	private void welcome()
	{
		text("Random Maxing gives you one objective at a time, like \"gain 120k Fishing XP\", to guide you to max "
			+ "without having to decide what to train next.");
		gap(8);
		text("This takes about a minute:");
		gap(2);
		muted("\u2022  How objectives are picked");
		muted("\u2022  Which skills are in");
		muted("\u2022  The Collection Log (optional)");
		muted("\u2022  Bonus objectives (optional)");
		gap(8);
		muted("Everything can be changed later in the Paths and Settings tabs.");
	}

	private void objectives()
	{
		text("Pick how your next objective is chosen. Not sure? Pick one under Recommended in the list.");
		gap(6);
		JLabel about = UiKit.label(UiKit.wrap(UiKit.modeSummary(f.pathway), TW), FontManager.getRunescapeFont(), UiKit.MUTED);
		add(UiKit.pathwayCombo(f.pathway, id ->
		{
			boolean clogBefore = PathwayId.isClogPath(f.pathway);
			f.pathway = id;
			about.setText(UiKit.wrap(UiKit.modeSummary(id), TW));
			if (clogBefore != PathwayId.isClogPath(id))
			{
				redraw();
			}
			else
			{
				repack.run();
			}
		}));
		gap(4);
		add(about);
		gap(4);
		body.add(UiKit.wrapped("Hover a choice in the list for more detail.", FontManager.getRunescapeSmallFont(), UiKit.MUTED, TW));
		if (PathwayId.isClogPath(f.pathway))
		{
			gap(6);
			body.add(UiKit.wrapped("This mode uses your Collection Log, so log tracking will be turned on.",
				FontManager.getRunescapeFont(), UiKit.GOLD, TW));
		}
	}

	private void skills()
	{
		JCheckBox combat = UiKit.check("Include combat skills", f.setup.includeCombat);
		combat.addActionListener(e ->
		{
			f.setup.includeCombat = combat.isSelected();
			redraw();
		});
		add(combat);
		gap(8);
		text("Skills to train:");
		JPanel picks = new JPanel(new GridLayout(0, 2, 2, 0));
		picks.setOpaque(false);
		int picked = 0;
		for (Skill s : Skills.TRAINABLE)
		{
			boolean off = !f.setup.includeCombat && Skills.COMBAT.contains(s);
			JCheckBox c = UiKit.check(s.getName(), !off && f.setup.skills.contains(s));
			c.setEnabled(!off);
			c.addActionListener(e ->
			{
				if (c.isSelected())
				{
					f.setup.skills.add(s);
				}
				else
				{
					f.setup.skills.remove(s);
				}
			});
			picks.add(c);
			if (!off && f.setup.skills.contains(s))
			{
				picked++;
			}
		}
		gap(3);
		add(picks);
		if (picked == 0)
		{
			muted("Tick at least one skill.");
		}
		gap(12);
		text("Skills you already have at 99:");
		JComboBox<MaxedSkills> maxed = new JComboBox<>(MaxedSkills.values());
		maxed.setSelectedItem(f.setup.maxed);
		UiKit.styleCombo(maxed);
		maxed.addActionListener(e ->
		{
			f.setup.maxed = (MaxedSkills) maxed.getSelectedItem();
			redraw();
		});
		gap(3);
		add(maxed);
		muted(f.setup.maxed == MaxedSkills.OFF ? "Your 99s are left out." : "Objectives in a 99 count XP towards 200M.");
		if (f.setup.maxed == MaxedSkills.CHOSEN)
		{
			JPanel grid = new JPanel(new GridLayout(0, 3, 2, 0));
			grid.setOpaque(false);
			int n = 0;
			for (Skill s : Skills.TRAINABLE)
			{
				if (Skills.isMaxed(Skills.xp(xp, s)))
				{
					JCheckBox c = UiKit.check(s.getName(), f.setup.maxedChosen.contains(s));
					c.addActionListener(e ->
					{
						if (c.isSelected())
						{
							f.setup.maxedChosen.add(s);
						}
						else
						{
							f.setup.maxedChosen.remove(s);
						}
					});
					grid.add(c);
					n++;
				}
			}
			gap(4);
			if (n == 0)
			{
				muted("You have no 99s yet.");
			}
			else
			{
				add(grid);
			}
		}
	}

	private void collectionLog()
	{
		boolean clogPath = PathwayId.isClogPath(f.pathway);
		if (clogPath)
		{
			f.collectionLog = true;
		}
		text("The plugin can follow your Collection Log and hand out log goals, like \"get 1 new Fishing clog\".");
		gap(6);
		JCheckBox clog = UiKit.check(clogPath ? "Track my Collection Log (locked on)" : "Track my Collection Log", f.collectionLog);
		clog.setEnabled(!clogPath);
		clog.addActionListener(e ->
		{
			f.collectionLog = clog.isSelected();
			redraw();
		});
		add(clog);
		if (!f.collectionLog)
		{
			gap(6);
			muted("Leave it off if you only want skill objectives. You can turn it on later.");
			return;
		}

		if (!clogPath)
		{
			gap(10);
			text("How log goals fit in:");
			JLabel about = UiKit.label(UiKit.wrap(f.logMode.getDescription(), TW), FontManager.getRunescapeFont(), UiKit.MUTED);
			gap(3);
			add(UiKit.logModeCombo(f.logMode, m ->
			{
				f.logMode = m;
				about.setText(UiKit.wrap(m.getDescription(), TW));
				repack.run();
			}));
			gap(3);
			add(about);
		}
		else
		{
			gap(10);
			text("A clog goal accepts:");
			JComboBox<SkillClogScope> scope = new JComboBox<>(SkillClogScope.values());
			scope.setSelectedItem(f.clogScope);
			UiKit.styleCombo(scope);
			JLabel example = UiKit.label(UiKit.wrap("Example: " + f.clogScope.getExample(), TW),
				FontManager.getRunescapeSmallFont(), UiKit.MUTED);
			scope.addActionListener(e ->
			{
				f.clogScope = (SkillClogScope) scope.getSelectedItem();
				// Rebuild the step so the example gets the room it needs (it can be one line or three).
				javax.swing.SwingUtilities.invokeLater(this::redraw);
			});
			gap(3);
			add(scope);
			gap(2);
			add(example);
			gap(4);
			gap(4);
			JCheckBox pets = UiKit.check("Pets are required to finish a skill's log", f.clogPets);
			pets.addActionListener(e -> f.clogPets = pets.isSelected());
			add(pets);
			JCheckBox rare = UiKit.check("Rare items are required too", f.clogRare);
			rare.setToolTipText(UiKit.tooltip("Rare items", "Extremely rare clogs like the evil chicken outfit and the golden tench. "
				+ "Off: never asked for, but getting one still counts."));
			rare.addActionListener(e -> f.clogRare = rare.isSelected());
			add(rare);
		}
		gap(8);
		JCheckBox mark = UiKit.check("Mark log pages I still need to open", f.markPages);
		mark.addActionListener(e -> f.markPages = mark.isSelected());
		add(mark);
		gap(8);
		body.add(UiKit.wrapped("To sync, open each page of your Collection Log in game.",
			FontManager.getRunescapeFont(), UiKit.MUTED, TW));
	}

	static final BonusKind[] TIMED_ORDER = {
		BonusKind.HERB_RUN, BonusKind.BIRDHOUSE_RUN, BonusKind.TREE_RUN, BonusKind.FRUIT_TREE_RUN, BonusKind.HESPORI_RUN,
		BonusKind.FARM_CONTRACT, BonusKind.GUILD_PATCHES};
	static final String TOGETHER = "Time herbs and birdhouses together";
	static final String TOGETHER_TIP = "One reminder when both are ready. Off: one for each.";
	static final BonusKind[] CHALLENGE_ORDER = {BonusKind.QUEST, BonusKind.RAID, BonusKind.COMBAT_TASK, BonusKind.SKILL_BURST};

	private void bonus()
	{
		text("Optional extras beside your main objective, worth points.");

		body.add(UiKit.subHeader("Timed activities"));
		muted("A reminder when your farm runs are ready.");
		gap(4);
		JCheckBox timed = UiKit.check("Remind me about my runs", f.timedEnabled);
		timed.addActionListener(e ->
		{
			f.timedEnabled = timed.isSelected();
			redraw();
		});
		add(timed);
		if (f.timedEnabled)
		{
			kinds(TIMED_ORDER, true);
			if (f.bonusKinds.contains(BonusKind.HERB_RUN) && f.bonusKinds.contains(BonusKind.BIRDHOUSE_RUN))
			{
				JCheckBox both = UiKit.check(TOGETHER, f.bonusKinds.contains(BonusKind.FARM_AND_BIRDHOUSE));
				both.setToolTipText(TOGETHER_TIP);
				both.addActionListener(e ->
				{
					if (both.isSelected())
					{
						f.bonusKinds.add(BonusKind.FARM_AND_BIRDHOUSE);
					}
					else
					{
						f.bonusKinds.remove(BonusKind.FARM_AND_BIRDHOUSE);
					}
				});
				add(both);
			}
			patchLists();
			gap(4);
			JCheckBox now = UiKit.check("Start tracking now (my runs are ready)", f.startRunsNow);
			now.addActionListener(e -> f.startRunsNow = now.isSelected());
			add(now);
		}

		body.add(UiKit.subHeader("Random challenges"));
		JCheckBox chal = UiKit.check("Give me random challenges", f.challengesEnabled);
		chal.addActionListener(e ->
		{
			f.challengesEnabled = chal.isSelected();
			if (f.challengesEnabled && java.util.Collections.disjoint(f.bonusKinds, java.util.Arrays.asList(CHALLENGE_ORDER)))
			{
				f.bonusKinds.add(BonusKind.SKILL_BURST);
			}
			redraw();
		});
		add(chal);
		kinds(CHALLENGE_ORDER, f.challengesEnabled);
		if (f.challengesEnabled)
		{
			body.add(UiKit.wrapped("Only quests you can start.", FontManager.getRunescapeSmallFont(), UiKit.MUTED, TW));
		}
		gap(6);
		text("How often:");
		add(frequencySlider(f.challengesEnabled));
	}

	private void kinds(BonusKind[] order, boolean enabled)
	{
		JPanel grid = new JPanel(new GridLayout(0, 2, 4, 2));
		grid.setOpaque(false);
		for (BonusKind k : order)
		{
			JCheckBox c = UiKit.check(k.getLabel(), f.bonusKinds.contains(k));
			c.setEnabled(enabled);
			c.addActionListener(e ->
			{
				if (c.isSelected())
				{
					f.bonusKinds.add(k);
				}
				else
				{
					f.bonusKinds.remove(k);
				}
				if (k.getCategory() == com.randommaxing.bonus.BonusCategory.TIMED)
				{
					redraw();
				}
			});
			grid.add(c);
		}
		gap(3);
		add(grid);
		gap(3);
	}

	private void ready()
	{
		text("Here's what you picked:");
		gap(6);
		row("Objectives", f.pathway == null ? "Random Roll" : PathwayId.valueOf(f.pathway).getDisplayName());
		row("Skills", skillCount() + " of " + Skills.TRAINABLE.size());
		row("Your 99s", f.setup.maxed.toString());
		row("Collection Log", !f.collectionLog ? "Off" : PathwayId.isClogPath(f.pathway) ? "On" : "On \u00B7 " + f.logMode);
		if (pathOnly)
		{
			gap(10);
			muted("Press Switch to follow this path. If you have an objective going, you'll be asked whether to save it for later, "
				+ "keep working on it, or drop it.");
			return;
		}
		row("Timed activities", f.timedEnabled ? count(TIMED_ORDER) : "Off");
		row("Random challenges", f.challengesEnabled ? count(CHALLENGE_ORDER) + " \u00b7 "
			+ com.randommaxing.bonus.BonusSettings.frequencyWord(f.challengeFrequency).toLowerCase() : "Off");

		body.add(UiKit.subHeader("While you play"));
		JCheckBox box = UiKit.check("Progress box in game", f.progressBox);
		box.addActionListener(e -> f.progressBox = box.isSelected());
		add(box);
		JCheckBox chat = UiKit.check("Chat message", f.chatMessage);
		chat.addActionListener(e -> f.chatMessage = chat.isSelected());
		add(chat);
		JCheckBox desk = UiKit.check("Desktop notification when done", f.notify);
		desk.addActionListener(e -> f.notify = desk.isSelected());
		add(desk);
		JCheckBox snd = UiKit.check("Sound when done", f.sound);
		snd.addActionListener(e -> f.sound = snd.isSelected());
		add(snd);
		gap(10);
		muted("Press Start and your first objective appears in the side panel. Use Back to change anything.");
	}

	private int skillCount()
	{
		int n = 0;
		for (Skill s : Skills.TRAINABLE)
		{
			if (f.setup.skills.contains(s) && (f.setup.includeCombat || !Skills.COMBAT.contains(s)))
			{
				n++;
			}
		}
		return n;
	}

	private String count(BonusKind[] order)
	{
		int n = 0;
		for (BonusKind k : order)
		{
			if (f.bonusKinds.contains(k))
			{
				n++;
			}
		}
		return n + " kind" + (n == 1 ? "" : "s");
	}

	/** Patch locations (OSRS Wiki, Dec 2026), for the "tick the patches you use" lists. */
	static final java.util.Map<com.randommaxing.bonus.RunType, String[]> PATCHES = new java.util.EnumMap<>(com.randommaxing.bonus.RunType.class);
	static
	{
		PATCHES.put(com.randommaxing.bonus.RunType.HERB, new String[]{"Falador", "Port Phasmatys", "Catherby", "Ardougne",
			"Hosidius", "Troll Stronghold", "Harmony Island", "Weiss", "Farming Guild", "Ortus Farm"});
		PATCHES.put(com.randommaxing.bonus.RunType.TREE, new String[]{"Lumbridge", "Varrock", "Falador", "Taverley",
			"Gnome Stronghold", "Farming Guild", "Nemus Retreat"});
		PATCHES.put(com.randommaxing.bonus.RunType.FRUIT_TREE, new String[]{"Gnome Stronghold", "Catherby", "Tree Gnome Village",
			"Brimhaven", "Lletya", "Farming Guild", "Kastori"});
	}

	/** For each run you ticked: tick the patches you use (the count is how many you tick). */
	private void patchLists()
	{
		boolean any = false;
		for (com.randommaxing.bonus.RunType t : new com.randommaxing.bonus.RunType[]{com.randommaxing.bonus.RunType.HERB,
			com.randommaxing.bonus.RunType.TREE, com.randommaxing.bonus.RunType.FRUIT_TREE, com.randommaxing.bonus.RunType.BIRDHOUSE})
		{
			boolean on = false;
			for (BonusKind k : f.bonusKinds)
			{
				on |= k.runs().contains(t);
			}
			if (!on)
			{
				continue;
			}
			any = true;
			gap(6);
			if (t == com.randommaxing.bonus.RunType.BIRDHOUSE)
			{
				JPanel row = new JPanel(new GridLayout(1, 2, 6, 0));
				row.setOpaque(false);
				row.add(UiKit.label("Birdhouses you set:", FontManager.getRunescapeSmallFont(), UiKit.TEXT));
				row.add(patchCombo(t, f.patches.getOrDefault(t, 0), n -> f.patches.put(t, n)));
				row.setAlignmentX(0f);
				add(row);
				continue;
			}
			String[] names = PATCHES.get(t);
			java.util.Set<String> ticked = f.patchNames.computeIfAbsent(t, k ->
			{
				// Coming back to setup: tick as many as your saved number.
				java.util.Set<String> start = new java.util.LinkedHashSet<>();
				for (int i = 0; i < Math.min(names.length, f.patches.getOrDefault(t, 0)); i++)
				{
					start.add(names[i]);
				}
				return start;
			});
			text(patchNoun(t) + " you use:");
			JPanel grid = new JPanel(new GridLayout(0, 2, 4, 1));
			grid.setOpaque(false);
			for (String n : names)
			{
				JCheckBox c = UiKit.check(n, ticked.contains(n));
				c.setFont(FontManager.getRunescapeSmallFont());
				c.addActionListener(e ->
				{
					if (c.isSelected())
					{
						ticked.add(n);
					}
					else
					{
						ticked.remove(n);
					}
					f.patches.put(t, ticked.size());
				});
				grid.add(c);
			}
			grid.setAlignmentX(0f);
			add(grid);
		}
		if (any)
		{
			body.add(UiKit.wrapped("None ticked? Your first run counts them.",
				FontManager.getRunescapeSmallFont(), UiKit.MUTED, TW));
		}
	}

	static String patchNoun(com.randommaxing.bonus.RunType t)
	{
		switch (t)
		{
			case HERB:
				return "Herb patches";
			case TREE:
				return "Tree patches";
			case FRUIT_TREE:
				return "Fruit tree patches";
			case HESPORI:
				return "Hespori";
			case BIRDHOUSE:
			default:
				return "Birdhouses";
		}
	}

	static int patchMax(com.randommaxing.bonus.RunType t)
	{
		return com.randommaxing.bonus.BonusSettings.max(t);
	}

	/** "Not sure", 1, 2 ... for a run's patch count; 0 = not sure. */
	static JComboBox<String> patchCombo(com.randommaxing.bonus.RunType t, int value, java.util.function.IntConsumer onPick)
	{
		String[] items = new String[patchMax(t) + 1];
		items[0] = "Not sure";
		for (int i = 1; i < items.length; i++)
		{
			items[i] = String.valueOf(i);
		}
		JComboBox<String> c = new JComboBox<>(items);
		c.setSelectedIndex(Math.max(0, Math.min(items.length - 1, value)));
		UiKit.styleCombo(c);
		c.addActionListener(e -> onPick.accept(c.getSelectedIndex()));
		return c;
	}

	/** 1 (rare) to 10 (often), with a word for the current choice. */
	private JComponent frequencySlider(boolean enabled)
	{
		JPanel p = new JPanel(new BorderLayout(8, 0));
		p.setOpaque(false);
		javax.swing.JSlider slider = new javax.swing.JSlider(1, 10, Math.max(1, Math.min(10, f.challengeFrequency)));
		slider.setOpaque(false);
		slider.setMajorTickSpacing(1);
		slider.setSnapToTicks(true);
		slider.setPaintTicks(true);
		java.util.Hashtable<Integer, JComponent> labels = new java.util.Hashtable<>();
		labels.put(1, UiKit.label("Rare", FontManager.getRunescapeSmallFont(), UiKit.MUTED));
		labels.put(10, UiKit.label("Often", FontManager.getRunescapeSmallFont(), UiKit.MUTED));
		slider.setLabelTable(labels);
		slider.setPaintLabels(true);
		slider.setEnabled(enabled);
		JLabel word = UiKit.label(com.randommaxing.bonus.BonusSettings.frequencyWord(slider.getValue()),
			FontManager.getRunescapeFont(), enabled ? Color.WHITE : UiKit.MUTED);
		word.setPreferredSize(new Dimension(80, word.getPreferredSize().height));
		slider.addChangeListener(e ->
		{
			f.challengeFrequency = slider.getValue();
			word.setText(com.randommaxing.bonus.BonusSettings.frequencyWord(slider.getValue()));
		});
		p.add(slider, BorderLayout.CENTER);
		p.add(word, BorderLayout.EAST);
		return p;
	}

	private void row(String name, String value)
	{
		JPanel r = new JPanel(new BorderLayout(8, 0));
		r.setOpaque(false);
		r.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		r.add(UiKit.label(name, FontManager.getRunescapeFont(), UiKit.MUTED), BorderLayout.WEST);
		r.add(UiKit.label(value, FontManager.getRunescapeFont(), Color.WHITE), BorderLayout.EAST);
		add(r);
	}
}
