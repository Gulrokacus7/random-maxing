package com.randommaxing.ui;

import com.randommaxing.MaxedSkills;
import com.randommaxing.RandomMaxingConfig;
import com.randommaxing.bonus.BonusBoxMode;
import com.randommaxing.bonus.BonusKind;
import com.randommaxing.clog.LogMode;
import com.randommaxing.bonus.BonusState;
import com.randommaxing.bonus.GlowColor;
import com.randommaxing.bonus.GlowStrength;
import com.randommaxing.bonus.RunType;
import com.randommaxing.bonus.TimedActivities;
import com.randommaxing.engine.Skills;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import net.runelite.api.Skill;
import net.runelite.client.ui.FontManager;

/**
 * Settings tab: the everyday settings, the run timers and the reset. These settings are hidden from
 * RuneLite's own settings page, so each one has a single home. Every change is saved at once.
 */
final class SettingsView extends JPanel
{
	private static final int TEXT_WIDTH = 146;

	private final Runnable onReset;
	private Runnable onFullReset = () -> { };
	private SettingsActions actions = SettingsActions.NONE;

	/** What is drawn now. Same again = only the timers' text changes, so open menus and lists stay open. */
	private Object drawn;
	private PanelSnapshot lastSnap;
	/** The settings part of it. */
	private Map<String, Object> drawnSettings;
	private final Map<RunType, JLabel> timerLabels = new EnumMap<>(RunType.class);

	SettingsView(Runnable onReset)
	{
		this.onReset = onReset;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
	}

	void setActions(SettingsActions a)
	{
		actions = a == null ? SettingsActions.NONE : a;
	}

	void setOnFullReset(Runnable r)
	{
		onFullReset = r;
	}

	void update(PanelSnapshot snap)
	{
		BonusState st = snap.bonus == null ? null : snap.bonus.state;
		lastSnap = snap;
		Map<String, Object> settings = new HashMap<>(snap.settings);
		Object now = java.util.Arrays.asList(settings, snap.loggedIn, nines(snap), clogPath(snap),
			st == null ? null : new HashMap<>(st.getPatchesKnown()), snap.loadouts);
		if (now.equals(drawn))
		{
			updateTimers(snap);
			return;
		}
		drawn = now;
		drawnSettings = settings;
		removeAll();
		timerLabels.clear();
		if (!snap.settings.isEmpty())
		{
			general(snap.settings);
			activityAlerts(snap.settings);
			runs(snap, st);
			challenges(snap.settings);
			loadouts(snap);
			collectionLog(snap.settings);
			amounts(snap.settings);
			skills(snap);
			fineTuning(snap);
		}
		if (snap.loggedIn)
		{
			add(Box.createVerticalStrut(8));
			JButton reset = UiKit.danger("Reset…");
			reset.addActionListener(e -> reset());
			add(UiKit.buttonRow(reset));
		}
		updateTimers(snap);
		revalidate();
		repaint();
	}

	// ------------------------------------------------------------ sections

	private void general(Map<String, Object> s)
	{
		JPanel box = section("On the game screen");
		check(box, s, "bonusOverlay", "Progress box", "Hides in combat. Hold Alt to drag it.");
		pick(box, s, "bonusBox", "Bonus shows", BonusBoxMode.values());
		pick(box, s, "glowColor", "Glow color", GlowColor.values());
		pick(box, s, "glowStrength", "Glow", GlowStrength.values());
		finish(box);

		JPanel card = section("General");
		check(card, s, "chatMessage", "Chat message", null);
		check(card, s, "notify", "Desktop notification", null);
		check(card, s, "sound", "Sound when done", null);
		check(card, s, "autoNext", "Start the next objective by itself", "Off: you press a button for the next one.");
		check(card, s, "showXpRate", "Show XP/hr and time left", null);
		finish(card);
	}

