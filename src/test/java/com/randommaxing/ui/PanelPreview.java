package com.randommaxing.ui;

import com.google.gson.Gson;
import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.ObjectiveGenerator;
import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.RandomizationMode;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ObjectiveTask;
import com.randommaxing.model.ObjectiveType;
import com.randommaxing.model.ProgressionState;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

/**
 * Dev tool, not part of the plugin: renders the panel views with sample data to PNG files so the
 * layout can be checked without logging in. Usage: PanelPreview <outputDir>
 */
public class PanelPreview
{
	public static void main(String[] args) throws Exception
	{
		File out = new File(args.length > 0 ? args[0] : "build/preview");
		out.mkdirs();
		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				render(out);
			}
			catch (Exception e)
			{
				throw new RuntimeException(e);
			}
		});
		System.exit(0);
	}

	private static void render(File out) throws Exception
	{
		SkillIconManager iconManager = new SkillIconManager();
		SkillIcons icons = new SkillIcons(iconManager);
		Random rng = new Random(7);

		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			xp.put(s, Skills.xpForLevel(45 + rng.nextInt(50)));
		}
		xp.put(Skill.ATTACK, Skills.MAX_XP);
		xp.put(Skill.STRENGTH, Skills.MAX_XP + 2_000_000);
		xp.put(Skill.SAILING, Skills.xpForLevel(12));

		ProgressionState st = new ProgressionState();
		st.setStartedAt(System.currentTimeMillis() - 86_400_000L * 12);
		GeneratorSettings gs = GeneratorSettings.allSkills();
		gs.mode = RandomizationMode.MIXED;
		ObjectiveGenerator gen = new ObjectiveGenerator(rng);
		for (int i = 0; i < 14; i++)
		{
			Objective o = gen.generate(gs, xp, st.getRecentSkills(), System.currentTimeMillis() - 3_600_000L * (20 - i));
			ProgressionService.assign(st, o);
			o.addStretch(600_000 + rng.nextInt(3_000_000), o.getProgressXp(xp));
			for (ObjectiveTask t : o.getTasks())
			{
				xp.put(t.getSkill(), Math.max(xp.get(t.getSkill()), t.getTargetXp()));
			}
			ProgressionService.complete(st, xp, System.currentTimeMillis() - 3_600_000L * (19 - i));
		}
		st.setRerolls(2);

		// Single-skill objective, ~38.6% done (the example from the brief).
		xp.put(Skill.AGILITY, 5_000_000 + 48_250);
		ObjectiveTask agility = new ObjectiveTask(Skill.AGILITY, 5_000_000, 5_125_000, 0);
		ProgressionService.assign(st, new Objective(ObjectiveType.XP_RANGE, "Gain 125,000 XP", Collections.singletonList(agility), 1, false, 0));
		st.getCurrent().addStretch(1_740_000, st.getCurrent().getProgressXp(xp));
		renderAll(icons, snapshot(st, xp, false), out, "single");

		// Multi-skill challenge.
		ProgressionState st2 = copy(st);
		ObjectiveTask a = new ObjectiveTask(Skill.MINING, xp.get(Skill.MINING), xp.get(Skill.MINING) + 25_000, 0);
		ObjectiveTask b = new ObjectiveTask(Skill.FISHING, xp.get(Skill.FISHING) - 25_000, xp.get(Skill.FISHING), 0);
		ObjectiveTask c = new ObjectiveTask(Skill.HERBLORE, xp.get(Skill.HERBLORE) - 9_000, xp.get(Skill.HERBLORE) + 16_000, 0);
		st2.setCurrent(new Objective(ObjectiveType.CHALLENGE, "Gain 25,000 XP in each of 3 skills", java.util.Arrays.asList(a, b, c), 3, false, 0));
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), snapshot(st2, xp, false), new File(out, "challenge-objective.png"));

		// Single-skill milestone challenge with a long title.
		ProgressionState stm = copy(st);
		ObjectiveTask rc = new ObjectiveTask(Skill.RUNECRAFT, xp.get(Skill.RUNECRAFT), 13_034_431, 99);
		stm.setCurrent(new Objective(ObjectiveType.CHALLENGE, "Milestone challenge: reach level 99", java.util.Collections.singletonList(rc), 1, false, 0));
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), snapshot(stm, xp, false), new File(out, "milestone-challenge.png"));

		// Manual mode waiting.
		ProgressionState st3 = copy(st);
		st3.setCurrent(null);
		st3.setAwaitingManual(true);
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), snapshot(st3, xp, false), new File(out, "manual-objective.png"));

		// Maxed.
		Map<Skill, Integer> maxed = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			maxed.put(s, Skills.MAX_XP);
		}
		ProgressionState st4 = copy(st3);
		st4.setAwaitingManual(false);
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), snapshot(st4, maxed, true), new File(out, "maxed-objective.png"));

		// Pathway objective (Harmonized duo) + Paths tab.
		ProgressionState st5 = copy(st);
		for (Skill sk : Skills.TRAINABLE)
		{
			st5.getBaselineXp().put(sk.name(), Skills.xpForLevel(30));
		}
		st5.setActivePathway("HARMONIZED");
		ObjectiveTask d1 = new ObjectiveTask(Skill.MINING, xp.get(Skill.MINING) - 40_000, xp.get(Skill.MINING) + 47_432, 0);
		ObjectiveTask d2 = new ObjectiveTask(Skill.SMITHING, xp.get(Skill.SMITHING), Skills.xpForLevel(Skills.level(xp.get(Skill.SMITHING)) + 2), Skills.level(xp.get(Skill.SMITHING)) + 2);
		Objective duo = new Objective(ObjectiveType.MULTI_SKILL, "Gain XP in 2 skills", java.util.Arrays.asList(d1, d2), 2, false, 0);
		duo.setPathway("HARMONIZED");
		duo.setDifficulty("Hard");
		duo.setTag("Linked to Mining");
		duo.addStretch(1_500_000, duo.getProgressXp(xp));
		st5.setCurrent(duo);
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), snapshot(st5, xp, false), new File(out, "pathway-objective.png"));
		PanelSnapshot hidSnap = snapshot(st5, xp, false);
		hidSnap.xpBoxHidden = true;
		hidSnap.bonusBoxHidden = true;
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), hidSnap, new File(out, "home-hidden-boxes.png"));
		PathwaysView pv = new PathwaysView((a2, b2) -> { });
		pv.update(withOptions(snapshot(st5, xp, false)));
		paintNatural(pv, new File(out, "paths-tab.png"));
		String was = st5.getActivePathway();
		st5.setActivePathway("SKILLING_CLOGS");
		PathwaysView pvc = new PathwaysView((a2, b2) -> { });
		pvc.update(withOptions(snapshot(st5, xp, false)));
		paintNatural(pvc, new File(out, "paths-tab-clog.png"));
		st5.setActivePathway("NEXT_LEVEL");
		PathwaysView pvn = new PathwaysView((a2, b2) -> { });
		pvn.update(withOptions(snapshot(st5, xp, false)));
		paintNatural(pvn, new File(out, "paths-tab-next.png"));
		st5.setActivePathway(null);
		for (com.randommaxing.engine.Difficulty d : new com.randommaxing.engine.Difficulty[]{
			com.randommaxing.engine.Difficulty.CUSTOM, com.randommaxing.engine.Difficulty.TABLE})
		{
			PanelSnapshot roll = withOptions(snapshot(st5, xp, false));
			roll.paths.options.put("difficulty", d);
			PathwaysView pvr = new PathwaysView((a2, b2) -> { });
			pvr.update(roll);
			paintNatural(pvr, new File(out, "paths-roll-" + d.name().toLowerCase() + ".png"));
		}
		XpTableEditor editor = new XpTableEditor("", t -> { }, () -> { });
		editor.load("1-50: 5-6");
		Dimension size = editor.getPreferredSize();
		editor.setSize(size);
		layout(editor);
		layout(editor);
		paint(editor, size.width, size.height, new File(out, "xp-table.png"));
		st5.setActivePathway(was);
		SetupWizard pw = new SetupWizard(new FirstRun(), xp, x -> { }, () -> { }, true);
		for (int i = 0; i < SetupWizard.PATH_STEPS.length; i++)
		{
			pw.show(i);
			pw.root.setSize(SetupWizard.W + 40, 2000);
			layout(pw.root);
			paint(pw.root, SetupWizard.W + 40, Math.max(420, pw.root.getPreferredSize().height), new File(out, "change-path" + (i + 1) + ".png"));
		}
		PanelSnapshot fr = snapshot(st5, xp, false);
		fr.firstRun = new FirstRun();
		fr.firstRun.timedEnabled = true;
		fr.firstRun.bonusKinds.add(com.randommaxing.bonus.BonusKind.HERB_RUN);
		fr.firstRun.bonusKinds.add(com.randommaxing.bonus.BonusKind.SKILL_BURST);
		fr.firstRun.collectionLog = true;
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), fr, new File(out, "first-run.png"));
		FirstRun wd = new FirstRun();
		wd.collectionLog = true;
		wd.timedEnabled = true;
		wd.challengesEnabled = true;
		wd.bonusKinds.add(com.randommaxing.bonus.BonusKind.HERB_RUN);
		SetupWizard wz = new SetupWizard(wd, xp, x -> { }, () -> { });
		for (int i = 0; i < SetupWizard.STEPS.length; i++)
		{
			wz.show(i);
			wz.root.setSize(SetupWizard.W + 40, 2000);
			layout(wz.root);
			paint(wz.root, SetupWizard.W + 40, Math.max(420, wz.root.getPreferredSize().height), new File(out, "setup-step" + (i + 1) + ".png"));
		}
		// Bonus card: a timed activity on show, a challenge waiting, and stats.
		com.randommaxing.bonus.BonusState bs = new com.randommaxing.bonus.BonusState();
		long bnow = 10_000_000_000L;
		com.randommaxing.bonus.BonusEngine.onPlant(bs, com.randommaxing.bonus.RunType.HERB, "Ranarr seed", bnow - 95 * 60_000L);
		com.randommaxing.bonus.BonusEngine.onPlant(bs, com.randommaxing.bonus.RunType.TREE, "Magic sapling", bnow - 60 * 60_000L);
		com.randommaxing.bonus.BonusSettings bset = new com.randommaxing.bonus.BonusSettings();
		bset.timed = true;
		bset.challenges = true;
		bs.getQueue().add(com.randommaxing.bonus.BonusObjective.quest(146, "Underground Pass", com.randommaxing.bonus.BonusTrigger.MIDWAY, bnow));
		com.randommaxing.bonus.BonusEngine.refresh(bset, bs, xp, bnow, 1, new java.util.HashSet<>());
		com.randommaxing.bonus.BonusEngine.onPlant(bs, com.randommaxing.bonus.RunType.HERB, "Ranarr seed", bnow);
		bs.setCompleted(6);
		bs.setSnoozed(2);
		bs.setIgnored(1);
		bs.getCompletedByKind().put("HERB_RUN", 4);
		bs.getCompletedByKind().put("QUEST", 2);
		bs.getSnoozedByKind().put("HERB_RUN", 2);
		bs.getIgnoredByKind().put("RAID", 1);
		com.randommaxing.engine.PointsEngine.earn(st5.getPoints(), 15, com.randommaxing.engine.PointsEngine.Source.BONUS,
			"Bonus: Herb + birdhouse run: plant 10 herb patches and set 4 birdhouses", bnow);
		com.randommaxing.engine.PointsEngine.earn(st5.getPoints(), 50, com.randommaxing.engine.PointsEngine.Source.STREAK, "Objective (streak 20)", bnow);
		PanelSnapshot bsnap = snapshot(st5, xp, false);
		bsnap.bonus = new BonusPanelData(true, bs, bnow, 15);
		BonusPanelData waiting = new BonusPanelData(true, new com.randommaxing.bonus.BonusState(), bnow, 15);
		waiting.settings = new com.randommaxing.bonus.BonusSettings();
		waiting.settings.timed = true;
		waiting.settings.kinds = java.util.EnumSet.of(com.randommaxing.bonus.BonusKind.HERB_RUN, com.randommaxing.bonus.BonusKind.BIRDHOUSE_RUN,
			com.randommaxing.bonus.BonusKind.FARM_AND_BIRDHOUSE);
		waiting.state.getReadyAt().put("HERB", bnow + 240_000);
		waiting.state.getReadyAt().put("BIRDHOUSE", bnow - 1000);
		waiting.state.getReadyAt().put("TREE", bnow + 5_760_000);
		BonusPanelData normal = bsnap.bonus;
		com.randommaxing.bonus.BonusState two = new com.randommaxing.bonus.BonusState();
		two.setCurrent(com.randommaxing.bonus.BonusObjective.farmAndBirdhouse(com.randommaxing.bonus.BonusTrigger.READY, 10, 4, bnow));
		two.getQueue().add(com.randommaxing.bonus.BonusObjective.run(com.randommaxing.bonus.BonusKind.TREE_RUN, com.randommaxing.bonus.BonusTrigger.READY, 6, bnow));
		bsnap.bonus = new BonusPanelData(true, two, bnow, 15);
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), bsnap, new File(out, "bonus-two.png"));
		com.randommaxing.bonus.BonusOverlay.View many = new com.randommaxing.bonus.BonusOverlay.View("Mining: Gain 145,619 XP", "116,112 / 145,619 XP (80%)", 0.8, null,
			"Timed activity", "Herb + birdhouse run: plant 10 herb patches and set 4 birdhouses", "0/10 herbs \u00b7 0/4 birdhouses", false);
		many.more = java.util.Collections.singletonList(new String[]{"Farming contract: harvest your ranarr", "In progress"});
		many.soon = "Ready soon: trees in 25m, Hespori in 50m";
		java.awt.image.BufferedImage manyImg = new java.awt.image.BufferedImage(220, 280, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D mg = manyImg.createGraphics();
		mg.setColor(new java.awt.Color(70, 90, 50));
		mg.fillRect(0, 0, 220, 280);
		mg.translate(10, 10);
		new com.randommaxing.bonus.BonusOverlay(() -> many).render(mg);
		mg.dispose();
		javax.imageio.ImageIO.write(manyImg, "png", new File(out, "bonus-box-many.png"));
		java.awt.image.BufferedImage alertImg = new java.awt.image.BufferedImage(420, 130, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D ag = alertImg.createGraphics();
		ag.setColor(new java.awt.Color(70, 90, 50));
		ag.fillRect(0, 0, 420, 130);
		for (int i = 0; i < 2; i++)
		{
			com.randommaxing.bonus.BonusOverlay.View av = new com.randommaxing.bonus.BonusOverlay.View("Fishing: Gain 71,012 XP", "32,964 / 71,012 XP (46%)", 0.46, null,
				null, null, null, true);
			av.alertsOn = i == 0;
			java.awt.Graphics2D one = (java.awt.Graphics2D) ag.create(10 + i * 205, 10, 200, 120);
			new com.randommaxing.bonus.BonusOverlay(() -> av).render(one);
			one.dispose();
		}
		ag.dispose();
		javax.imageio.ImageIO.write(alertImg, "png", new File(out, "box-alerts.png"));
		bsnap.bonus = waiting;
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), bsnap, new File(out, "bonus-waiting.png"));
		bsnap.bonus = normal;
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), bsnap, new File(out, "bonus-card.png"));
		StatsView bstats = new StatsView(icons);
		bsnap.harvest = com.randommaxing.harvest.HarvestSamples.log();
		bstats.update(bsnap);
		paintNatural(bstats, new File(out, "bonus-stats.png"));
		for (String k : new String[]{"bonusOverlay", "chatMessage", "notify", "autoNext", "showXpRate", "bonusTimedEnabled", "bonusHerbRuns",
			"bonusTreeRuns", "bonusBirdhouseRuns", "bonusRunsTogether", "bonusChallengesEnabled", "bonusQuests", "bonusSkillBursts", "bonusBetween"})
		{
			bsnap.settings.put(k, true);
		}
		bsnap.settings.put("bonusHerbPatches", 10);
		bsnap.settings.put("logMode", com.randommaxing.clog.LogMode.COMBINED);
		bsnap.settings.put("logCombinedChance", 25);
		bsnap.settings.put("bonusBox", com.randommaxing.bonus.BonusBoxMode.SEPARATE);
		bsnap.settings.put("glowColor", com.randommaxing.bonus.GlowColor.RED);
		bsnap.settings.put("glowStrength", com.randommaxing.bonus.GlowStrength.BRIGHT);
		bsnap.settings.put("bonusSoonMinutes", 60);
		bsnap.settings.put("alertsOn", true);
		bsnap.settings.put("alertActivities", "MINING,FISHING,WOODCUTTING");
		bsnap.settings.put("alertDelay", com.randommaxing.alerts.AlertDelay.S5);
		bsnap.settings.put("alertSound", true);
		bsnap.settings.put("alertSoundChoice", com.randommaxing.alerts.AlertSound.CHIME);
		bsnap.settings.put("alertVolume", com.randommaxing.alerts.AlertVolume.MEDIUM);
		bsnap.settings.put("alertFlash", true);
		bsnap.settings.put("alertFlashColor", com.randommaxing.bonus.GlowColor.GOLD);
		bsnap.settings.put("alertFlashLength", com.randommaxing.alerts.FlashLength.MEDIUM);
		bsnap.settings.put("alertFlashStrength", com.randommaxing.alerts.FlashStrength.SUBTLE);
		bsnap.settings.put("alertOnlyUnfocused", false);
		bsnap.settings.put("bonusGuildPatches", true);
		bsnap.settings.put("bonusGuildWithRuns", true);
		bsnap.settings.put("bonusFarmContracts", true);
		bsnap.settings.put("bonusGuildRegrow", java.util.EnumSet.of(com.randommaxing.bonus.GuildCrops.Patch.BUSH));
		bsnap.settings.put("bonusGuildPatchList", java.util.EnumSet.of(com.randommaxing.bonus.GuildCrops.Patch.BUSH, com.randommaxing.bonus.GuildCrops.Patch.CACTUS, com.randommaxing.bonus.GuildCrops.Patch.COMPOST));
		bsnap.settings.put("bonusGroupingMinutes", 30);
		bsnap.settings.put("bonusChallengeFrequency", 5);
		bsnap.settings.put("bonusBurstSize", 25);
		for (Skill s : Skills.TRAINABLE)
		{
			bsnap.settings.put("enable" + s.getName(), s != Skill.SAILING);
		}
		bsnap.settings.put("maxedSkills", com.randommaxing.MaxedSkills.CHOSEN);
		bsnap.settings.put("maxedChosen", EnumSet.of(Skill.ATTACK));
		for (String k : new String[]{"bankLoadouts", "loadoutMain", "loadoutBonus", "collectionLog", "logChat", "logNotify", "markUnsyncedPages"})
		{
			bsnap.settings.put(k, true);
		}
		com.randommaxing.loadout.Loadout herb = new com.randommaxing.loadout.Loadout("Herb run");
		herb.getLinks().add("BONUS:HERB_RUN");
		herb.put(952, "Spade", 1);
		herb.put(5343, "Seed dibber", 1);
		herb.put(5295, "Ranarr seed", 8);
		herb.put(21483, "Ultracompost", 8);
		com.randommaxing.loadout.Loadout fish = new com.randommaxing.loadout.Loadout("Fishing");
		bsnap.loadouts = java.util.Arrays.asList(herb, fish);
		LoadoutEditor le = new LoadoutEditor(herb, l -> { }, () -> { }, () -> { });
		Dimension leSize = le.getPreferredSize();
		le.setSize(leSize);
		layout(le);
		layout(le);
		paint(le, leSize.width, leSize.height, new File(out, "loadout-editor.png"));
		SettingsView settings = new SettingsView(() -> { });
		bsnap.fine = SettingsViewTest.fine(bsnap.settings);
		settings.update(bsnap);
		paintNatural(settings, new File(out, "settings-tab.png"));
		settings.openAdvanced();
		paintNatural(settings, new File(out, "settings-advanced.png"));
		wd.pathway = "SKILLING_CLOGS";
		wd.clogScope = com.randommaxing.clog.SkillClogScope.ONE_ACTIVITY;
		wz.show(3);
		wz.root.setSize(SetupWizard.W + 40, 2000);
		layout(wz.root);
		paint(wz.root, SetupWizard.W + 40, Math.max(420, wz.root.getPreferredSize().height), new File(out, "setup-step4-clog.png"));
		for (boolean ack : new boolean[]{false, true})
		{
			java.awt.image.BufferedImage icon = new java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D ig = icon.createGraphics();
			ig.setColor(new java.awt.Color(200, 160, 60));
			ig.fillOval(4, 4, 24, 24);
			ig.dispose();
			com.randommaxing.bonus.BonusOverlay ov = new com.randommaxing.bonus.BonusOverlay(() -> new com.randommaxing.bonus.BonusOverlay.View(
				"Obtain 1 of your 2 picked Agility clogs", "0 / 1", 0, java.util.Arrays.asList(icon, icon),
				"Timed activity", "Herb + birdhouse run: plant 6 herb patches and set 4 birdhouses", "2/6 herbs \u00b7 0/4 birdhouses", ack));
			com.randommaxing.bonus.BonusOverlay.View pv2 = new com.randommaxing.bonus.BonusOverlay.View("Mining: Gain 135,592 XP",
				"0 / 135,592 XP (0%)", 0, null, null, null, null, true);
			pv2.skillIcons = java.util.Collections.singletonList(icon);
			com.randommaxing.bonus.BonusOverlay ov2 = new com.randommaxing.bonus.BonusOverlay(() -> pv2);
			java.awt.image.BufferedImage img2 = new java.awt.image.BufferedImage(220, 80, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D og2 = img2.createGraphics();
			og2.setColor(new java.awt.Color(70, 90, 50));
			og2.fillRect(0, 0, 220, 80);
			og2.translate(10, 10);
			ov2.render(og2);
			og2.dispose();
			javax.imageio.ImageIO.write(img2, "png", new File(out, "box-skill.png"));
			java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(220, 220, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D og = img.createGraphics();
			og.setColor(new java.awt.Color(70, 90, 50));
			og.fillRect(0, 0, 220, 220);
			og.translate(10, 10);
			ov.render(og);
			og.dispose();
			javax.imageio.ImageIO.write(img, "png", new File(out, ack ? "bonus-box-ack.png" : "bonus-box.png"));
		}
		int gx = 0;
		java.awt.image.BufferedImage glows = new java.awt.image.BufferedImage(660, 110, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D gg = glows.createGraphics();
		gg.setColor(new java.awt.Color(70, 90, 50));
		gg.fillRect(0, 0, 660, 110);
		for (com.randommaxing.bonus.GlowStrength strength : com.randommaxing.bonus.GlowStrength.values())
		{
			com.randommaxing.bonus.BonusOverlay.View v = new com.randommaxing.bonus.BonusOverlay.View("Timed activity",
				"Herb + birdhouse run: plant 10 herb patches and set 4 birdhouses", "0/10 herbs", false);
			v.glowColor = com.randommaxing.bonus.GlowColor.RED;
			v.glowStrength = strength;
			// Draw near the top of the pulse.
			while (Math.sin(System.currentTimeMillis() / 300.0) < 0.9)
			{
				Thread.sleep(10);
			}
			java.awt.Graphics2D one = (java.awt.Graphics2D) gg.create();
			one.translate(15 + 220 * gx++, 10);
			new com.randommaxing.bonus.BonusOverlay(() -> v).render(one);
			one.dispose();
		}
		gg.dispose();
		javax.imageio.ImageIO.write(glows, "png", new File(out, "glow-red.png"));
		java.util.Map<com.randommaxing.bonus.GuildCrops.Patch, com.randommaxing.bonus.FarmContract.Seen> seen = new java.util.EnumMap<>(com.randommaxing.bonus.GuildCrops.Patch.class);
		int[][] guild = {{0, 33}, {1, 60}, {2, 3}, {3, 28}, {6, 14}};
		for (int[] g : guild)
		{
			seen.put(com.randommaxing.bonus.GuildCrops.Patch.values()[g[0]], new com.randommaxing.bonus.FarmContract.Seen(g[1], bnow));
		}
		com.randommaxing.bonus.BonusState cs = new com.randommaxing.bonus.BonusState();
		com.randommaxing.bonus.BonusSettings cset = new com.randommaxing.bonus.BonusSettings();
		cset.timed = true;
		com.randommaxing.bonus.FarmContract.update(cset, cs, com.randommaxing.bonus.FarmContract.status(46, false, true, seen, m -> 31, bnow), bnow, 1, new java.util.HashSet<>());
		com.randommaxing.bonus.BonusEngine.refresh(cset, cs, xp, bnow, 1, new java.util.HashSet<>());
		PanelSnapshot csnap = snapshot(st5, xp, false);
		csnap.bonus = new BonusPanelData(true, cs, bnow, 15);
		ObjectiveView cview = new ObjectiveView(icons, () -> { }, () -> { });
		cview.openGuildPatches();
		renderOne(cview, csnap, new File(out, "contract-card.png"));
		PanelSnapshot cd = snapshot(st5, xp, false);
		cd.state.setCurrent(null);
		cd.clogDone = new ClogDoneData(java.util.Arrays.asList("Agility", "Fishing"));
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), cd, new File(out, "clog-done.png"));
		javax.imageio.ImageIO.write(RandomMaxingPanel.createIcon(48), "png", new File(out, "icon.png"));
		javax.swing.JComboBox<?> combo = UiKit.pathwayCombo(null, id -> { });
		@SuppressWarnings({"unchecked", "rawtypes"})
		javax.swing.JList list = new javax.swing.JList(combo.getModel());
		list.setCellRenderer((javax.swing.ListCellRenderer) combo.getRenderer());
		list.setBackground(net.runelite.client.ui.ColorScheme.DARK_GRAY_COLOR);
		list.setForeground(java.awt.Color.WHITE);
		list.setSelectedIndex(1);
		paintNatural(list, new File(out, "pathway-menu.png"));
		StatsView sv5 = new StatsView(icons);
		st5.getPathwayCompleted().put("HARMONIZED", 4);
		st5.getPathwayXp().put("HARMONIZED", 512_000L);
		sv5.update(snapshot(st5, xp, false));
		paintNatural(sv5, new File(out, "pathway-stats.png"));

		// Collection Log tab with sample data.
		{
			java.util.List<com.randommaxing.clog.LogPage> pages = java.util.Arrays.asList(
				new com.randommaxing.clog.LogPage("Vorkath", com.randommaxing.clog.LogCategory.BOSSES, java.util.Arrays.asList(1, 2, 3)),
				new com.randommaxing.clog.LogPage("Wintertodt", com.randommaxing.clog.LogCategory.BOSSES, java.util.Arrays.asList(4, 5)),
				new com.randommaxing.clog.LogPage("Rooftop Agility", com.randommaxing.clog.LogCategory.OTHER, java.util.Arrays.asList(6, 7, 9, 10, 11, 12, 13)),
				new com.randommaxing.clog.LogPage("Skilling Pets", com.randommaxing.clog.LogCategory.OTHER, java.util.Arrays.asList(8)));
			java.util.Map<Integer, String> names = new java.util.HashMap<>();
			names.put(1, "Vorkath's head");
			names.put(2, "Draconic visage");
			names.put(3, "Vorki");
			names.put(4, "Phoenix");
			names.put(5, "Tome of fire");
			names.put(8, "Giant Squirrel");
			com.randommaxing.clog.LogStructure ls = new com.randommaxing.clog.LogStructure(pages, names);
			com.randommaxing.clog.LogState lst = new com.randommaxing.clog.LogState();
			com.randommaxing.clog.LogTracker.updateCounts(lst, new com.randommaxing.clog.LogCounts(612, 1742,
				new int[]{160, 30, 210, 90, 122}, new int[]{336, 88, 590, 278, 450}));
			com.randommaxing.clog.LogTracker.confirmNew(lst, ls, "Vorkath's head", System.currentTimeMillis());
			lst.setCurrent(new com.randommaxing.clog.LogObjective(com.randommaxing.clog.LogObjectiveType.NEW_MULTI,
				"Obtain 3 new Collection Log entries", null, null, 3, 611, 0));
			LogPanelData ld = new LogPanelData(true, com.randommaxing.clog.LogMode.SECONDARY, true, ls, lst,
				new com.randommaxing.clog.LogProgress(1, 3), false, 1, false);
			PanelSnapshot base = snapshot(st, xp, false);
			PanelSnapshot ls5 = new PanelSnapshot(base.xp, base.state, 0, base.enabledSkills, false, true, false, base.paths, true, ld);
			CollectionLogView lv = new CollectionLogView(LogActions.NONE, id -> null);
			lv.update(ls5);
			paintNatural(lv, new File(out, "log-tab.png"));
			lst.getSyncedPages().put("Rooftop Agility", 1L);
			lst.getObtained().put(6, 0L);
			lst.getObtained().put(7, 0L);
			PanelSnapshot home = new PanelSnapshot(base.xp, base.state, 0, base.enabledSkills, false, true, false, base.paths, true,
				new LogPanelData(true, com.randommaxing.clog.LogMode.INDEPENDENT, true, ls, lst, null, false, 1, false));
			renderOne(new ObjectiveView(icons, () -> { }, () -> { }), home, new File(out, "home-skill-clogs.png"));
			com.randommaxing.clog.LogObjective hunt = new com.randommaxing.clog.LogObjective(com.randommaxing.clog.LogObjectiveType.SKILL_CLOG,
				"Obtain any new Firemaking clog", null, null, 1, 0, 0);
			hunt.setItems(java.util.Arrays.asList(4, 5));
			hunt.setSkill("FIREMAKING");
			com.randommaxing.clog.LogEngine.toggleHunt(hunt, 5, ls, lst, "Firemaking");
			com.randommaxing.clog.LogObjective before = lst.getCurrent();
			lst.setCurrent(hunt);
			lst.setPrimary(true);
			renderOne(new ObjectiveView(icons, () -> { }, () -> { }), home, new File(out, "home-hunt.png"));
			lst.setCurrent(before);
			lst.setPrimary(false);
		}

		// Logged out, whole panel.
		RandomMaxingPanel panel = new RandomMaxingPanel(iconManager, () -> { }, () -> { }, () -> { }, (x1, x2) -> { });
		panel.update(PanelSnapshot.loggedOut());
		paint(panel, PluginPanel.PANEL_WIDTH + 20, 260, new File(out, "logged-out-panel.png"));

		// Whole panel with the single objective.
		RandomMaxingPanel panel2 = new RandomMaxingPanel(iconManager, () -> { }, () -> { }, () -> { }, (x1, x2) -> { });
		panel2.update(snapshot(st, xp, false));
		paint(panel2, PluginPanel.PANEL_WIDTH + 20, 820, new File(out, "full-panel.png"));
	}

	private static ProgressionState copy(ProgressionState st)
	{
		Gson g = new Gson();
		return g.fromJson(g.toJson(st), ProgressionState.class);
	}

	private static PanelSnapshot withOptions(PanelSnapshot snap)
	{
		snap.setupDraft = new FirstRun();
		java.util.Map<String, Object> o = snap.paths.options;
		o.put("mode", com.randommaxing.engine.RandomizationMode.XP_RANGE);
		o.put("difficulty", com.randommaxing.engine.Difficulty.CUSTOM);
		o.put("pathwayKind", com.randommaxing.pathway.ObjectiveKind.RANDOM_XP);
		o.put("pathwayDifficulty", com.randommaxing.pathway.PathwayDifficulty.CUSTOM);
		o.put("skillsPerAssignment", 1);
		o.put("multiSkillCount", 3);
		o.put("levelScaledXp", true);
		o.put("minXp", 50_000);
		o.put("maxXp", 250_000);
		o.put("minLevels", 1);
		o.put("maxLevels", 3);
		o.put("fixedIncrement", com.randommaxing.engine.FixedIncrement.XP_50K);
		o.put("fixedLevels", 1);
		o.put("xpTable", "");
		o.put("skillClogScope", com.randommaxing.clog.SkillClogScope.values()[0]);
		o.put("skillClogPets", false);
		o.put("skillClogRare", false);
		return snap;
	}

	private static PanelSnapshot snapshot(ProgressionState st, Map<Skill, Integer> xp, boolean maxed)
	{
		EnumSet<Skill> enabled = EnumSet.copyOf(Skills.TRAINABLE);
		enabled.remove(Skill.SAILING);
		com.randommaxing.pathway.PathwaySettings ps = com.randommaxing.pathway.PathwaySettings.defaults();
		ps.rules.enabledSkills = enabled;
		java.util.Map<com.randommaxing.pathway.PathwayId, java.util.List<String>> sums = new java.util.EnumMap<>(com.randommaxing.pathway.PathwayId.class);
		for (com.randommaxing.pathway.PathwayId id : com.randommaxing.pathway.PathwayId.values())
		{
			sums.put(id, com.randommaxing.pathway.PathwayInfo.settingsSummary(id, ps));
		}
		Map<Skill, Double> norm = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			norm.put(s, com.randommaxing.pathway.PathwayContext.normalized(Skills.xp(xp, s), st.getBaselineXp().getOrDefault(s.name(), 0)));
		}
		com.randommaxing.pathway.PathwayId active = com.randommaxing.pathway.PathwayId.fromId(st.getActivePathway());
		String status = active == null ? null : new com.randommaxing.pathway.PathwayEngine(new Random(1)).status(active, ps, xp, st, 0);
		PathPanelData paths = new PathPanelData(st.getActivePathway(), status, sums, norm);
		paths.setup = new PathSetup();
		paths.setup.maxed = com.randommaxing.MaxedSkills.CHOSEN;
		paths.setup.maxedChosen.add(Skill.FISHING);
		return new PanelSnapshot(xp, st, 0, enabled, false, true, maxed, paths, true);
	}

	private static void renderAll(SkillIcons icons, PanelSnapshot snap, File out, String name) throws Exception
	{
		renderOne(new ObjectiveView(icons, () -> { }, () -> { }), snap, new File(out, name + "-objective.png"));
		StatsView stv = new StatsView(icons);
		stv.update(snap);
		paintNatural(stv, new File(out, name + "-stats.png"));
	}

	private static void renderOne(ObjectiveView v, PanelSnapshot snap, File file) throws Exception
	{
		v.update(snap);
		paintNatural(v, file);
	}

	private static void paintNatural(JComponent c, File file) throws Exception
	{
		JPanel holder = new JPanel(new java.awt.BorderLayout());
		holder.setBackground(ColorScheme.DARK_GRAY_COLOR);
		holder.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));
		holder.add(c, java.awt.BorderLayout.NORTH);
		// The scroll bar takes some of the width in the client.
		int width = PluginPanel.PANEL_WIDTH + 20 - 9;
		holder.setSize(new Dimension(width, 2000));
		layout(holder);
		int h = c.getPreferredSize().height + 20;
		paint(holder, width, h, file);
	}

	private static void layout(java.awt.Component c)
	{
		c.doLayout();
		if (c instanceof java.awt.Container)
		{
			for (java.awt.Component child : ((java.awt.Container) c).getComponents())
			{
				layout(child);
			}
		}
	}

	private static void paint(JComponent c, int w, int h, File file) throws Exception
	{
		c.setSize(w, h);
		layout(c);
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		c.paint(g);
		g.dispose();
		ImageIO.write(img, "png", file);
	}
}