	private void activityAlerts(Map<String, Object> s)
	{
		JPanel card = section("Activity alerts");
		check(card, s, "alertsOn", "Activity alerts", "The same switch as the top of the progress box.");
		card.add(UiKit.subHeader("Alert me when I stop"));
		java.util.Set<com.randommaxing.alerts.AlertActivity> chosen = alertActivities(s);
		JPanel grid = new JPanel(new java.awt.GridLayout(0, 2, 2, 0));
		grid.setOpaque(false);
		for (com.randommaxing.alerts.AlertActivity a : com.randommaxing.alerts.AlertActivity.values())
		{
			JCheckBox c = UiKit.check(a.getLabel(), chosen.contains(a));
			c.setFont(FontManager.getRunescapeSmallFont());
			c.addActionListener(e ->
			{
				java.util.Set<com.randommaxing.alerts.AlertActivity> now = alertActivities(s);
				if (c.isSelected())
				{
					now.add(a);
				}
				else
				{
					now.remove(a);
				}
				StringBuilder csv = new StringBuilder();
				for (com.randommaxing.alerts.AlertActivity x : now)
				{
					csv.append(csv.length() == 0 ? "" : ",").append(x.name());
				}
				actions.set("alertActivities", csv.toString());
			});
			grid.add(c);
		}
		UiKit.stretch(grid);
		card.add(grid);
		pick(card, s, "alertDelay", "After", com.randommaxing.alerts.AlertDelay.values());
		card.add(UiKit.subHeader("How"));
		check(card, s, "alertSound", "Sound", null);
		if (on(s, "alertSound"))
		{
			pick(card, s, "alertSoundChoice", "Sound", com.randommaxing.alerts.AlertSound.values());
			pick(card, s, "alertVolume", "Volume", com.randommaxing.alerts.AlertVolume.values());
		}
		check(card, s, "alertFlash", "Flash the screen edges", null);
		if (on(s, "alertFlash"))
		{
			pick(card, s, "alertFlashColor", "Color", GlowColor.values());
			pick(card, s, "alertFlashStrength", "Strength", com.randommaxing.alerts.FlashStrength.values());
			pick(card, s, "alertFlashLength", "Length", com.randommaxing.alerts.FlashLength.values());
		}
		check(card, s, "alertOnlyUnfocused", "Only when RuneLite isn't the active window", null);
		JButton sound = UiKit.button("Test sound");
		sound.addActionListener(e -> actions.testAlertSound());
		JButton flash = UiKit.button("Test flash");
		flash.addActionListener(e -> actions.testAlertFlash());
		card.add(UiKit.buttonsRow(sound, flash));
		finish(card);
	}

	/** The activities ticked in the Activity alerts section. */
	static java.util.Set<com.randommaxing.alerts.AlertActivity> alertActivities(Map<String, Object> s)
	{
		java.util.Set<com.randommaxing.alerts.AlertActivity> out = EnumSet.noneOf(com.randommaxing.alerts.AlertActivity.class);
		Object v = s.get("alertActivities");
		if (v instanceof String)
		{
			for (String part : ((String) v).split(","))
			{
				for (com.randommaxing.alerts.AlertActivity a : com.randommaxing.alerts.AlertActivity.values())
				{
					if (a.name().equals(part.trim()))
					{
						out.add(a);
					}
				}
			}
		}
		return out;
	}

	private void amounts(Map<String, Object> s)
	{
		JPanel card = section("XP per objective");
		card.add(UiKit.wrapped("How much XP objectives ask for, by skill level.", FontManager.getRunescapeFont(), UiKit.MUTED, TEXT_WIDTH));
		JButton edit = UiKit.button("Edit XP table");
		edit.addActionListener(e -> XpTableEditor.open(this, (String) s.get("xpTable"), t -> actions.set("xpTable", t)));
		card.add(UiKit.buttonsRow(edit));
		Object size = s.get("difficulty");
		JCheckBox roll = UiKit.check("Use it for Random Roll", size == com.randommaxing.engine.Difficulty.TABLE);
		roll.setToolTipText("Pathways and XP bursts use the table already. Off: the size picked on the Paths tab.");
		roll.addActionListener(e -> actions.set("difficulty",
			roll.isSelected() ? com.randommaxing.engine.Difficulty.TABLE : com.randommaxing.engine.Difficulty.CUSTOM));
		card.add(UiKit.fill(roll));
		finish(card);
	}

	private void runs(PanelSnapshot snap, BonusState st)
	{
		Map<String, Object> s = snap.settings;
		JPanel card = section("Farm & birdhouse runs");
		check(card, s, "bonusTimedEnabled", "Remind me when they're ready", null);
		if (on(s, "bonusTimedEnabled"))
		{
			soonField(card, s);
			card.add(UiKit.subHeader("Runs"));
			Set<RunType> used = EnumSet.noneOf(RunType.class);
			for (BonusKind k : SetupWizard.TIMED_ORDER)
			{
				check(card, s, k.getConfigKey(), k.getLabel(), k == BonusKind.FARM_CONTRACT ? "What to plant for Guildmaster Jane, when it's ready, and when to hand it in."
					: k == BonusKind.GUILD_PATCHES ? "Farming Guild patches you pick, when they're ready. The herb patch is part of your herb run." : null);
				if (k == BonusKind.FARM_CONTRACT && on(s, k.getConfigKey()))
				{
					withRuns(card, s, "bonusContractWithRuns", "Show it with my next farm or birdhouse run",
						"A contract you can work on waits and comes up beside that run. Off: it comes up by itself.");
				}
				if (k == BonusKind.GUILD_PATCHES && on(s, k.getConfigKey()))
				{
					guildPatches(card, s);
				}
				if (on(s, k.getConfigKey()))
				{
					used.addAll(k.runs());
				}
				if (k == BonusKind.BIRDHOUSE_RUN && used.containsAll(BonusKind.FARM_AND_BIRDHOUSE.runs()))
				{
					JCheckBox c = UiKit.check(UiKit.wrap(SetupWizard.TOGETHER, TEXT_WIDTH - 44), on(s, "bonusRunsTogether"));
					c.setToolTipText(SetupWizard.TOGETHER_TIP);
					c.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0));
					c.addActionListener(e -> actions.set("bonusRunsTogether", c.isSelected()));
					card.add(UiKit.fill(c));
				}
			}
			if (!used.isEmpty())
			{
				card.add(UiKit.subHeader("Timers"));
				if (st == null)
				{
					card.add(UiKit.wrapped("Log in to see and change your timers.", FontManager.getRunescapeFont(), UiKit.MUTED, TEXT_WIDTH));
				}
				else
				{
					for (RunType t : used)
					{
						card.add(timerRow(t));
					}
				}
				if (!used.equals(EnumSet.of(RunType.HESPORI)))
				{
					card.add(UiKit.subHeader("How many per run"));
				}
				for (RunType t : used)
				{
					if (t != RunType.HESPORI)
					{
						String key = patchKey(t);
						int n = number(s, key);
						JComboBox<String> c = SetupWizard.patchCombo(t, n, v -> actions.set(key, v));
						int known = st == null ? 0 : st.getPatchesKnown().getOrDefault(t.name(), 0);
						c.setToolTipText(n == 0 && known > 0 ? "Counted so far: " + known : "Not sure: your first run counts them.");
						choice(card, SetupWizard.patchNoun(t), c);
					}
				}
				Set<Integer> minutes = new TreeSet<>(java.util.Arrays.asList(15, 30, 45, 60, 90, 120));
				int group = number(s, "bonusGroupingMinutes");
				minutes.add(group);
				JComboBox<Integer> c = new JComboBox<>(minutes.toArray(new Integer[0]));
				c.setSelectedItem(group);
				UiKit.styleCombo(c);
				c.addActionListener(e -> actions.set("bonusGroupingMinutes", c.getSelectedItem()));
				c.setToolTipText("Patches planted this close together count as one run.");
				choice(card, "Minutes per run", c);
			}
		}
		finish(card);
	}

	/** Which guild patches to follow, and whether they come up with a run. */
	private void guildPatches(JPanel card, Map<String, Object> s)
	{
		Set<?> saved = (Set<?>) s.get("bonusGuildPatchList");
		Set<com.randommaxing.bonus.GuildCrops.Patch> picked = EnumSet.noneOf(com.randommaxing.bonus.GuildCrops.Patch.class);
		for (com.randommaxing.bonus.GuildCrops.Patch p : com.randommaxing.bonus.GuildPatches.CHOICES)
		{
			if (saved != null && saved.contains(p))
			{
				picked.add(p);
			}
			JCheckBox c = UiKit.check(p.label, picked.contains(p));
			c.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0));
			JComponent when = com.randommaxing.bonus.GuildPatches.REGROWS.contains(p) ? regrow(s, p) : null;
			c.addActionListener(e ->
			{
				if (when != null)
				{
					when.setVisible(c.isSelected());
					card.revalidate();
				}
				if (c.isSelected())
				{
					picked.add(p);
				}
				else
				{
					picked.remove(p);
				}
				setQuietly("bonusGuildPatchList", picked.isEmpty() ? EnumSet.noneOf(com.randommaxing.bonus.GuildCrops.Patch.class) : EnumSet.copyOf(picked));
			});
			card.add(UiKit.fill(c));
			if (when != null)
			{
				when.setVisible(c.isSelected());
				card.add(UiKit.fill(when));
			}
		}
		withRuns(card, s, "bonusGuildWithRuns", "Show them with my next farm or birdhouse run",
			"Ready patches wait and come up beside that run. Off: they come up by themselves as soon as they're ready.");
	}

	private void withRuns(JPanel card, Map<String, Object> s, String key, String text, String tip)
	{
		JCheckBox with = UiKit.check(UiKit.wrap(text, TEXT_WIDTH - 44), on(s, key));
		with.setToolTipText(tip);
		with.setBorder(BorderFactory.createEmptyBorder(2, 18, 2, 0));
		with.addActionListener(e -> setQuietly(key, with.isSelected()));
		card.add(UiKit.fill(with));
	}

	/** For a patch that grows back: bring it up each time it's full, or only when a new one has grown. */
	private JComponent regrow(Map<String, Object> s, com.randommaxing.bonus.GuildCrops.Patch p)
	{
		Set<?> saved = (Set<?>) s.get("bonusGuildRegrow");
		JComboBox<String> c = new JComboBox<>(new String[]{"Each time it's full", "Only newly grown"});
		c.setSelectedIndex(saved == null || saved.contains(p) ? 0 : 1);
		UiKit.styleCombo(c);
		c.setToolTipText("It grows back after you pick it. Follow that too, or only a new one you planted?");
		c.addActionListener(e ->
		{
			Set<com.randommaxing.bonus.GuildCrops.Patch> next = EnumSet.noneOf(com.randommaxing.bonus.GuildCrops.Patch.class);
			Set<?> now = (Set<?>) (drawnSettings == null ? s : drawnSettings).get("bonusGuildRegrow");
			for (com.randommaxing.bonus.GuildCrops.Patch o : com.randommaxing.bonus.GuildPatches.REGROWS)
			{
				if (o == p ? c.getSelectedIndex() == 0 : now == null || now.contains(o))
				{
					next.add(o);
				}
			}
			setQuietly("bonusGuildRegrow", next);
		});
		JPanel row = new JPanel(new java.awt.BorderLayout());
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(1, 36, 3, 0));
		row.add(c);
		return row;
	}

	/** How far ahead the box mentions a run: typed in minutes ("2h" works too). */
	private void soonField(JPanel card, Map<String, Object> s)
	{
		String key = "bonusSoonMinutes";
		javax.swing.JTextField c = new javax.swing.JTextField(String.valueOf(number(s, key)));
		c.setToolTipText("<html><body style='width:200px'>When a run is ready, the box also says what else will be ready "
			+ "within this many minutes. 0 = off.</body></html>");
		Runnable save = () ->
		{
			int typed = parseMinutes(c.getText());
			if (typed < 0)
			{
				c.setText(String.valueOf(number(s, key)));
			}
			else if (typed != number(s, key))
			{
				s.put(key, typed);
				c.setText(String.valueOf(typed));
				setQuietly(key, typed);
			}
		};
		c.addActionListener(e -> save.run());
		c.addFocusListener(new java.awt.event.FocusAdapter()
		{
			@Override
			public void focusLost(java.awt.event.FocusEvent e)
			{
				save.run();
			}
		});
		row(card, "Note what's ready soon (minutes)", c.getToolTipText(), c, 50);
	}

	private void challenges(Map<String, Object> s)
	{
		JPanel card = section("Random challenges");
		check(card, s, "bonusChallengesEnabled", "Give me random challenges", null);
		if (on(s, "bonusChallengesEnabled"))
		{
			card.add(UiKit.subHeader("Kinds"));
			for (BonusKind k : SetupWizard.CHALLENGE_ORDER)
			{
				check(card, s, k.getConfigKey(), k.getLabel(), null);
			}
			card.add(UiKit.subHeader("When"));
			check(card, s, "bonusBetween", "On a new objective", null);
			check(card, s, "bonusMidway", "Halfway through one", null);
			JComboBox<String> often = new JComboBox<>();
			for (int i = 1; i <= 10; i++)
			{
				often.addItem(i + (i == 1 ? " (rare)" : i == 10 ? " (often)" : ""));
			}
			often.setSelectedIndex(Math.max(1, Math.min(10, number(s, "bonusChallengeFrequency"))) - 1);
			UiKit.styleCombo(often);
			often.addActionListener(e -> actions.set("bonusChallengeFrequency", often.getSelectedIndex() + 1));
			choice(card, "How often", often);
			if (on(s, BonusKind.SKILL_BURST.getConfigKey()))
			{
				Set<Integer> sizes = new TreeSet<>(java.util.Arrays.asList(10, 25, 50, 75, 100));
				int size = number(s, "bonusBurstSize");
				sizes.add(size);
				JComboBox<String> c = new JComboBox<>();
				for (int v : sizes)
				{
					c.addItem(v + "%");
				}
				c.setSelectedItem(size + "%");
				UiKit.styleCombo(c);
				c.addActionListener(e -> actions.set("bonusBurstSize", Integer.parseInt(((String) c.getSelectedItem()).replace("%", ""))));
				c.setToolTipText("Compared to the biggest normal objective for your level.");
				choice(card, "XP burst size", c);
			}
		}
		finish(card);
	}

	/** The parts under Advanced by config section, with their titles. */
	static final Map<String, String> FINE = new java.util.LinkedHashMap<>();
	static
	{
		FINE.put(RandomMaxingConfig.xpSection, "XP amounts");
		FINE.put(RandomMaxingConfig.levelSection, "Level amounts");
		FINE.put(RandomMaxingConfig.selectionSection, "Picking skills");
		FINE.put(RandomMaxingConfig.mixedSection, "Random Roll: Mixed mode");
		FINE.put(RandomMaxingConfig.challengeSection, "Special challenges");
		FINE.put(RandomMaxingConfig.pathwayObjectiveSection, "Path objectives");
		FINE.put(RandomMaxingConfig.pathwayRuleSection, "Path rules");
		FINE.put(RandomMaxingConfig.clogSection, "Collection Log extras");
		FINE.put(RandomMaxingConfig.clogObjectiveSection, "Collection Log goals");
	}

	private static final String ADVANCED = "advanced";
	/** The Advanced button and the parts under it that are open. */
	private final Set<String> open = new java.util.HashSet<>();

	/** Opens Advanced and every part, for the preview. */
	void openAdvanced()
	{
		open.add(ADVANCED);
		open.addAll(FINE.keySet());
		PanelSnapshot last = lastSnap;
		drawn = null;
		update(last);
	}

	private void fineTuning(PanelSnapshot snap)
	{
		if (snap.fine.isEmpty())
		{
			return;
		}
		add(Box.createVerticalStrut(12));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setVisible(open.contains(ADVANCED));
		JButton advanced = UiKit.button("");
		Runnable title = () -> advanced.setText(open.contains(ADVANCED) ? "Advanced \u25B4" : "Advanced \u25BE");
		title.run();
		advanced.setToolTipText("Fine-tuning. You don't need any of it to play.");
		advanced.addActionListener(e ->
		{
			if (!open.remove(ADVANCED))
			{
				open.add(ADVANCED);
			}
			card.setVisible(open.contains(ADVANCED));
			title.run();
			revalidate();
		});
		add(UiKit.buttonRow(advanced));
		add(Box.createVerticalStrut(4));
		for (Map.Entry<String, String> part : FINE.entrySet())
		{
			JPanel list = new JPanel();
			list.setOpaque(false);
			list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
			list.setAlignmentX(0f);
			for (FineOption o : snap.fine)
			{
				if (part.getKey().equals(o.section))
				{
					fineOption(list, snap.settings, o);
				}
			}
			list.setVisible(open.contains(part.getKey()));
			JButton head = UiKit.smallButton("");
			Runnable text = () -> head.setText(part.getValue() + (open.contains(part.getKey()) ? " \u25B4" : " \u25BE"));
			text.run();
			head.addActionListener(e ->
			{
				if (!open.remove(part.getKey()))
				{
					open.add(part.getKey());
				}
				list.setVisible(open.contains(part.getKey()));
				text.run();
				card.setMaximumSize(null);
				UiKit.stretch(card);
				revalidate();
			});
			card.add(Box.createVerticalStrut(4));
			card.add(UiKit.buttonsRow(head));
			card.add(list);
		}
		finish(card);
	}

	/** The control that fits the option's value. */
	private void fineOption(JPanel list, Map<String, Object> s, FineOption o)
	{
		Object v = s.get(o.key);
		String tip = "<html><body style='width:200px'>" + o.description + "</body></html>";
		if (v instanceof Boolean)
		{
			JCheckBox c = UiKit.check(UiKit.wrap(o.name, TEXT_WIDTH - 24), (Boolean) v);
			c.setToolTipText(tip);
			c.addActionListener(e -> setQuietly(o.key, c.isSelected()));
			list.add(UiKit.fill(c));
		}
		else if (v instanceof Integer)
		{
			int now = Math.max(o.min, Math.min(o.max, (Integer) v));
			javax.swing.JSpinner c = new javax.swing.JSpinner(new javax.swing.SpinnerNumberModel(now, o.min, o.max, o.max > 1000 ? 5000 : 1));
			c.addChangeListener(e -> setQuietly(o.key, c.getValue()));
			row(list, o.name, tip, c, o.max > 1000 ? 100 : 62);
		}
		else if (v instanceof Enum)
		{
			JComboBox<Object> c = new JComboBox<>(choices(v));
			c.setSelectedItem(v);
			UiKit.styleCombo(c);
			c.addActionListener(e -> setQuietly(o.key, c.getSelectedItem()));
			list.add(caption(o.name, tip));
			list.add(UiKit.fill(c));
		}
		else if (v instanceof String)
		{
			javax.swing.JTextField c = new javax.swing.JTextField((String) v);
			c.setToolTipText(tip);
			Runnable save = () ->
			{
				if (!c.getText().trim().equals(((String) s.get(o.key)).trim()))
				{
					s.put(o.key, c.getText().trim());
					setQuietly(o.key, c.getText().trim());
				}
			};
			c.addActionListener(e -> save.run());
			c.addFocusListener(new java.awt.event.FocusAdapter()
			{
				@Override
				public void focusLost(java.awt.event.FocusEvent e)
				{
					save.run();
				}
			});
			list.add(caption(o.name, tip));
			list.add(UiKit.fill(c));
		}
		else if ("mixPathways".equals(o.key) && v instanceof Set)
		{
			list.add(caption("Mix of All uses (none ticked = all)", null));
			Set<com.randommaxing.pathway.MixPathway> picked = EnumSet.noneOf(com.randommaxing.pathway.MixPathway.class);
			for (com.randommaxing.pathway.MixPathway p : com.randommaxing.pathway.MixPathway.values())
			{
				if (((Set<?>) v).contains(p))
				{
					picked.add(p);
				}
				JCheckBox c = UiKit.check(UiKit.wrap(p.toString(), TEXT_WIDTH - 24), picked.contains(p));
				c.addActionListener(e ->
				{
					if (c.isSelected())
					{
						picked.add(p);
					}
					else
					{
						picked.remove(p);
					}
					setQuietly(o.key, EnumSet.copyOf(picked));
				});
				list.add(UiKit.fill(c));
			}
		}
	}

	/** Every choice for an option that picks from a list. */
	static Object[] choices(Object v)
	{
		return v instanceof com.randommaxing.engine.FixedIncrement ? com.randommaxing.engine.FixedIncrement.values()
			: v instanceof com.randommaxing.pathway.ObjectiveKind ? com.randommaxing.pathway.ObjectiveKind.values()
			: v instanceof com.randommaxing.pathway.PathwayDifficulty ? com.randommaxing.pathway.PathwayDifficulty.values()
			: v instanceof com.randommaxing.pathway.BaselineMode ? com.randommaxing.pathway.BaselineMode.values()
			: v instanceof com.randommaxing.clog.SkillClogScope ? com.randommaxing.clog.SkillClogScope.values()
			: new Object[]{v};
	}

	private static javax.swing.JComponent caption(String name, String tip)
	{
		JLabel l = UiKit.label(UiKit.wrap(name, TEXT_WIDTH), FontManager.getRunescapeSmallFont(), UiKit.TEXT);
		l.setToolTipText(tip);
		l.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
		return UiKit.fill(l);
	}

	private static void row(JPanel list, String name, String tip, javax.swing.JComponent c, int width)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(3, 0, 0, 0));
		JLabel l = UiKit.label(UiKit.wrap(name, width > 90 ? 66 : 96), FontManager.getRunescapeSmallFont(), UiKit.TEXT);
		l.setToolTipText(tip);
		row.add(l, BorderLayout.CENTER);
		c.setPreferredSize(new java.awt.Dimension(width, 24));
		JPanel holder = new JPanel(new java.awt.GridBagLayout());
		holder.setOpaque(false);
		holder.add(c);
		row.add(holder, BorderLayout.EAST);
		list.add(UiKit.fill(row));
	}

	/** Saves without redrawing the tab, so typing and clicking through numbers isn't interrupted. */
	private void setQuietly(String key, Object value)
	{
		if (drawnSettings != null)
		{
			drawnSettings.put(key, value);
		}
		actions.set(key, value);
	}

	private void collectionLog(Map<String, Object> s)
	{
		JPanel card = section("Collection Log");
		check(card, s, "collectionLog", "Track my Collection Log", null);
		if (on(s, "collectionLog"))
		{
			pick(card, s, "logMode", "Log goals", LogMode.values());
			if (s.get("logMode") instanceof LogMode)
			{
				card.add(UiKit.wrapped(((LogMode) s.get("logMode")).getDescription(), FontManager.getRunescapeFont(), UiKit.MUTED, TEXT_WIDTH));
			}
			if (s.get("logMode") == LogMode.COMBINED)
			{
				Set<Integer> chances = new TreeSet<>(java.util.Arrays.asList(10, 25, 50, 75, 90));
				int chance = number(s, "logCombinedChance");
				chances.add(chance);
				JComboBox<String> c = new JComboBox<>(chances.stream().map(n -> n + "%").toArray(String[]::new));
				c.setSelectedItem(chance + "%");
				UiKit.styleCombo(c);
				c.addActionListener(e -> actions.set("logCombinedChance", Integer.parseInt(((String) c.getSelectedItem()).replace("%", ""))));
				choice(card, "Log goal chance", c);
			}
			check(card, s, "logChat", "Chat message for new items", null);
			check(card, s, "logNotify", "Desktop notification for new items", null);
			check(card, s, "markUnsyncedPages", "Mark pages I haven't opened", "A blue dot in the game's Collection Log. Opening a page syncs it.");
		}
		card.add(UiKit.subHeader("Skilling clogs"));
		check(card, s, "skillClogPets", "Pets are required", "Off: they never come up as goals, but still count.");
		check(card, s, "skillClogRare", "Rare items are required", "Off: very rare items never come up as goals, but still count.");
		finish(card);
	}

	private void loadouts(PanelSnapshot snap)
	{
		Map<String, Object> s = snap.settings;
		JPanel card = section("Bank loadouts");
		check(card, s, "bankLoadouts", "Dice tab in my bank", "Uses RuneLite's Bank Tags plugin, so keep that on.");
		if (on(s, "bankLoadouts"))
		{
			check(card, s, "loadoutMain", "Items for my objective", null);
			check(card, s, "loadoutBonus", "Items for my bonus", "Only while that bonus is on show.");
			card.add(UiKit.subHeader("My loadouts"));
			for (com.randommaxing.loadout.Loadout l : snap.loadouts)
			{
				JPanel row = new JPanel(new BorderLayout(6, 0));
				row.setOpaque(false);
				row.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
				row.add(UiKit.label(l.getName(), FontManager.getRunescapeFont(), l.isDisabled() ? UiKit.MUTED : Color.WHITE), BorderLayout.CENTER);
				JButton edit = UiKit.smallButton("Edit");
				edit.addActionListener(e -> LoadoutEditor.open(this, l, actions::saveLoadout, () -> actions.deleteLoadout(l.getId())));
				row.add(edit, BorderLayout.EAST);
				card.add(UiKit.fill(row));
			}
			if (snap.loadouts.isEmpty())
			{
				card.add(UiKit.wrapped(snap.loggedIn ? "None yet. In your bank, right-click the dice and choose Set up." : "Log in to see your loadouts.",
					FontManager.getRunescapeFont(), UiKit.MUTED, TEXT_WIDTH));
			}
		}
		finish(card);
	}

	private void skills(PanelSnapshot snap)
	{
		Map<String, Object> s = snap.settings;
		JPanel card = section("Skills to train");
		check(card, s, "includeCombat", "Include combat skills", "Prayer and Slayer are always in.");
		JPanel grid = new JPanel(new GridLayout(0, 2, 2, 0));
		grid.setOpaque(false);
		grid.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		boolean any = false;
		for (Skill skill : Skills.TRAINABLE)
		{
			String key = RandomMaxingConfig.SKILL_KEY_PREFIX + skill.getName();
			boolean off = !on(s, "includeCombat") && Skills.COMBAT.contains(skill);
			JCheckBox c = UiKit.check(skill.getName(), !off && on(s, key));
			c.setFont(FontManager.getRunescapeSmallFont());
			c.setEnabled(!off);
			c.addActionListener(e -> actions.set(key, c.isSelected()));
			any |= c.isSelected();
			grid.add(c);
		}
		card.add(UiKit.fill(grid));
		if (!any)
		{
			card.add(UiKit.wrapped("Tick at least one skill.", FontManager.getRunescapeFont(), UiKit.GOLD, TEXT_WIDTH));
		}
		maxed(card, snap);
		finish(card);
	}

	/** Whether skills at 99 stay in. The clog paths have their own choice, since they can be finished without XP. */
	private void maxed(JPanel card, PanelSnapshot snap)
	{
		boolean clogs = clogPath(snap);
		String modeKey = clogs ? "clogMaxed" : "maxedSkills";
		String chosenKey = clogs ? "clogMaxedChosen" : "maxedChosen";
		Object mode = snap.settings.get(modeKey);
		card.add(UiKit.subHeader("Skills at 99"));
		JComboBox<MaxedSkills> c = new JComboBox<>(MaxedSkills.values());
		c.setSelectedItem(mode);
		c.setToolTipText(clogs ? "Keep giving clogs from skills you have at 99." : "Keep giving XP objectives for skills you have at 99, towards 200M.");
		UiKit.styleCombo(c);
		c.addActionListener(e -> actions.set(modeKey, c.getSelectedItem()));
		card.add(UiKit.fill(c));
		if (mode != MaxedSkills.CHOSEN)
		{
			return;
		}
		Set<Skill> nines = nines(snap);
		if (nines.isEmpty())
		{
			card.add(UiKit.wrapped(snap.loggedIn ? "You have no 99s yet." : "Log in to pick your 99s.", FontManager.getRunescapeFont(), UiKit.MUTED, TEXT_WIDTH));
			return;
		}
		Set<Skill> chosen = EnumSet.noneOf(Skill.class);
		Object saved = snap.settings.get(chosenKey);
		if (saved instanceof Set)
		{
			for (Object o : (Set<?>) saved)
			{
				chosen.add((Skill) o);
			}
		}
		JPanel grid = new JPanel(new GridLayout(0, 2, 2, 0));
		grid.setOpaque(false);
		grid.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
		for (Skill skill : nines)
		{
			JCheckBox box = UiKit.check(skill.getName(), chosen.contains(skill));
			box.setFont(FontManager.getRunescapeSmallFont());
			box.addActionListener(e ->
			{
				if (box.isSelected())
				{
					chosen.add(skill);
				}
				else
				{
					chosen.remove(skill);
				}
				actions.set(chosenKey, new SkillSet(chosen));
			});
			grid.add(box);
		}
		card.add(UiKit.fill(grid));
	}

	private static boolean clogPath(PanelSnapshot snap)
	{
		return snap.paths != null && com.randommaxing.pathway.PathwayId.isClogPath(snap.paths.activePathway);
	}

	private static Set<Skill> nines(PanelSnapshot snap)
	{
		Set<Skill> out = EnumSet.noneOf(Skill.class);
		for (Skill skill : Skills.TRAINABLE)
		{
			if (Skills.isMaxed(Skills.xp(snap.xp, skill)))
			{
				out.add(skill);
			}
		}
		return out;
	}

	// ------------------------------------------------------------ timers

	private JComponent timerRow(RunType t)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
		JPanel text = new JPanel(new GridLayout(2, 1));
		text.setOpaque(false);
		text.add(UiKit.label(crop(t), FontManager.getRunescapeFont(), Color.WHITE));
		JLabel status = UiKit.label(" ", FontManager.getRunescapeSmallFont(), UiKit.MUTED);
		timerLabels.put(t, status);
		text.add(status);
		row.add(text, BorderLayout.CENTER);

		JPopupMenu menu = new JPopupMenu();
		item(menu, "Ready now", () -> actions.readyIn(t, 0));
		item(menu, "I just did it", () -> actions.justDone(t));
		item(menu, "Set time left…", () -> askTime(t));
		item(menu, "Clear timer", () -> actions.clearTimer(t));
		JButton edit = UiKit.smallButton("Edit ▾");
		edit.addActionListener(e -> menu.show(edit, 0, edit.getHeight()));
		JPanel east = new JPanel(new java.awt.GridBagLayout());
		east.setOpaque(false);
		east.add(edit);
		row.add(east, BorderLayout.EAST);
		return UiKit.fill(row);
	}

	private static void item(JPopupMenu menu, String name, Runnable r)
	{
		JMenuItem i = new JMenuItem(name);
		i.addActionListener(e -> r.run());
		menu.add(i);
	}

	private void askTime(RunType t)
	{
		String message = "Time until your " + crop(t).toLowerCase() + " are ready (for example 45 or 1h 20m):";
		while (true)
		{
			String typed = JOptionPane.showInputDialog(this, message, "Random Maxing", JOptionPane.QUESTION_MESSAGE);
			if (typed == null)
			{
				return;
			}
			int minutes = parseMinutes(typed);
			if (minutes >= 0)
			{
				actions.readyIn(t, minutes);
				return;
			}
			message = "Type minutes (45) or hours and minutes (1h 20m), up to 48 hours:";
		}
	}

	private static final Pattern TIME = Pattern.compile("(?:(\\d{1,4})\\s*h)?\\s*(?:(\\d{1,4})\\s*m?)?", Pattern.CASE_INSENSITIVE);

	/** "45", "45m", "2h" or "1h 20m" in minutes; -1 if it isn't a time up to 48 hours. */
	static int parseMinutes(String typed)
	{
		Matcher m = TIME.matcher(typed.trim());
		if (!m.matches() || (m.group(1) == null && m.group(2) == null))
		{
			return -1;
		}
		int total = (m.group(1) == null ? 0 : Integer.parseInt(m.group(1)) * 60) + (m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
		return total <= TimedActivities.MAX_MINUTES ? total : -1;
	}

	private void updateTimers(PanelSnapshot snap)
	{
		if (snap.bonus == null || snap.bonus.state == null)
		{
			return;
		}
		BonusState st = snap.bonus.state;
		long now = snap.bonus.now;
		timerLabels.forEach((t, l) ->
		{
			Long ready = st.getReadyAt().get(t.name());
			Long snoozed = st.getSnoozedUntil().get(t.name());
			boolean done = ready != null && ready <= now;
			l.setText(ready == null ? "Starts when you plant" : !done ? "Ready in " + UiKit.duration(ready - now)
				: snoozed != null && snoozed > now ? "Snoozed " + UiKit.duration(snoozed - now) : "Ready");
			l.setForeground(done ? UiKit.GOLD : UiKit.MUTED);
		});
	}

	private static String crop(RunType t)
	{
		switch (t)
		{
			case HERB:
				return "Herbs";
			case TREE:
				return "Trees";
			case FRUIT_TREE:
				return "Fruit trees";
			case HESPORI:
				return "Hespori";
			case BIRDHOUSE:
			default:
				return "Birdhouses";
		}
	}

	private static String patchKey(RunType t)
	{
		switch (t)
		{
			case HERB:
				return "bonusHerbPatches";
			case TREE:
				return "bonusTreePatches";
			case FRUIT_TREE:
				return "bonusFruitTreePatches";
			default:
				return "bonusBirdhouses";
		}
	}

	// ------------------------------------------------------------ helpers

	private JPanel section(String title)
	{
		add(UiKit.sectionHeader(title));
		JPanel card = UiKit.card();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		return card;
	}

	private void finish(JPanel card)
	{
		UiKit.stretch(card);
		add(card);
	}

	private void check(JPanel card, Map<String, Object> s, String key, String label, String tooltip)
	{
		JCheckBox c = UiKit.check(UiKit.wrap(label, TEXT_WIDTH - 24), on(s, key));
		c.setToolTipText(tooltip);
		c.addActionListener(e -> actions.set(key, c.isSelected()));
		card.add(UiKit.fill(c));
	}

	private <E> void pick(JPanel card, Map<String, Object> s, String key, String label, E[] values)
	{
		JComboBox<E> c = new JComboBox<>(values);
		c.setSelectedItem(s.get(key));
		UiKit.styleCombo(c);
		c.addActionListener(e -> actions.set(key, c.getSelectedItem()));
		choice(card, label, c);
	}

	private static void choice(JPanel card, String label, JComboBox<?> c)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(3, 0, 0, 0));
		JLabel l = UiKit.label(UiKit.wrap(label, 54), FontManager.getRunescapeSmallFont(), UiKit.TEXT);
		l.setToolTipText(c.getToolTipText());
		row.add(l, BorderLayout.CENTER);
		c.setPreferredSize(new java.awt.Dimension(118, c.getPreferredSize().height));
		row.add(c, BorderLayout.EAST);
		card.add(UiKit.fill(row));
	}

	private static boolean on(Map<String, Object> s, String key)
	{
		return Boolean.TRUE.equals(s.get(key));
	}

	private static int number(Map<String, Object> s, String key)
	{
		Object v = s.get(key);
		return v instanceof Integer ? (Integer) v : 0;
	}

	private void reset()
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
	}
}
