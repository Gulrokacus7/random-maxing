package com.randommaxing;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.inject.Provides;
import com.randommaxing.clog.CompletedLogObjective;
import com.randommaxing.clog.LogCategory;
import com.randommaxing.clog.LogController;
import com.randommaxing.clog.LogEngine;
import com.randommaxing.clog.LogEntry;
import com.randommaxing.clog.LogMode;
import com.randommaxing.clog.LogObjective;
import com.randommaxing.clog.LogObjectiveType;
import com.randommaxing.clog.LogProgress;
import com.randommaxing.clog.LogSettings;
import com.randommaxing.clog.LogState;
import com.randommaxing.clog.LogTracker;
import com.randommaxing.engine.GeneratorSettings;
import com.randommaxing.engine.ObjectiveGenerator;
import com.randommaxing.engine.ProgressionService;
import com.randommaxing.engine.Skills;
import com.randommaxing.model.CompletedObjective;
import com.randommaxing.model.Objective;
import com.randommaxing.model.ProgressionState;
import com.randommaxing.pathway.BaselineMode;
import com.randommaxing.pathway.PathwayContext;
import com.randommaxing.pathway.PathwayEngine;
import com.randommaxing.pathway.PathwayId;
import com.randommaxing.pathway.PathwayInfo;
import com.randommaxing.pathway.PathwaySettings;
import com.randommaxing.pathway.SwitchMode;
import com.randommaxing.ui.LogActions;
import com.randommaxing.ui.LogPanelData;
import com.randommaxing.ui.PanelSnapshot;
import com.randommaxing.ui.PathPanelData;
import com.randommaxing.ui.RandomMaxingPanel;
import java.awt.image.BufferedImage;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Random;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.SoundEffectID;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.Text;

/**
 * Plugin lifecycle and glue. Game events update the XP cache; the engine (pure logic) decides
 * objectives; state is saved per RuneScape profile; the panel receives immutable snapshots.
 *
 * <p>All state is read and written on the client thread. Panel buttons hop to the client thread
 * through {@link ClientThread#invoke}.
 */
@Slf4j
@net.runelite.client.plugins.PluginDependency(net.runelite.client.plugins.banktags.BankTagsPlugin.class)
@PluginDescriptor(
	name = "Random Maxing",
	description = "Randomly assigns skills and XP objectives on the road to max",
	tags = {"random", "maxing", "skilling", "goals", "xp", "challenge"}
)
public class RandomMaxingPlugin extends Plugin
{
	static final String STATE_KEY = "progress";

	@Inject
	private Client client;

	@Inject
	private net.runelite.client.ui.overlay.tooltip.TooltipManager tooltipManager;

	@Inject
	private ClientThread clientThread;

	@Inject
	private RandomMaxingConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private SkillIconManager skillIconManager;

	@Inject
	private Notifier notifier;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private Gson gson;

	@Inject
	private ItemManager itemManager;

	@Inject
	private net.runelite.client.ui.overlay.OverlayManager overlayManager;

	@Inject
	private net.runelite.client.input.MouseManager mouseManager;

	@Inject
	private net.runelite.client.audio.AudioPlayer audioPlayer;

	@Inject
	private net.runelite.client.ui.ClientUI clientUi;

	@Inject
	private java.util.concurrent.ScheduledExecutorService executor;

	/** Activity alerts: what you're doing, and whether it just stopped. */
	private final com.randommaxing.alerts.ActivityMonitor activityMonitor = new com.randommaxing.alerts.ActivityMonitor();
	private final com.randommaxing.alerts.AlertDecider alertDecider = new com.randommaxing.alerts.AlertDecider();
	private com.randommaxing.alerts.ActivityFlashOverlay flashOverlay;
	private net.runelite.api.coords.WorldPoint lastAlertPos;

	/** The dice tab in the bank. */
	@Inject
	private com.randommaxing.loadout.BankLoadoutTab loadoutTab;
	private com.randommaxing.loadout.LoadoutController loadouts;
	private com.randommaxing.harvest.HarvestTracker harvest;

	private com.randommaxing.bonus.BonusOverlay bonusOverlay;
	/** The bonus on its own, when "Bonus in game" is "Its own box". */
	private com.randommaxing.bonus.BonusOverlay ownBonusOverlay;

	/** A click inside the bonus box acknowledges it (stops the glow); the click doesn't reach the game. */
	private final net.runelite.client.input.MouseListener bonusBoxClick = new net.runelite.client.input.MouseAdapter()
	{
		@Override
		public java.awt.event.MouseEvent mousePressed(java.awt.event.MouseEvent e)
		{
			com.randommaxing.bonus.BonusOverlay main = bonusOverlay;
			java.awt.Rectangle row = main == null ? null : main.pillArea();
			java.awt.Rectangle at = main == null ? null : main.getBounds();
			if (javax.swing.SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && row != null && at != null
				&& new java.awt.Rectangle(at.x + row.x, at.y + row.y, row.width, row.height).contains(e.getPoint()))
			{
				// The Activity alerts switch: only ever changed by this click (or the Settings tab).
				clientThread.invoke(() ->
				{
					configManager.setConfiguration(RandomMaxingConfig.GROUP, "alertsOn", !config.alertsOn());
					panelDirty = true;
				});
				e.consume();
				return e;
			}
			if (javax.swing.SwingUtilities.isLeftMouseButton(e) && !e.isAltDown())
			{
				com.randommaxing.bonus.BonusOverlay.IconHit hit = main == null ? null : main.iconAt(toAwt(e));
				if (hit == null && ownBonusOverlay != null)
				{
					hit = ownBonusOverlay.iconAt(toAwt(e));
				}
				if (hit != null)
				{
					quickAction(hit, e.getPoint());
					e.consume();
					return e;
				}
			}
			com.randommaxing.bonus.BonusOverlay box = glowingBox;
			if (javax.swing.SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && box != null
				&& box.getBounds() != null && box.getBounds().contains(e.getPoint()))
			{
				clientThread.invoke(RandomMaxingPlugin.this::acknowledgeBonus);
				e.consume();
			}
			return e;
		}
	};

	private com.randommaxing.clog.UnsyncedPagesOverlay unsyncedOverlay;

	/** Random Roll: the original generator, used unchanged. */
	private final ObjectiveGenerator generator = new ObjectiveGenerator(new SecureRandom());
	/** XP amounts for Random Roll's "By level" sizes. */
	private final com.randommaxing.engine.XpScaling rollSizes = new com.randommaxing.engine.XpScaling(new SecureRandom());
	/** Progression Pathways. */
	private final PathwayEngine pathwayEngine = new PathwayEngine(new SecureRandom());
	private final Map<Skill, Integer> xp = new EnumMap<>(Skill.class);

	private RandomMaxingPanel panel;
	private NavigationButton navButton;

	/** Loaded state for {@link #profileKey}; null while logged out. */
	private ProgressionState state;
	private String profileKey;
	/** Set on login; the next game tick snapshots XP and loads the profile. */
	private boolean loginPending;
	/** When the current stretch of logged-in objective time began (0 = not counting). */
	private long activeSince;
	private boolean panelDirty;
	private int tickCounter;
	private com.randommaxing.bonus.BonusController bonusCtl;
	private com.randommaxing.bonus.QuestReader questReader;
	/** A main objective was just finished: roll for a random challenge once the new one is assigned. */
	private boolean challengeRollPending;
	/** Check timed activities on the next tick (just logged in). */
	private boolean bonusRefreshNow;
	private final com.randommaxing.bonus.BonusEngine bonusEngine = new com.randommaxing.bonus.BonusEngine(new java.util.Random());

	/** Collection Log tracking (optional; its state is saved separately from skill progress). */
	private LogController logs;
	private final LogEngine logEngine = new LogEngine(new SecureRandom());
	/** Combined mode's skill-or-log roll; separate so Random Roll's generator is untouched. */
	private final Random logRng = new SecureRandom();
	private boolean logCountsDirty;
	/** New entries announced a tick later, once the game's counts include them. */
	private final List<LogEntry> pendingLogNews = new ArrayList<>();
	/** "Sync entire log" was pressed; waiting for the log's Search to draw every item. */
	private boolean fullSyncArmed;

	@Provides
	RandomMaxingConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(RandomMaxingConfig.class);
	}

	@Override
	protected void startUp()
	{
		logs = new LogController(client, configManager, gson, RandomMaxingConfig.GROUP);
		bonusCtl = new com.randommaxing.bonus.BonusController(client, configManager, gson, RandomMaxingConfig.GROUP);
		questReader = new com.randommaxing.bonus.QuestReader(client);
		loadouts = new com.randommaxing.loadout.LoadoutController(configManager, gson, RandomMaxingConfig.GROUP);
		harvest = new com.randommaxing.harvest.HarvestTracker(configManager, gson, RandomMaxingConfig.GROUP);
		migrateBonusSwitches();
		migrateRunsTogether();
		unsyncedOverlay = new com.randommaxing.clog.UnsyncedPagesOverlay(client, () -> logs.getStructure(), () -> logs.getState(),
			() -> config.collectionLog() && config.markUnsyncedPages());
		overlayManager.add(unsyncedOverlay);
		bonusOverlay = new com.randommaxing.bonus.BonusOverlay(this::bonusBoxView);
		overlayManager.add(bonusOverlay);
		ownBonusOverlay = new com.randommaxing.bonus.BonusOverlay(this::ownBonusBoxView, "RandomMaxingBonusBox",
			com.randommaxing.bonus.BonusOverlay.OWN_TARGET);
		overlayManager.add(ownBonusOverlay);
		for (com.randommaxing.bonus.BonusOverlay o : new com.randommaxing.bonus.BonusOverlay[]{bonusOverlay, ownBonusOverlay})
		{
			o.setMouse(() ->
			{
				net.runelite.api.Point m = client.getMouseCanvasPosition();
				return m == null || m.getX() < 0 ? null : new java.awt.Point(m.getX(), m.getY());
			});
			o.setTooltip(text -> tooltipManager.add(new net.runelite.client.ui.overlay.tooltip.Tooltip(text)));
		}
		flashOverlay = new com.randommaxing.alerts.ActivityFlashOverlay(client);
		overlayManager.add(flashOverlay);
		mouseManager.registerMouseListener(bonusBoxClick);
		LogActions logActions = new LogActions()
		{
			@Override
			public void newObjective()
			{
				requestLogNew();
			}

			@Override
			public void reroll()
			{
				requestLogReroll();
			}

			@Override
			public void reset()
			{
				requestLogReset();
			}

			@Override
			public void fullSync()
			{
				requestFullSync();
			}
		};
		panel = new RandomMaxingPanel(skillIconManager, this::requestNextObjective, this::requestReroll, this::requestReset,
			this::requestSwitch, logActions, itemManager::getImage);
		panel.setBonusAction(this::requestBonusAction);
		panel.setShowBox(bonus -> clientThread.invoke(() ->
		{
			(bonus ? bonusHidden : mainHidden).clear();
			panelDirty = true;
		}));
		panel.setHuntAction(this::requestHunt);
		panel.setOptionalAction(this::requestOptional);
		panel.setPatchCountAction(this::requestPatchCount);
		panel.setRunDoneAction(this::requestRunDone);
		panel.setStartRuns(this::requestStartRuns);
		panel.setSettingsActions(new com.randommaxing.ui.SettingsActions()
		{
			@Override
			public void set(String key, Object value)
			{
				applySetting(key, value);
			}

			@Override
			public void testAlertSound()
			{
				playAlertSound();
			}

			@Override
			public void testAlertFlash()
			{
				flashScreen();
			}

			@Override
			public void readyIn(com.randommaxing.bonus.RunType run, int minutes)
			{
				editTimer((st, now) -> com.randommaxing.bonus.BonusEngine.setReadyIn(st, run, minutes, now, bonusCtl.getSessionIgnored()));
			}

			@Override
			public void justDone(com.randommaxing.bonus.RunType run)
			{
				editTimer((st, now) -> com.randommaxing.bonus.BonusEngine.setJustDone(st, run, now, farmTickOffset(run),
					bonusCtl.getSessionIgnored()));
			}

			@Override
			public void clearTimer(com.randommaxing.bonus.RunType run)
			{
				editTimer((st, now) -> com.randommaxing.bonus.BonusEngine.clearTimer(st, run, now, bonusCtl.getSessionIgnored()));
			}

			@Override
			public void saveLoadout(com.randommaxing.loadout.Loadout edited)
			{
				editLoadouts(st -> st.replace(edited));
			}

			@Override
			public void deleteLoadout(String id)
			{
				editLoadouts(st -> st.delete(id));
			}
		});
		panel.setPathSetupHandler(this::applyPathSetup);
		panel.setPathOptionHandler(this::applyPathOption);
		panel.setFirstRunHandler(this::applyFirstRun);
		panel.setIncludeClogMaxed(this::includeClogMaxed);
		panel.setFullReset(this::requestFullReset);
		BufferedImage icon = RandomMaxingPanel.createNavIcon();
		navButton = NavigationButton.builder()
			.tooltip("Random Maxing")
			.icon(icon)
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);

		clientThread.invoke(() ->
		{
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				loginPending = true;
			}
			syncLoadoutTab();
			pushPanel();
		});
		log.debug("Random Maxing started");
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(unsyncedOverlay);
		overlayManager.remove(bonusOverlay);
		overlayManager.remove(ownBonusOverlay);
		overlayManager.remove(flashOverlay);
		activityMonitor.reset();
		clientThread.invoke(loadoutTab::stop);
		loadouts.unload();
		glowingBox = null;
		mouseManager.unregisterMouseListener(bonusBoxClick);
		flushActiveTime();
		save();
		logs.unload();
		bonusCtl.unload();
		harvest.unload();
		pendingLogNews.clear();
		fullSyncArmed = false;
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		panel = null;
		state = null;
		profileKey = null;
		xp.clear();
		loginPending = false;
		activeSince = 0;
		log.debug("Random Maxing stopped");
	}

	// ---------------------------------------------------------------- events

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		switch (event.getGameState())
		{
			case LOGGED_IN:
				loginPending = true;
				break;
			case HOPPING:
			case CONNECTION_LOST:
				activityMonitor.reset();
				lastAlertPos = null;
				flushActiveTime();
				activeSince = 0;
				save();
				logs.save();
				bonusCtl.save();
				loadouts.save();
				break;
			case LOGIN_SCREEN:
				activityMonitor.reset();
				lastAlertPos = null;
				mainHidden.login();
				bonusHidden.login();
				flushActiveTime();
				save();
				// Drop everything so a different account can log in cleanly.
				state = null;
				profileKey = null;
				xp.clear();
				activeSince = 0;
				loginPending = false;
				logs.unload();
				bonusCtl.unload();
				loadouts.unload();
				harvest.unload();
				pendingLogNews.clear();
				fullSyncArmed = false;
				pushPanel();
				break;
			default:
				break;
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		tickAlerts();
		mainHidden.moved(areaKey());
		bonusHidden.moved(areaKey());
		if (loginPending)
		{
			tryLoadProfile();
		}
		if (state != null && !loginPending)
		{
			logTick();
			bonusTick();
			panelDirty |= harvest.tick(System.currentTimeMillis());
			if (client.getTickCount() % 100 == 0)
			{
				// About once a minute, so closing the client doesn't lose the time on your objective.
				flushActiveTime();
				save();
			}
		}
		int hb = (xpBoxHidden() ? 1 : 0) | (bonusBoxHidden() ? 2 : 0);
		if (hb != lastHiddenBoxes)
		{
			lastHiddenBoxes = hb;
			panelDirty = true;
		}
		// Refresh every ~30s anyway so the time-on-objective display keeps moving.
		if (panelDirty || (state != null && ++tickCounter % 50 == 0))
		{
			pushPanel();
		}
	}

	@Subscribe
	public void onClientTick(net.runelite.api.events.ClientTick event)
	{
		loadoutTab.tick();
	}

	@Subscribe
	public void onScriptPostFired(net.runelite.api.events.ScriptPostFired event)
	{
		if (event.getScriptId() == net.runelite.api.ScriptID.BANKMAIN_FINISHBUILDING)
		{
			loadoutTab.onBankDrawn();
		}
	}

	/**
	 * Shift+right-click on a box: "Activity Alerts", "XP Tracker" and "Manage" (fixed entries), plus one entry
	 * per bonus objective on show, each a one-level submenu (see BoxMenu). Both boxes list all of them, so a
	 * hidden box can be shown again from the other one.
	 */
	@Subscribe
	public void onMenuOpened(net.runelite.api.events.MenuOpened e)
	{
		net.runelite.api.Menu menu = client.getMenu();
		List<com.randommaxing.bonus.BoxMenu.Group> groups = null;
		boolean objectivesAdded = false;
		java.util.Map<net.runelite.api.MenuEntry, Integer> fixed = new java.util.IdentityHashMap<>();
		java.util.Set<net.runelite.api.MenuEntry> objectives = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		for (net.runelite.api.MenuEntry m : menu.getMenuEntries())
		{
			if (m.getType() != net.runelite.api.MenuAction.RUNELITE_OVERLAY || m.getTarget() == null)
			{
				continue;
			}
			String target = Text.removeTags(m.getTarget());
			if (!com.randommaxing.bonus.BonusOverlay.OWN_TARGET.equals(target) && !com.randommaxing.bonus.BonusOverlay.TARGET.equals(target))
			{
				continue;
			}
			if (groups == null)
			{
				groups = com.randommaxing.bonus.BoxMenu.build(boxMenuInput());
			}
			com.randommaxing.bonus.BoxMenu.Group g = null;
			for (com.randommaxing.bonus.BoxMenu.Group x : groups)
			{
				if (x.box != com.randommaxing.bonus.BoxMenu.Box.OBJECTIVE && x.title.equals(m.getOption()))
				{
					g = x;
				}
			}
			if (g == null)
			{
				menu.removeMenuEntry(m);
				continue;
			}
			fillSubmenu(m, g, true);
			fixed.put(m, java.util.Arrays.asList(com.randommaxing.bonus.BoxMenu.FIXED).indexOf(g.title));
			if (!objectivesAdded)
			{
				// One entry per objective, added once even when two boxes are on screen.
				objectivesAdded = true;
				for (com.randommaxing.bonus.BoxMenu.Group x : groups)
				{
					if (x.box == com.randommaxing.bonus.BoxMenu.Box.OBJECTIVE)
					{
						net.runelite.api.MenuEntry entry = menu.createMenuEntry(-1)
							.setOption(x.title)
							.setTarget("")
							.setType(net.runelite.api.MenuAction.RUNELITE);
						fillSubmenu(entry, x, false);
						objectives.add(entry);
					}
				}
			}
		}
		if (fixed.isEmpty())
		{
			return;
		}
		// Ours go to the top, marked with a star: Activity Alerts, XP Tracker, Manage, then the objectives, then the
		// game's own entries. The top of the list is the end of the array. (Entries only exist while this menu is open,
		// so the game's left-click action isn't affected.)
		List<net.runelite.api.MenuEntry> rest = new ArrayList<>();
		List<net.runelite.api.MenuEntry> mine = new ArrayList<>();
		List<net.runelite.api.MenuEntry> top = new ArrayList<>();
		for (net.runelite.api.MenuEntry m : menu.getMenuEntries())
		{
			if (fixed.containsKey(m))
			{
				top.add(m);
			}
			else if (objectives.contains(m))
			{
				mine.add(m);
			}
			else
			{
				rest.add(m);
			}
		}
		top.sort((a, b) -> Integer.compare(fixed.get(b), fixed.get(a)));
		rest.addAll(mine);
		rest.addAll(top);
		menu.setMenuEntries(rest.toArray(new net.runelite.api.MenuEntry[0]));
	}

	private static java.awt.Point toAwt(java.awt.event.MouseEvent e)
	{
		return e.getPoint();
	}

	/** A click on one of the hover icons: clock = snooze an hour, check = complete, "..." = every action in a popup. */
	private void quickAction(com.randommaxing.bonus.BonusOverlay.IconHit hit, java.awt.Point at)
	{
		clientThread.invoke(() ->
		{
			switch (hit.quick)
			{
				case SNOOZE:
					requestBonusAction(com.randommaxing.bonus.BonusAction.SNOOZE_HOUR, hit.id);
					break;
				case COMPLETE:
					for (com.randommaxing.bonus.BonusObjective b : shownBonuses())
					{
						if (hit.id.equals(b.getId()))
						{
							for (com.randommaxing.bonus.RunType part : new ArrayList<>(b.runs()))
							{
								requestRunDone(b.getId(), part);
							}
						}
					}
					break;
				default:
					com.randommaxing.bonus.BoxMenu.Group g = null;
					for (com.randommaxing.bonus.BoxMenu.Group x : com.randommaxing.bonus.BoxMenu.build(boxMenuInput()))
					{
						if (x.box == com.randommaxing.bonus.BoxMenu.Box.OBJECTIVE && !x.items.isEmpty() && hit.id.equals(x.items.get(0).bonusId))
						{
							g = x;
						}
					}
					if (g != null)
					{
						final com.randommaxing.bonus.BoxMenu.Group group = g;
						javax.swing.SwingUtilities.invokeLater(() ->
						{
							javax.swing.JPopupMenu popup = new javax.swing.JPopupMenu();
							for (com.randommaxing.bonus.BoxMenu.Item item : group.items)
							{
								javax.swing.JMenuItem mi = new javax.swing.JMenuItem(item.label);
								mi.addActionListener(ev -> clientThread.invoke(() -> boxMenuClick(group.box, item)));
								popup.add(mi);
							}
							popup.show(client.getCanvas(), at.x, at.y);
						});
					}
					break;
			}
		});
	}

	/** Tells the box which bonuses its hover icons act on, and which of them can be completed by hand. */
	private void quickIds(List<com.randommaxing.bonus.BonusObjective> open, com.randommaxing.bonus.BonusOverlay.View v)
	{
		List<String> ids = new ArrayList<>();
		java.util.Set<String> completable = new java.util.HashSet<>();
		for (com.randommaxing.bonus.BonusObjective b : open)
		{
			ids.add(b.getId());
			if (!b.runs().isEmpty() && !b.isLearning())
			{
				completable.add(b.getId());
			}
		}
		v.ids = ids;
		v.completable = completable;
	}

	private void fillSubmenu(net.runelite.api.MenuEntry entry, com.randommaxing.bonus.BoxMenu.Group g, boolean star)
	{
		if (star)
		{
			entry.setOption(net.runelite.client.util.ColorUtil.wrapWithColorTag("* ", java.awt.Color.YELLOW) + g.title);
		}
		entry.setTarget(g.state == null ? "" : net.runelite.client.util.ColorUtil.wrapWithColorTag("(" + g.state + ")",
			net.runelite.client.ui.JagexColors.MENU_TARGET));
		net.runelite.api.Menu sub = entry.createSubMenu();
		// Menus list their last entry first, so add bottom-up. One level only: the game asserts (and the
		// client crashes) when it draws a submenu inside a submenu, so never call createSubMenu on these.
		for (int i = g.items.size() - 1; i >= 0; i--)
		{
			com.randommaxing.bonus.BoxMenu.Item item = g.items.get(i);
			subEntry(sub, item.label, () -> boxMenuClick(g.box, item));
		}
	}

	/** What the box menu needs to know: which boxes exist, how they're hidden, the open bonuses and snoozes. */
	private com.randommaxing.bonus.BoxMenu.Input boxMenuInput()
	{
		long now = System.currentTimeMillis();
		com.randommaxing.bonus.BoxMenu.Input in = new com.randommaxing.bonus.BoxMenu.Input();
		in.xp = config.bonusOverlay() ? mainHidden.state(now) : com.randommaxing.bonus.BoxMenu.BoxState.off();
		in.bonus = bonusBoxExists() ? bonusHidden.state(now) : com.randommaxing.bonus.BoxMenu.BoxState.off();
		in.bonusesOn = bonusActive();
		for (com.randommaxing.bonus.BonusObjective b : shownBonuses())
		{
			boolean timed = b.getCategory() == com.randommaxing.bonus.BonusCategory.TIMED;
			boolean farmContract = b.getKind() == com.randommaxing.bonus.BonusKind.FARM_CONTRACT || b.getKind() == com.randommaxing.bonus.BonusKind.GUILD_PATCHES;
			in.open.add(new com.randommaxing.bonus.BoxMenu.OpenBonus(b.getId(), shortName(b), timed, timed && !farmContract,
				!b.runs().isEmpty() && !b.isLearning()));
		}
		in.snoozed = in.bonusesOn ? com.randommaxing.bonus.BonusEngine.activeSnoozes(bonusCtl.getState(), now) : 0;
		return in;
	}

	/** The bonus part has somewhere to show: its own box, or a section of the progress box. */
	private boolean bonusBoxExists()
	{
		com.randommaxing.bonus.BonusBoxMode mode = config.bonusBox();
		return mode == com.randommaxing.bonus.BonusBoxMode.SEPARATE
			|| (mode == com.randommaxing.bonus.BonusBoxMode.TOGETHER && config.bonusOverlay());
	}

	/** A choice from the box menu (on the client thread). */
	private void boxMenuClick(com.randommaxing.bonus.BoxMenu.Box box, com.randommaxing.bonus.BoxMenu.Item item)
	{
		List<Hidden> targets = box == com.randommaxing.bonus.BoxMenu.Box.XP ? java.util.Collections.singletonList(mainHidden)
			: box == com.randommaxing.bonus.BoxMenu.Box.BOTH ? java.util.Arrays.asList(mainHidden, bonusHidden)
			: java.util.Collections.singletonList(bonusHidden);
		switch (item.act)
		{
			case SHOW:
				targets.forEach(Hidden::clear);
				break;
			case HIDE_FOR:
				targets.forEach(h ->
				{
					h.clear();
					h.until = System.currentTimeMillis() + com.randommaxing.bonus.BoxMenu.HIDE_MINUTES * 60_000L;
				});
				break;
			case HIDE_AREA:
				String here = areaKey();
				targets.forEach(h ->
				{
					h.clear();
					h.area = here;
				});
				break;
			case HIDE:
				targets.forEach(h ->
				{
					h.clear();
					h.manual = true;
				});
				break;
			case SNOOZE_HOUR:
				requestBonusAction(com.randommaxing.bonus.BonusAction.SNOOZE_HOUR, item.bonusId);
				break;
			case SKIP:
				requestBonusAction(com.randommaxing.bonus.BonusAction.SNOOZE, item.bonusId);
				break;
			case DISMISS_TASK:
				requestBonusAction(com.randommaxing.bonus.BonusAction.IGNORE_FOR_OBJECTIVE, item.bonusId);
				break;
			case DISMISS_SESSION:
				requestBonusAction(com.randommaxing.bonus.BonusAction.IGNORE_FOR_SESSION, item.bonusId);
				break;
			case DISABLE:
				requestDisable(item.bonusId);
				break;
			case COMPLETE:
				for (com.randommaxing.bonus.BonusObjective b : shownBonuses())
				{
					if (item.bonusId != null && item.bonusId.equals(b.getId()))
					{
						for (com.randommaxing.bonus.RunType part : new ArrayList<>(b.runs()))
						{
							requestRunDone(b.getId(), part);
						}
					}
				}
				break;
			case UNSNOOZE_ALL:
				if (bonusActive())
				{
					com.randommaxing.bonus.BonusEngine.unsnoozeAll(bonusCtl.getState(), System.currentTimeMillis());
					bonusCtl.save();
					refreshBonus();
				}
				break;
			case OPEN_SETTINGS:
				javax.swing.SwingUtilities.invokeLater(() ->
				{
					if (navButton != null && panel != null)
					{
						panel.showSettings();
						clientToolbar.openPanel(navButton);
					}
				});
				break;
			default:
				break;
		}
		panelDirty = true;
	}

	/**
	 * "Disable permanently": asks first, then dismisses the objective for this login and switches its kind off in
	 * Settings (Bonus objectives), where one tick turns it back on. A herb + birdhouse run switches both off.
	 */
	private void requestDisable(String id)
	{
		com.randommaxing.bonus.BonusObjective found = null;
		for (com.randommaxing.bonus.BonusObjective b : shownBonuses())
		{
			if (id != null && id.equals(b.getId()))
			{
				found = b;
			}
		}
		if (found == null)
		{
			return;
		}
		final String name = shortName(found);
		javax.swing.SwingUtilities.invokeLater(() ->
		{
			boolean yes = javax.swing.JOptionPane.showConfirmDialog(null,
				"Stop " + name + " from coming up as a bonus objective?\n\nYou can turn it back on any time in the Settings tab, under Bonus objectives.",
				"Random Maxing", javax.swing.JOptionPane.YES_NO_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE) == javax.swing.JOptionPane.YES_OPTION;
			if (yes)
			{
				requestBonusAction(com.randommaxing.bonus.BonusAction.DISABLE, id);
			}
		});
	}

	/** Dismisses the objective for this login and switches its kind off in Settings (a herb + birdhouse run: both). */
	private void disableObjective(String id)
	{
		com.randommaxing.bonus.BonusObjective found = null;
		for (com.randommaxing.bonus.BonusObjective b : shownBonuses())
		{
			if (id.equals(b.getId()))
			{
				found = b;
			}
		}
		if (found == null)
		{
			return;
		}
		com.randommaxing.bonus.BonusKind kind = found.getKind();
		String name = shortName(found);
		com.randommaxing.bonus.BonusEngine.act(com.randommaxing.bonus.BonusAction.DISABLE, id, bonusCtl.getState(), System.currentTimeMillis(),
			mainKey(), bonusCtl.getSessionIgnored());
		List<com.randommaxing.bonus.BonusKind> kinds = kind == com.randommaxing.bonus.BonusKind.FARM_AND_BIRDHOUSE
			? java.util.Arrays.asList(com.randommaxing.bonus.BonusKind.HERB_RUN, com.randommaxing.bonus.BonusKind.BIRDHOUSE_RUN)
			: java.util.Collections.singletonList(kind);
		for (com.randommaxing.bonus.BonusKind k : kinds)
		{
			configManager.setConfiguration(RandomMaxingConfig.GROUP, k.getConfigKey(), false);
		}
		bonusCtl.save();
		chat(name + " turned off. Turn it back on in the Settings tab, under Bonus objectives.");
		refreshBonus();
		pushPanel();
	}

	private static void subEntry(net.runelite.api.Menu sub, String option, Runnable click)
	{
		sub.createMenuEntry(-1)
			.setOption(option)
			.setType(net.runelite.api.MenuAction.RUNELITE)
			.onClick(x -> click.run());
	}

	/** "Herb + birdhouse run: plant 10 herb patches..." -> "Herb + birdhouse run". */
	private static String shortName(com.randommaxing.bonus.BonusObjective b)
	{
		String t = b.getTitle() == null ? b.getKind().getLabel() : b.getTitle();
		int colon = t.indexOf(':');
		return colon > 0 ? t.substring(0, colon) : t;
	}

	/** Before Bank Tags, which stops every drag out of a view like ours. */
	@Subscribe(priority = 1)
	public void onWidgetDrag(net.runelite.api.events.WidgetDrag event)
	{
		loadoutTab.onDrag();
	}

	@Subscribe
	public void onMenuEntryAdded(net.runelite.api.events.MenuEntryAdded event)
	{
		loadoutTab.onMenu(event);
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Skill skill = event.getSkill();
		if ("OVERALL".equals(skill.name()))
		{
			return;
		}
		Integer before = xp.put(skill, event.getXp());
		if (before != null && event.getXp() > before)
		{
			activityMonitor.xpGained(skill, client.getTickCount());
		}
		if (skill == Skill.FARMING && before != null && event.getXp() > before)
		{
			harvest.onFarmingXp(event.getXp() - before);
		}
		if (skill == Skill.FARMING && before != null && event.getXp() > before && bonusActive())
		{
			for (com.randommaxing.bonus.RunType.Planting p : bonusCtl.onFarmingXp(client.getTickCount()))
			{
				onBonusPlant(p);
			}
		}
		if (state != null && !loginPending)
		{
			evaluate();
			if (logActive() && logs.getState() != null && backupReached(logs.getState().getCurrent()))
			{
				evaluateLog();
				logs.save();
			}
			panelDirty = true;
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarbitId() == net.runelite.api.gameval.VarbitID.FARMGUILD_CONTRACT_TYPE || event.getVarbitId() == net.runelite.api.gameval.VarbitID.FARMGUILD_CONTRACT_COMPLETE)
		{
			contractDirty = true;
		}
		if (bonusActive() && com.randommaxing.bonus.BonusController.isBirdhouseVarp(event.getVarpId())
			&& bonusCtl.onBirdhouseVarp(event.getVarpId(), client.getVarpValue(event.getVarpId())))
		{
			onBonusPlant(new com.randommaxing.bonus.RunType.Planting(com.randommaxing.bonus.RunType.BIRDHOUSE, null));
		}
		if (LogController.isCountVarp(event.getVarpId()) || com.randommaxing.clog.PageFlags.isFlag(event.getVarbitId()))
		{
			logCountsDirty = true;
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() == ChatMessageType.GAMEMESSAGE || event.getType() == ChatMessageType.SPAM)
		{
			harvest.onChat(Text.removeTags(event.getMessage()), System.currentTimeMillis());
		}
		if (bonusActive() && (event.getType() == ChatMessageType.GAMEMESSAGE || event.getType() == ChatMessageType.SPAM))
		{
			com.randommaxing.bonus.RunType.Planting p = bonusCtl.onChat(Text.removeTags(event.getMessage()), client.getTickCount());
			if (p != null)
			{
				onBonusPlant(p);
			}
			if (com.randommaxing.bonus.BonusEngine.onGameMessage(bonusCtl.getState(), Text.removeTags(event.getMessage())))
			{
				checkBonusComplete();
				bonusCtl.save();
				panelDirty = true;
			}
		}
		if (!logActive() || logs.getStructure() == null)
		{
			return;
		}
		if (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM)
		{
			return;
		}
		String name = LogTracker.nameFromChat(Text.removeTags(event.getMessage()));
		if (name != null)
		{
			onLogItemAnnounced(name);
		}
	}

	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (!logActive() || logs.getStructure() == null || event.getScriptEvent() == null)
		{
			return;
		}
		if (event.getScriptId() == LogController.SCRIPT_DRAW_ITEM)
		{
			Object[] args = event.getScriptEvent().getArguments();
			if (args != null && args.length > 2 && args[1] instanceof Integer && args[2] instanceof Integer)
			{
				logs.bufferDrawnItem((Integer) args[1], (Integer) args[2]);
			}
		}
		else if (event.getScriptId() == LogController.SCRIPT_NOTIFICATION_START)
		{
			String name = LogTracker.nameFromPopup(client.getVarcStrValue(LogController.VARC_NOTIFICATION_TITLE),
				Text.removeTags(String.valueOf(client.getVarcStrValue(LogController.VARC_NOTIFICATION_MAIN))));
			if (name != null)
			{
				onLogItemAnnounced(name);
			}
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == net.runelite.api.gameval.InventoryID.BANK)
		{
			loadoutTab.onBankChanged();
		}
		if (event.getContainerId() == LogController.INVENTORY)
		{
			Map<Integer, Integer> items = new java.util.HashMap<>();
			for (net.runelite.api.Item i : event.getItemContainer().getItems())
			{
				items.merge(i.getId(), i.getQuantity(), Integer::sum);
			}
			harvest.onInventory(items);
		}
		if (event.getContainerId() == LogController.INVENTORY && bonusActive())
		{
			bonusCtl.onInventory(event.getItemContainer(), client.getTickCount());
		}
		if (event.getContainerId() != LogController.INVENTORY || !logActive() || logs.getStructure() == null)
		{
			return;
		}
		List<Integer> gains = logs.inventoryGains(event.getItemContainer());
		if (config.logTrackPickups() && !gains.isEmpty()
			&& !LogTracker.noteSeen(logs.getState(), logs.getStructure(), gains, System.currentTimeMillis()).isEmpty())
		{
			panelDirty = true;
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!RandomMaxingConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		if ("settingsNote".equals(event.getKey()))
		{
			if (event.getNewValue() != null && !RandomMaxingConfig.NOTE.equals(event.getNewValue()))
			{
				configManager.setConfiguration(RandomMaxingConfig.GROUP, "settingsNote", RandomMaxingConfig.NOTE);
			}
			return;
		}
		if ("openSettingsTab".equals(event.getKey()))
		{
			// A link, not a setting: every click opens the tab. A reset or first start has no old or no new value.
			if (event.getOldValue() != null && event.getNewValue() != null)
			{
				javax.swing.SwingUtilities.invokeLater(() ->
				{
					if (navButton != null)
					{
						panel.showSettings();
						clientToolbar.openPanel(navButton);
					}
				});
			}
			return;
		}
		clientThread.invoke(() ->
		{
			if (state != null && !loginPending)
			{
				// Switching auto-next on releases an objective held for manual mode.
				if (config.autoNext() && state.isAwaitingManual())
				{
					state.setAwaitingManual(false);
				}
				// A newly enabled skill may unblock an empty pool.
				ensureObjective();
				logCountsDirty = true;
				ensureLogObjective();
			}
			syncLoadoutTab();
			pushPanel();
		});
	}

	// ---------------------------------------------------------------- bank loadouts

	private final com.randommaxing.loadout.BankLoadoutTab.Host loadoutHost = new com.randommaxing.loadout.BankLoadoutTab.Host()
	{
		@Override
		public com.randommaxing.loadout.LoadoutState loadouts()
		{
			return loginPending ? null : loadouts.getState();
		}

		/** Only the open ones: waiting, snoozed, ignored and finished bonuses have no loadout here. */
		@Override
		public List<com.randommaxing.bonus.BonusObjective> bonuses()
		{
			return shownBonuses();
		}

		@Override
		public java.util.Collection<Skill> mainSkills()
		{
			Objective o = state == null ? null : state.getCurrent();
			return o == null ? java.util.Collections.emptySet()
				: o.getTasks().stream().map(com.randommaxing.model.ObjectiveTask::getSkill).collect(Collectors.toSet());
		}

		@Override
		public boolean showMain()
		{
			return config.loadoutMain();
		}

		@Override
		public boolean showBonus()
		{
			return config.loadoutBonus();
		}

		@Override
		public void changed()
		{
			loadouts.save();
			loadoutTab.refresh();
			panelDirty = true;
		}

		@Override
		public void chat(String message)
		{
			sendChat(message);
		}
	};

	/** Adds or removes the dice tab to match its setting. Client thread. */
	private void syncLoadoutTab()
	{
		if (config.bankLoadouts() == loadoutTab.isStarted())
		{
			return;
		}
		if (config.bankLoadouts())
		{
			loadoutTab.start(loadoutHost, RandomMaxingPanel.createIcon(32));
		}
		else
		{
			loadoutTab.stop();
		}
	}

	/** A change made in the side panel. */
	private void editLoadouts(java.util.function.Predicate<com.randommaxing.loadout.LoadoutState> change)
	{
		clientThread.invoke(() ->
		{
			if (loadoutHost.loadouts() != null && change.test(loadouts.getState()))
			{
				loadoutHost.changed();
				pushPanel();
			}
		});
	}

	// ---------------------------------------------------------------- profile + XP

	private void tryLoadProfile()
	{
		Map<Skill, Integer> snapshot = new EnumMap<>(Skill.class);
		long total = 0;
		for (Skill s : Skills.TRAINABLE)
		{
			int v = client.getSkillExperience(s);
			snapshot.put(s, v);
			total += v;
		}
		String key = configManager.getRSProfileKey();
		// Stats are not in yet (every account has Hitpoints XP), or the profile isn't known: retry next tick.
		if (total <= 0 || key == null)
		{
			return;
		}
		loginPending = false;
		xp.putAll(snapshot);

		if (state == null || !key.equals(profileKey))
		{
			profileKey = key;
			state = load();
			com.randommaxing.engine.PointsEngine.upgrade(state.getPoints());
			logs.load(key);
			bonusCtl.load(key);
			loadouts.load(key);
			harvest.load(key);
			bonusCtl.primeBirdhouses();
			challengeRollPending = false;
			bonusRefreshNow = true;
			pendingLogNews.clear();
		}
		logCountsDirty = true;
		migrateRetiredPathway();
		// Journey starting XP for normalized progress (existing saves get it the first time they load here).
		ProgressionService.ensureBaseline(state, xp);
		// LOGGED_IN also fires after every loading screen: keep an existing timer running.
		if (activeSince <= 0)
		{
			activeSince = System.currentTimeMillis();
			if (state.getCurrent() != null)
			{
				state.getCurrent().startStretch(state.getCurrent().getProgressXp(xp));
			}
		}
		// XP gained while the plugin was off still counts: objectives compare against stored start XP.
		evaluate();
		ensureObjective();
		pushPanel();
	}

	private ProgressionState load()
	{
		String json = configManager.getConfiguration(RandomMaxingConfig.GROUP, profileKey, STATE_KEY);
		if (json != null && !json.isEmpty())
		{
			try
			{
				ProgressionState loaded = gson.fromJson(json, ProgressionState.class);
				if (loaded != null)
				{
					return loaded;
				}
			}
			catch (JsonParseException e)
			{
				log.warn("Random Maxing: saved progress could not be read, starting fresh", e);
			}
		}
		ProgressionState fresh = new ProgressionState();
		fresh.setStartedAt(System.currentTimeMillis());
		return fresh;
	}

	private void save()
	{
		if (state == null || profileKey == null)
		{
			return;
		}
		// Write to the profile this state was loaded from, not whatever profile is active now:
		// during logout the active RS profile may already be cleared.
		configManager.setConfiguration(RandomMaxingConfig.GROUP, profileKey, STATE_KEY, gson.toJson(state));
	}

	private void flushActiveTime()
	{
		if (state == null || activeSince <= 0)
		{
			return;
		}
		long now = System.currentTimeMillis();
		if (state.getCurrent() != null)
		{
			state.getCurrent().addStretch(now - activeSince, state.getCurrent().getProgressXp(xp));
		}
		activeSince = now;
	}

	// ---------------------------------------------------------------- objective flow

	/** Completes the active objective if its XP has been reached. */
	private void evaluate()
	{
		Objective current = state.getCurrent();
		if (current != null && !current.isComplete(xp))
		{
			// Bonus objectives: a roll at the halfway point of each main objective.
			if (bonusActive() && current.getAssignedAt() != bonusCtl.getState().getMidwayFor()
				&& current.getProgressFraction(xp) >= 0.5)
			{
				bonusCtl.getState().setMidwayFor(current.getAssignedAt());
				rollChallenge(com.randommaxing.bonus.BonusTrigger.MIDWAY);
			}
			return;
		}
		if (current == null)
		{
			return;
		}
		// Challenge mode: the XP is done but its Collection Log part isn't yet.
		if (challengeHold(current))
		{
			panelDirty = true;
			return;
		}
		flushActiveTime();
		long now = System.currentTimeMillis();
		CompletedObjective done = ProgressionService.complete(state, xp, now);
		announceCompletion(current, done);
		int points = com.randommaxing.engine.PointsEngine.forObjective(state.getCurrentStreak());
		earnPoints(points, points > com.randommaxing.engine.PointsEngine.OBJECTIVE ? com.randommaxing.engine.PointsEngine.Source.STREAK : com.randommaxing.engine.PointsEngine.Source.OBJECTIVE,
			"Objective (streak " + state.getCurrentStreak() + ")");
		// Random challenges roll for the new objective, on the next tick once it has been assigned.
		challengeRollPending = bonusActive();
		// Pathway objectives let their pathway update its memory (rotation, marathon, chapters...).
		PathwayId from = PathwayId.fromId(current.getPathway());
		if (from != null)
		{
			String news = pathwayEngine.onCompleted(from, current, buildPathwaySettings(), xp, state, now);
			if (news != null && (from == PathwayId.BOSS || from == PathwayId.SEASONAL))
			{
				earnPoints(com.randommaxing.engine.PointsEngine.PATHWAY_MILESTONE, com.randommaxing.engine.PointsEngine.Source.MILESTONE,
					from == PathwayId.BOSS ? "Boss defeated" : "Seasonal chapter");
			}
			if (news != null)
			{
				chat(news);
				if (config.notifyOnComplete())
				{
					notifier.notify("Random Maxing: " + news);
				}
			}
		}

		if (ProgressionService.isFullyMaxed(xp))
		{
			announceMaxed();
		}
		if (journeyOver())
		{
			// Nothing left to assign.
		}
		else if (config.autoNext())
		{
			generateNext();
		}
		else
		{
			state.setAwaitingManual(true);
		}
		save();
		panelDirty = true;
	}

	/** Assigns an objective if there is none and none is being held for manual mode. */
	/**
	 * A skilling clog is the main objective only under CLog Based Skilling (or a Mix of All turn
	 * of it). Under any other mode a leftover one is dropped, so a normal objective takes its place;
	 * the skill's missing clogs still show below as optional information.
	 */
	private void dropStrayClogGoal()
	{
		if (!logActive())
		{
			return;
		}
		LogState ls = logs.getState();
		String active = state.getActivePathway();
		boolean clogMode = PathwayId.isClogPath(active) || PathwayId.MIX_ALL.name().equals(active);
		if (!clogMode && ls.isPrimary() && ls.getCurrent() != null && ls.getCurrent().getType() == LogObjectiveType.SKILL_CLOG)
		{
			ls.setCurrent(null);
			ls.setPrimary(false);
			logs.save();
			panelDirty = true;
		}
	}

	private void ensureObjective()
	{
		dropStrayClogGoal();
		if (state.getCurrent() != null || state.isAwaitingManual() || !config.skillObjectives())
		{
			return;
		}
		// Combined mode: the main objective is currently a Collection Log one.
		if (logActive() && logs.getState().isPrimary())
		{
			return;
		}
		if (ProgressionService.isFullyMaxed(xp))
		{
			announceMaxed();
		}
		if (journeyOver())
		{
			return;
		}
		generateNext();
		save();
	}

	private void generateNext()
	{
		// Combined mode: sometimes the next main objective is a Collection Log one instead.
		if (logActive() && config.logMode() == LogMode.COMBINED && logs.getStructure() != null
			&& logRng.nextInt(100) < config.logCombinedChance() && startPrimaryLogObjective())
		{
			return;
		}
		if (!config.skillObjectives())
		{
			return;
		}
		long now = System.currentTimeMillis();
		PathwayId pathway = PathwayId.fromId(state.getActivePathway());
		GeneratorSettings roll = buildSettings();
		Objective next = pathway == null
			? com.randommaxing.engine.RandomRollSizes.apply(generator.generate(roll, xp, state.getRecentSkills(), now), roll, rollSizes)
			: pathwayEngine.generate(pathway, buildPathwaySettings(), xp, state, now);
		// CLog Based Skilling (also when Mix of All hands it a turn): the goal is a clog, not XP.
		if (next != null && PathwayId.isClogPath(next.getPathway()) && startSkillClog(next))
		{
			return;
		}
		ProgressionService.assign(state, next);
		if (next != null)
		{
			activeSince = System.currentTimeMillis();
			chat("New objective: " + describe(next));
			if (logActive() && config.logMode() == LogMode.CHALLENGE)
			{
				linkLogPart(next);
			}
		}
	}

	private void requestNextObjective()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending)
			{
				return;
			}
			state.setAwaitingManual(false);
			if (state.getCurrent() == null)
			{
				generateNext();
				save();
			}
			pushPanel();
		});
	}

	private void requestReroll()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending || state.getCurrent() == null)
			{
				return;
			}
			skipCurrent();
			generateNext();
			save();
			pushPanel();
		});
	}

	// ---------------------------------------------------------------- points

	private void earnPoints(int amount, com.randommaxing.engine.PointsEngine.Source source, String reason)
	{
		if (state == null || amount <= 0)
		{
			return;
		}
		com.randommaxing.engine.PointsEngine.earn(state.getPoints(), amount, source, reason, System.currentTimeMillis());
		chat(String.format("+%d points (%s). Total: %,d.", amount, reason, state.getPoints().getEarned()));
		panelDirty = true;
	}

	/** Reroll/abandon: breaks the streak and lets a pathway apply its skip rules. */
	private void skipCurrent()
	{
		PathwayId from = PathwayId.fromId(state.getCurrent().getPathway());
		if (from != null)
		{
			pathwayEngine.onSkipped(from, buildPathwaySettings(), xp, state, System.currentTimeMillis());
		}
		ProgressionService.reroll(state);
	}

	/**
	 * Switches between Random Roll (null) and a pathway. History, statistics and every pathway's
	 * memory are kept; {@code mode} decides what happens to the active objective.
	 */
	/** Saves a pathway card's Setup choices into the plugin settings (they apply to every pathway). */
	private void applyPathSetup(com.randommaxing.ui.PathSetup s)
	{
		String g = RandomMaxingConfig.GROUP;
		configManager.setConfiguration(g, "includeCombat", s.includeCombat);
		for (Skill sk : Skills.TRAINABLE)
		{
			configManager.setConfiguration(g, RandomMaxingConfig.SKILL_KEY_PREFIX + sk.getName(), s.skills.contains(sk));
		}
		configManager.setConfiguration(g, "maxedSkills", s.maxed);
		configManager.setConfiguration(g, "maxedChosen", toOptions(s.maxedChosen));
		configManager.setConfiguration(g, "clogMaxed", s.clogMaxed);
		configManager.setConfiguration(g, "clogMaxedChosen", toOptions(s.clogChosen));
		clientThread.invoke(() ->
		{
			panelDirty = true;
		});
	}

	/**
	 * CLog Based Skilling with nothing left to assign: no objective, and every pickable skill has
	 * its required clogs. Null otherwise.
	 */
	private com.randommaxing.ui.ClogDoneData clogDone()
	{
		if (!PathwayId.isClogPath(state.getActivePathway()) || !logActive()
			|| state.getCurrent() != null || logs.getState().getCurrent() != null)
		{
			return null;
		}
		PathwaySettings p = buildPathwaySettings();
		if (!p.clogsAvailable)
		{
			return null;
		}
		List<String> maxedLeft = new ArrayList<>();
		for (Skill s : p.rules.enabledSkills)
		{
			if (p.missingClogs.getOrDefault(s, 0) <= 0)
			{
				continue;
			}
			boolean maxed = Skills.isMaxed(Skills.xp(xp, s));
			if (!maxed || p.clogMaxed.contains(s))
			{
				return null;
			}
			maxedLeft.add(s.getName());
		}
		return new com.randommaxing.ui.ClogDoneData(maxedLeft);
	}

	/** Completion card: let CLog Based Skilling pick 99s with missing clogs too. */
	private void includeClogMaxed()
	{
		configManager.setConfiguration(RandomMaxingConfig.GROUP, "clogMaxed", MaxedSkills.ALL);
		clientThread.invoke(() ->
		{
			if (state == null || loginPending)
			{
				return;
			}
			ensureObjective();
			pushPanel();
		});
	}

	/** First-run setup: saves the choices, then starts with the chosen pathway. */
	/** The settings the Paths tab may change (anything else is ignored). */
	private static final java.util.Set<String> PATH_OPTIONS = new java.util.HashSet<>(java.util.Arrays.asList(
		"levelScaledXp", "minXp", "maxXp", "minLevels", "maxLevels", "fixedIncrement", "fixedLevels", "xpTable",
		"mode", "difficulty", "pathwayKind", "pathwayDifficulty", "skillsPerAssignment", "multiSkillCount",
		"skillClogScope", "skillClogPets", "skillClogRare", "collectionLog", "logMode", "markUnsyncedPages"));

	private void applyPathOption(String key, Object value)
	{
		if (!PATH_OPTIONS.contains(key) || value == null)
		{
			return;
		}
		configManager.setConfiguration(RandomMaxingConfig.GROUP, key, value);
	}

	private List<com.randommaxing.ui.FineOption> fineOptions;

	/** Every option with a section, for the fine-tuning part of the Settings tab. */
	private List<com.randommaxing.ui.FineOption> fineOptions()
	{
		if (fineOptions == null)
		{
			fineOptions = new ArrayList<>();
			configManager.getConfigDescriptor(config).getItems().stream()
				.filter(d -> !d.getItem().section().isEmpty())
				.sorted(java.util.Comparator.comparingInt(d -> d.getItem().position()))
				.forEach(d -> fineOptions.add(new com.randommaxing.ui.FineOption(d.getItem().section(), d.key(),
					d.name() + (d.getUnits() != null && "%".equals(d.getUnits().value()) ? " (%)" : ""), d.getItem().description(),
					d.getRange() == null ? 0 : d.getRange().min(), d.getRange() == null ? Integer.MAX_VALUE : d.getRange().max())));
		}
		return fineOptions;
	}

	/** The values of the options under Advanced. */
	private void putFineSettings(Map<String, Object> m)
	{
		m.put("fixedIncrement", config.fixedIncrement());
		m.put("levelScaledXp", config.levelScaledXp());
		m.put("minXp", config.minXp());
		m.put("maxXp", config.maxXp());
		m.put("minLevels", config.minLevels());
		m.put("maxLevels", config.maxLevels());
		m.put("mixedXpWeight", config.mixedXpWeight());
		m.put("mixedLevelWeight", config.mixedLevelWeight());
		m.put("mixedMilestoneWeight", config.mixedMilestoneWeight());
		m.put("mixedChallengeWeight", config.mixedChallengeWeight());
		m.put("challenges", config.challenges());
		m.put("challengeChance", config.challengeChance());
		m.put("avoidConsecutive", config.avoidConsecutive());
		m.put("recentExclusion", config.recentExclusion());
		m.put("favorLowSkills", config.favorLowSkills());
		m.put("skillWeights", config.skillWeights());
		m.put("pathwayKind", config.pathwayKind());
		m.put("pathwayDifficulty", config.pathwayDifficulty());
		m.put("fixedLevels", config.fixedLevels());
		m.put("milestones", config.milestones());
		m.put("skillsPerAssignment", config.skillsPerAssignment());
		m.put("multiSkillCount", config.multiSkillCount());
		m.put("baselineMode", config.baselineMode());
		m.put("harmonizedThreshold", config.harmonizedThreshold());
		m.put("harmonizedRandomness", config.harmonizedRandomness());
		m.put("weightedStrength", config.weightedStrength());
		m.put("dependencyGroups", config.dependencyGroups());
		m.put("dependencyFollowChance", config.dependencyFollowChance());
		m.put("brackets", config.brackets());
		m.put("rogueSkipPenalty", config.rogueSkipPenalty());
		m.put("rogueSkipPenaltyPercent", config.rogueSkipPenaltyPercent());
		m.put("rogueModifiers", config.rogueModifiers());
		m.put("rogueEliteChance", config.rogueEliteChance());
		m.put("bossMultiplier", config.bossMultiplier());
		m.put("bossChainLength", config.bossChainLength());
		m.put("mixPathways", config.mixPathways());
		m.put("mixRandomRoll", config.mixRandomRoll());
		m.put("skillObjectives", config.skillObjectives());
		m.put("logTrackPickups", config.logTrackPickups());
		m.put("skillClogScope", config.skillClogScope());
		m.put("logNewAny", config.logNewAny());
		m.put("logNewMulti", config.logNewMulti());
		m.put("logMultiCounts", config.logMultiCounts());
		m.put("logNewCategory", config.logNewCategory());
		m.put("logNewSkilling", config.logNewSkilling());
		m.put("logNewPage", config.logNewPage());
		m.put("logCompletePage", config.logCompletePage());
		m.put("logCompletePageMaxMissing", config.logCompletePageMaxMissing());
		m.put("logCompleteCategory", config.logCompleteCategory());
		m.put("logBosses", config.logBosses());
		m.put("logRaids", config.logRaids());
		m.put("logClues", config.logClues());
		m.put("logMinigames", config.logMinigames());
		m.put("logSkilling", config.logSkilling());
		m.put("logOther", config.logOther());
		m.put("logExcludedPages", config.logExcludedPages());
	}

	/** The settings on the panel's Settings tab, by config key. */
	private Map<String, Object> panelSettings()
	{
		Map<String, Object> m = new java.util.HashMap<>();
		putFineSettings(m);
		m.put("bonusOverlay", config.bonusOverlay());
		m.put("bonusBox", config.bonusBox());
		m.put("glowColor", config.glowColor());
		m.put("glowStrength", config.glowStrength());
		m.put("bonusSoonMinutes", config.bonusSoonMinutes());
		m.put("chatMessage", config.chatMessage());
		m.put("notify", config.notifyOnComplete());
		m.put("sound", config.sound());
		m.put("autoNext", config.autoNext());
		m.put("showXpRate", config.showXpRate());
		m.put("alertsOn", config.alertsOn());
		m.put("alertActivities", config.alertActivities());
		m.put("alertDelay", config.alertDelay());
		m.put("alertSound", config.alertSound());
		m.put("alertSoundChoice", config.alertSoundChoice());
		m.put("alertVolume", config.alertVolume());
		m.put("alertFlash", config.alertFlash());
		m.put("alertFlashColor", config.alertFlashColor());
		m.put("alertFlashLength", config.alertFlashLength());
		m.put("alertFlashStrength", config.alertFlashStrength());
		m.put("alertOnlyUnfocused", config.alertOnlyUnfocused());
		m.put("xpTable", config.xpTable());
		m.put("difficulty", config.difficulty());
		m.put("bonusTimedEnabled", config.bonusTimedEnabled());
		m.put("bonusHerbRuns", config.bonusHerbRuns());
		m.put("bonusTreeRuns", config.bonusTreeRuns());
		m.put("bonusFruitTreeRuns", config.bonusFruitTreeRuns());
		m.put("bonusHespori", config.bonusHespori());
		m.put("bonusFarmContracts", config.bonusFarmContracts());
		m.put("bonusGuildPatches", config.bonusGuildPatches());
		m.put("bonusGuildPatchList", config.bonusGuildPatchList());
		m.put("bonusGuildWithRuns", config.bonusGuildWithRuns());
		m.put("bonusGuildRegrow", config.bonusGuildRegrow());
		m.put("bonusContractWithRuns", config.bonusContractWithRuns());
		m.put("bonusBirdhouseRuns", config.bonusBirdhouseRuns());
		m.put("bonusRunsTogether", config.bonusRunsTogether());
		m.put("bonusHerbPatches", config.bonusHerbPatches());
		m.put("bonusTreePatches", config.bonusTreePatches());
		m.put("bonusFruitTreePatches", config.bonusFruitTreePatches());
		m.put("bonusBirdhouses", config.bonusBirdhouses());
		m.put("bonusGroupingMinutes", config.bonusGroupingMinutes());
		m.put("bonusChallengesEnabled", config.bonusChallengesEnabled());
		m.put("bonusQuests", config.bonusQuests());
		m.put("bonusRaids", config.bonusRaids());
		m.put("bonusCombatTasks", config.bonusCombatTasks());
		m.put("bonusSkillBursts", config.bonusSkillBursts());
		m.put("bonusBetween", config.bonusBetween());
		m.put("bonusMidway", config.bonusMidway());
		m.put("bonusChallengeFrequency", config.bonusChallengeFrequency());
		m.put("bonusBurstSize", config.bonusBurstSize());
		m.put("bankLoadouts", config.bankLoadouts());
		m.put("loadoutMain", config.loadoutMain());
		m.put("loadoutBonus", config.loadoutBonus());
		m.put("collectionLog", config.collectionLog());
		m.put("logMode", config.logMode());
		m.put("logCombinedChance", config.logCombinedChance());
		m.put("logNotify", config.logNotify());
		m.put("logChat", config.logChat());
		m.put("markUnsyncedPages", config.markUnsyncedPages());
		m.put("skillClogPets", config.skillClogPets());
		m.put("skillClogRare", config.skillClogRare());
		m.put("includeCombat", config.includeCombat());
		com.randommaxing.ui.PathSetup setup = currentPathSetup();
		m.put("maxedSkills", setup.maxed);
		m.put("maxedChosen", setup.maxedChosen);
		m.put("clogMaxed", setup.clogMaxed);
		m.put("clogMaxedChosen", setup.clogChosen);
		Set<Skill> on = setup.skills;
		for (Skill s : Skills.TRAINABLE)
		{
			m.put(RandomMaxingConfig.SKILL_KEY_PREFIX + s.getName(), on.contains(s));
		}
		return m;
	}

	/** Saves a setting changed on the Settings tab. */
	private void applySetting(String key, Object value)
	{
		if (value == null || !panelSettings().containsKey(key))
		{
			return;
		}
		for (com.randommaxing.bonus.RunType t : com.randommaxing.bonus.RunType.values())
		{
			if (t != com.randommaxing.bonus.RunType.HESPORI && patchKey(t).equals(key))
			{
				// Also updates a run already on show.
				requestPatchCount(t, (Integer) value);
				return;
			}
		}
		if (value instanceof com.randommaxing.ui.SkillSet)
		{
			value = toOptions(((com.randommaxing.ui.SkillSet) value).skills);
		}
		configManager.setConfiguration(RandomMaxingConfig.GROUP, key, value);
	}

	/** Runs a timer change from the Settings tab, then offers or removes runs to match. */
	private void editTimer(java.util.function.BiConsumer<com.randommaxing.bonus.BonusState, Long> change)
	{
		clientThread.invoke(() ->
		{
			if (!bonusActive())
			{
				return;
			}
			change.accept(bonusCtl.getState(), System.currentTimeMillis());
			bonusCtl.save();
			refreshBonus();
			pushPanel();
		});
	}

	private void applyFirstRun(com.randommaxing.ui.FirstRun f)
	{
		applyPathSetup(f.setup);
		String g = RandomMaxingConfig.GROUP;
		configManager.setConfiguration(g, "collectionLog", f.collectionLog);
		configManager.setConfiguration(g, "notify", f.notify);
		configManager.setConfiguration(g, "chatMessage", f.chatMessage);
		configManager.setConfiguration(g, "sound", f.sound);
		configManager.setConfiguration(g, "bonusOverlay", f.progressBox);
		configManager.setConfiguration(g, "logMode", f.logMode);
		configManager.setConfiguration(g, "markUnsyncedPages", f.markPages);
		configManager.setConfiguration(g, "skillClogScope", f.clogScope);
		configManager.setConfiguration(g, "skillClogPets", f.clogPets);
		configManager.setConfiguration(g, "skillClogRare", f.clogRare);
		configManager.setConfiguration(g, "bonusTimedEnabled", f.timedEnabled);
		configManager.setConfiguration(g, "bonusChallengesEnabled", f.challengesEnabled);
		configManager.setConfiguration(g, "bonusChallengeFrequency", f.challengeFrequency);
		for (com.randommaxing.bonus.BonusKind k : com.randommaxing.bonus.BonusKind.values())
		{
			configManager.setConfiguration(g, k.getConfigKey(), f.bonusKinds.contains(k));
		}
		configManager.setConfiguration(g, "bonusHerbPatches", f.patches.getOrDefault(com.randommaxing.bonus.RunType.HERB, 0));
		configManager.setConfiguration(g, "bonusTreePatches", f.patches.getOrDefault(com.randommaxing.bonus.RunType.TREE, 0));
		configManager.setConfiguration(g, "bonusFruitTreePatches", f.patches.getOrDefault(com.randommaxing.bonus.RunType.FRUIT_TREE, 0));
		configManager.setConfiguration(g, "bonusBirdhouses", f.patches.getOrDefault(com.randommaxing.bonus.RunType.BIRDHOUSE, 0));
		if (f.timedEnabled && f.startRunsNow)
		{
			requestStartRuns();
		}
		clientThread.invoke(() ->
		{
			if (state == null || loginPending)
			{
				return;
			}
			state.setSetupDone(true);
			if (!java.util.Objects.equals(f.pathway, state.getActivePathway()))
			{
				state.setActivePathway(f.pathway);
				if (state.getCurrent() != null)
				{
					state.setCurrent(null);
				}
			}
			ensureObjective();
			if (logActive())
			{
				ensureLogObjective();
				logs.save();
			}
			save();
			chat("Setup saved. " + (f.collectionLog ? "Open your Collection Log and click the pages with a blue dot to sync them." : "Good luck!"));
			pushPanel();
		});
	}

	private static Set<SkillOption> toOptions(Set<Skill> skills)
	{
		Set<SkillOption> out = EnumSet.noneOf(SkillOption.class);
		for (SkillOption o : SkillOption.values())
		{
			if (skills.contains(o.getSkill()))
			{
				out.add(o);
			}
		}
		return out;
	}

	private void requestSwitch(String pathwayId, SwitchMode mode)
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending)
			{
				return;
			}
			if (java.util.Objects.equals(pathwayId, state.getActivePathway()))
			{
				return;
			}
			String name = pathwayId == null ? "Random Roll" : PathwayId.fromId(pathwayId).getDisplayName();
			if (mode == SwitchMode.SAVE)
			{
				switchSaving(pathwayId, name);
				return;
			}
			state.setActivePathway(pathwayId);
			if (state.getCurrent() != null && mode != SwitchMode.KEEP)
			{
				flushActiveTime();
				if (mode == SwitchMode.ABANDON)
				{
					skipCurrent();
				}
				else
				{
					ProgressionService.replace(state);
				}
				generateNext();
			}
			else if (state.getCurrent() == null && !state.isAwaitingManual())
			{
				ensureObjective();
			}
			chat("Now following " + name + (state.getCurrent() != null && mode == SwitchMode.KEEP
				? ". It takes over after your current objective." : "."));
			save();
			pushPanel();
		});
	}

	/**
	 * Switch, storing the current objective (and any CLog Based Skilling goal) with the mode being left,
	 * and resuming whatever was stored for the new mode. No streak penalty.
	 */
	private void switchSaving(String pathwayId, String name)
	{
		String from = ProgressionState.slot(state.getActivePathway());
		String to = ProgressionState.slot(pathwayId);
		flushActiveTime();
		String stored = null;
		if (state.getCurrent() != null)
		{
			stored = state.getCurrent().getTitle();
			state.getSavedObjectives().put(from, state.getCurrent());
			state.setCurrent(null);
		}
		LogState ls = logActive() ? logs.getState() : null;
		if (ls != null && ls.isPrimary() && ls.getCurrent() != null && ls.getCurrent().getType() == LogObjectiveType.SKILL_CLOG)
		{
			stored = stored == null ? ls.getCurrent().getTitle() : stored;
			state.getSavedLogGoals().put(from, ls.getCurrent());
			ls.setCurrent(null);
			ls.setPrimary(false);
		}
		state.setActivePathway(pathwayId);
		state.setAwaitingManual(false);

		Objective back = state.getSavedObjectives().remove(to);
		LogObjective backLog = state.getSavedLogGoals().remove(to);
		String resumed = null;
		if (back != null)
		{
			state.setCurrent(back);
			resumed = back.getTitle();
		}
		else if (backLog != null && ls != null && ls.getCurrent() == null)
		{
			ls.setCurrent(backLog);
			ls.setPrimary(true);
			resumed = backLog.getTitle();
		}
		if (ls != null)
		{
			logs.save();
		}
		activeSince = System.currentTimeMillis();
		if (state.getCurrent() != null)
		{
			state.getCurrent().startStretch(state.getCurrent().getProgressXp(xp));
		}
		chat("Now following " + name + "." + (stored != null ? " Your objective was saved for when you come back." : "")
			+ (resumed != null ? " Resuming: " + resumed + "." : ""));
		// Anything finished while it was stored completes now.
		evaluate();
		if (ls != null)
		{
			evaluateLog();
		}
		if (state.getCurrent() == null && (ls == null || ls.getCurrent() == null || !ls.isPrimary()))
		{
			ensureObjective();
		}
		save();
		pushPanel();
	}

	/**
	 * Reset plugin: every Random Maxing setting back to its default, and the saved progress,
	 * Collection Log tracking and bonus timers of every account removed. The setup card shows again.
	 */
	private void requestFullReset()
	{
		String g = RandomMaxingConfig.GROUP;
		for (net.runelite.client.config.ConfigItemDescriptor item : configManager.getConfigDescriptor(config).getItems())
		{
			configManager.unsetConfiguration(g, item.getItem().keyName());
		}
		for (net.runelite.client.config.RuneScapeProfile p : configManager.getRSProfiles())
		{
			for (String key : new String[]{STATE_KEY, LogController.STATE_KEY, "bonus", com.randommaxing.harvest.HarvestTracker.STATE_KEY,
				com.randommaxing.loadout.LoadoutController.STATE_KEY, com.randommaxing.loadout.LoadoutController.BACKUP_KEY})
			{
				configManager.unsetConfiguration(g, p.getKey(), key);
			}
		}
		clientThread.invoke(() ->
		{
			if (loadouts.getState() != null)
			{
				loadouts.clear();
				loadoutTab.refresh();
			}
		});
		log.debug("Random Maxing: plugin reset (settings and every account's data)");
		requestReset();
	}

	private void requestReset()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending)
			{
				return;
			}
			// Delete everything for this account (settings are kept); the setup card shows again.
			state = new ProgressionState();
			state.setStartedAt(System.currentTimeMillis());
			ProgressionService.ensureBaseline(state, xp);
			pendingLogNews.clear();
			if (logs.getState() != null)
			{
				logs.reset();
				logs.save();
			}
			if (bonusCtl.getState() != null)
			{
				bonusCtl.reset();
			}
			harvest.reset();
			ensureObjective();
			save();
			chat("Random Maxing data deleted. The setup screen is on the Home tab.");
			pushPanel();
		});
	}

	GeneratorSettings buildSettings()
	{
		GeneratorSettings s = new GeneratorSettings();
		s.mode = config.mode();
		s.difficulty = config.difficulty();
		if (s.difficulty == com.randommaxing.engine.Difficulty.TABLE)
		{
			// The generator rolls as for your own amounts; XP amounts are then taken from the table.
			s.difficulty = com.randommaxing.engine.Difficulty.CUSTOM;
			if (s.mode == com.randommaxing.engine.RandomizationMode.XP_RANGE || s.mode == com.randommaxing.engine.RandomizationMode.MIXED)
			{
				s.xpTable = com.randommaxing.engine.XpTable.saved(config.xpTable());
			}
		}
		s.fixedXp = config.fixedIncrement().getXp();
		s.minXp = config.minXp();
		s.levelScaling = config.levelScaledXp();
		s.maxXp = config.maxXp();
		s.minLevels = config.minLevels();
		s.maxLevels = config.maxLevels();
		s.xpWeight = config.mixedXpWeight();
		s.levelWeight = config.mixedLevelWeight();
		s.milestoneWeight = config.mixedMilestoneWeight();
		s.challengeWeight = config.mixedChallengeWeight();
		s.challengesEnabled = config.challenges();
		s.challengeChance = config.challengeChance();
		s.avoidConsecutive = config.avoidConsecutive();
		s.recentExclusion = config.recentExclusion();
		s.favorLowSkills = config.favorLowSkills();
		s.skillWeights = GeneratorSettings.parseWeights(config.skillWeights());
		s.enabledSkills = enabledSkills();
		switch (config.maxedSkills())
		{
			case ALL:
				s.maxedAllowed = EnumSet.noneOf(Skill.class);
				s.maxedAllowed.addAll(s.enabledSkills);
				break;
			case CHOSEN:
				s.maxedAllowed = SkillOption.toSkills(config.maxedChosen());
				break;
			default:
				s.maxedAllowed = EnumSet.noneOf(Skill.class);
		}
		return s;
	}

	PathwaySettings buildPathwaySettings()
	{
		PathwaySettings p = new PathwaySettings();
		GeneratorSettings rules = buildSettings();
		// Random Roll's "favor low skills" stays a Random Roll option; Weighted Random covers it here.
		rules.favorLowSkills = false;
		p.rules = rules;
		p.kind = config.pathwayKind();
		p.difficulty = config.pathwayDifficulty();
		p.fixedXp = config.fixedIncrement().getXp();
		p.minXp = config.minXp();
		p.levelScaling = config.levelScaledXp();
		p.xpTable = com.randommaxing.engine.XpTable.saved(config.xpTable());
		p.maxXp = config.maxXp();
		p.fixedLevels = config.fixedLevels();
		p.minLevels = config.minLevels();
		p.maxLevels = config.maxLevels();
		p.milestones = PathwaySettings.parseLevels(config.milestones(), p.milestones);
		p.skillsPerAssignment = config.skillsPerAssignment();
		p.multiSkillCount = config.multiSkillCount();
		p.baseline = config.baselineMode();
		p.harmonizedThreshold = config.harmonizedThreshold();
		p.harmonizedRandomness = config.harmonizedRandomness();
		p.weightedStrength = config.weightedStrength();
		p.dependencyGroups = PathwaySettings.parseGroups(config.dependencyGroups());
		p.dependencyFollowChance = config.dependencyFollowChance();
		p.brackets = PathwaySettings.parseLevels(config.brackets(), p.brackets);
		p.rogueSkipPenalty = config.rogueSkipPenalty();
		p.rogueSkipPenaltyPercent = config.rogueSkipPenaltyPercent();
		p.rogueModifiers = config.rogueModifiers();
		p.rogueEliteChance = config.rogueEliteChance();
		p.bossMultiplier = config.bossMultiplier();
		p.bossChainLength = config.bossChainLength();
		p.mixPathways = com.randommaxing.pathway.MixPathway.toIds(config.mixPathways());
		p.mixRandomRoll = config.mixRandomRoll();
		p.randomRoll = buildSettings();
		fillMissingClogs(p);
		switch (config.clogMaxed())
		{
			case ALL:
				p.clogMaxed = EnumSet.allOf(Skill.class);
				break;
			case CHOSEN:
				p.clogMaxed = SkillOption.toSkills(config.clogMaxedChosen());
				break;
			default:
				p.clogMaxed = EnumSet.noneOf(Skill.class);
		}
		return p;
	}

	/** Missing skilling collection log items per skill, for the CLog Based Skilling pathway. */
	private void fillMissingClogs(PathwaySettings p)
	{
		p.clogsLoading = logActive() && logs.getStructure() == null;
		if (!logActive() || logs.getStructure() == null || logs.getState() == null)
		{
			return;
		}
		p.clogsAvailable = true;
		Set<Integer> skip = com.randommaxing.clog.SkillCollections.optional(logs.getStructure(), logs.getState(),
			config.skillClogPets(), config.skillClogRare());
		for (Skill skill : Skills.TRAINABLE)
		{
			int n = 0;
			for (com.randommaxing.clog.SkillCollections.Group g
				: com.randommaxing.clog.SkillCollections.forSkill(skill.name(), logs.getStructure(), logs.getState()))
			{
				n += g.missing(logs.getState(), skip).size();
			}
			if (n > 0)
			{
				p.missingClogs.put(skill, n);
			}
		}
	}

	private Set<Skill> enabledSkills()
	{
		Set<Skill> set = EnumSet.noneOf(Skill.class);
		boolean combat = config.includeCombat();
		for (Skill s : Skills.TRAINABLE)
		{
			if (!combat && Skills.COMBAT.contains(s))
			{
				continue;
			}
			String v = configManager.getConfiguration(RandomMaxingConfig.GROUP, RandomMaxingConfig.SKILL_KEY_PREFIX + s.getName());
			// Unset means the default, which is enabled.
			if (v == null || Boolean.parseBoolean(v))
			{
				set.add(s);
			}
		}
		return set;
	}

	// ---------------------------------------------------------------- feedback

	static String describe(Objective o)
	{
		if (o.isAnyOf())
		{
			return o.getTitle();
		}
		String skills = o.getTasks().stream()
			.map(t -> t.getSkill().getName())
			.collect(Collectors.joining(", "));
		return skills + " – " + o.getTitle();
	}

	private void announceCompletion(Objective o, CompletedObjective done)
	{
		String skills = done.getSkills().stream()
			.map(n -> Skill.valueOf(n).getName())
			.collect(Collectors.joining(", "));
		String msg = String.format("Objective complete! %s (%s). %,d objectives done.", o.getTitle(), skills, state.getTotalCompleted());
		chat(msg);
		if (config.notifyOnComplete())
		{
			notifier.notify("Random Maxing: " + msg);
		}
		if (config.sound())
		{
			client.playSoundEffect(SoundEffectID.LEAGUE_TROPHY_DING);
		}
	}

	// ---------------------------------------------------------------- bonus objectives

	private boolean bonusActive()
	{
		return bonusCtl != null && bonusCtl.getState() != null && !loginPending && buildBonusSettings().anyOn();
	}

	/**
	 * Before 1.2, one "bonusEnabled" switch covered every bonus. It now becomes the two separate switches
	 * (both on if it was on), once, and the old keys are removed. Kind switches and counts keep their keys.
	 */
	private void migrateBonusSwitches()
	{
		String g = RandomMaxingConfig.GROUP;
		String old = configManager.getConfiguration(g, "bonusEnabled");
		if (old == null)
		{
			return;
		}
		if (Boolean.parseBoolean(old))
		{
			if (configManager.getConfiguration(g, "bonusTimedEnabled") == null)
			{
				configManager.setConfiguration(g, "bonusTimedEnabled", true);
			}
			if (configManager.getConfiguration(g, "bonusChallengesEnabled") == null)
			{
				configManager.setConfiguration(g, "bonusChallengesEnabled", true);
			}
		}
		configManager.unsetConfiguration(g, "bonusEnabled");
		configManager.unsetConfiguration(g, "bonusWhenReady");
		log.debug("Random Maxing: moved the old bonus switch ({}) to timed activities / random challenges", old);
	}

	/** The herb + birdhouse run used to work with the single runs off. Now it's an option for when both are on. */
	private void migrateRunsTogether()
	{
		String g = RandomMaxingConfig.GROUP;
		String old = configManager.getConfiguration(g, "bonusFarmAndBirdhouse");
		if (old == null)
		{
			return;
		}
		if (Boolean.parseBoolean(old))
		{
			configManager.setConfiguration(g, "bonusHerbRuns", true);
			configManager.setConfiguration(g, "bonusBirdhouseRuns", true);
			configManager.setConfiguration(g, "bonusRunsTogether", true);
		}
		configManager.unsetConfiguration(g, "bonusFarmAndBirdhouse");
		log.debug("Random Maxing: moved the herb + birdhouse run ({}) to the time together option", old);
	}

	com.randommaxing.bonus.BonusSettings buildBonusSettings()
	{
		com.randommaxing.bonus.BonusSettings b = new com.randommaxing.bonus.BonusSettings();
		b.timed = config.bonusTimedEnabled();
		b.challenges = config.bonusChallengesEnabled();
		b.midway = config.bonusMidway();
		b.between = config.bonusBetween();
		b.setFrequency(config.bonusChallengeFrequency());
		b.groupingMinutes = config.bonusGroupingMinutes();
		b.kinds = EnumSet.noneOf(com.randommaxing.bonus.BonusKind.class);
		for (com.randommaxing.bonus.BonusKind k : com.randommaxing.bonus.BonusKind.values())
		{
			boolean on;
			switch (k)
			{
				case HERB_RUN: on = config.bonusHerbRuns(); break;
				case TREE_RUN: on = config.bonusTreeRuns(); break;
				case FRUIT_TREE_RUN: on = config.bonusFruitTreeRuns(); break;
				case BIRDHOUSE_RUN: on = config.bonusBirdhouseRuns(); break;
				case HESPORI_RUN: on = config.bonusHespori(); break;
				case FARM_CONTRACT: on = config.bonusFarmContracts(); break;
				case GUILD_PATCHES: on = config.bonusGuildPatches(); break;
				case FARM_AND_BIRDHOUSE: on = config.bonusRunsTogether(); break;
				case SKILL_BURST: on = config.bonusSkillBursts(); break;
				case RAID: on = config.bonusRaids(); break;
				case QUEST: on = config.bonusQuests(); break;
				case COMBAT_TASK: on = config.bonusCombatTasks(); break;
				default: on = false;
			}
			if (on)
			{
				b.kinds.add(k);
			}
		}
		b.herbPatches = config.bonusHerbPatches();
		b.treePatches = config.bonusTreePatches();
		b.fruitTreePatches = config.bonusFruitTreePatches();
		b.birdhouses = config.bonusBirdhouses();
		b.guildPatches = config.bonusGuildPatchList();
		b.guildWithRuns = config.bonusGuildWithRuns();
		b.guildRegrow = config.bonusGuildRegrow();
		b.contractWithRuns = config.bonusContractWithRuns();
		b.burstSize = config.bonusBurstSize();
		b.xpTable = com.randommaxing.engine.XpTable.saved(config.xpTable());
		return b;
	}

	/** Key of the main objective on show, for "ignore until the next objective" (0 = none). */
	private long mainKey()
	{
		if (state != null && state.getCurrent() != null)
		{
			return state.getCurrent().getAssignedAt();
		}
		if (logs != null && logs.getState() != null && logs.getState().getCurrent() != null)
		{
			return logs.getState().getCurrent().getAssignedAt();
		}
		return 0;
	}

	/** Rolls for a random challenge at a progression moment (halfway, new objective). */
	private void rollChallenge(com.randommaxing.bonus.BonusTrigger trigger)
	{
		if (!bonusActive())
		{
			return;
		}
		List<Skill> skills = com.randommaxing.engine.SkillSelector.eligible(buildSettings(), xp);
		com.randommaxing.bonus.BonusObjective b = bonusEngine.rollChallenge(trigger, buildBonusSettings(), bonusCtl.getState(), xp,
			skills, questReader::eligible, System.currentTimeMillis(), mainKey(), bonusCtl.getSessionIgnored());
		if (b != null)
		{
			bonusCtl.save();
			refreshBonus();
		}
	}

	/** Queues due timed activities and shows the next bonus; announces one that has just come up. */
	private void refreshBonus()
	{
		if (client.getGameState() == GameState.LOGGED_IN && client.isInInstancedRegion())
		{
			// In a raid (or any instance): anything new waits in the queue and comes up once you're out.
			bonusRefreshNow = true;
			return;
		}
		com.randommaxing.bonus.BonusSettings s = buildBonusSettings();
		com.randommaxing.bonus.BonusState st = bonusCtl.getState();
		int queued = st.getQueue().size();
		com.randommaxing.bonus.BonusObjective shown = com.randommaxing.bonus.BonusEngine.refresh(s, st, xp, System.currentTimeMillis(),
			mainKey(), bonusCtl.getSessionIgnored());
		List<String> timed = new ArrayList<>();
		List<com.randommaxing.bonus.BonusObjective> fresh = bonusCtl.newlyOpen();
		for (com.randommaxing.bonus.BonusObjective b : fresh)
		{
			chat("Bonus objective · " + b.getCategory().getLabel() + ": " + b.getTitle());
			if (b.getCategory() == com.randommaxing.bonus.BonusCategory.TIMED)
			{
				timed.add(b.getTitle());
			}
		}
		if (config.notifyOnComplete() && !timed.isEmpty())
		{
			notifier.notify("Random Maxing: " + String.join(", ", timed));
		}
		if (shown != null || !fresh.isEmpty() || queued != st.getQueue().size())
		{
			bonusCtl.save();
			panelDirty = true;
		}
	}

	private void onBonusPlant(com.randommaxing.bonus.RunType.Planting p)
	{
		com.randommaxing.bonus.BonusEngine.onPlant(bonusCtl.getState(), p.type, p.item, System.currentTimeMillis(),
			buildBonusSettings().groupingMs(), farmTickOffset(p.type));
		log.debug("Random Maxing: planting counted ({}: {})", p.type, p.item);
		// More than you said in one run: that's your new number (in the settings too).
		int planted = p.type == com.randommaxing.bonus.RunType.HESPORI ? 0 : buildBonusSettings().wentOver(p.type, bonusCtl.getState());
		if (planted > 0)
		{
			configManager.setConfiguration(RandomMaxingConfig.GROUP, patchKey(p.type), planted);
			com.randommaxing.bonus.BonusEngine.setPatches(bonusCtl.getState(), p.type, planted);
			chat("You did " + planted + " this run, so runs now ask for " + planted + ".");
		}
		bonusCtl.save();
		checkBonusComplete();
		panelDirty = true;
	}

	/**
	 * The account's farming tick offset in minutes, as measured by RuneLite's Time Tracking plugin, or
	 * UNKNOWN_OFFSET if it hasn't been measured closely enough for this crop (same rule as Time Tracking).
	 */
	private int farmTickOffset(com.randommaxing.bonus.RunType type)
	{
		return farmTickOffset(type.getTickMinutes());
	}

	private static Integer wholeNumber(String saved)
	{
		return saved != null && saved.matches("-?\\d{1,9}") ? Integer.valueOf(saved) : null;
	}

	private int farmTickOffset(int tickMinutes)
	{
		Integer offset = wholeNumber(configManager.getRSProfileConfiguration("timetracking", "farmTickOffset"));
		Integer precision = wholeNumber(configManager.getRSProfileConfiguration("timetracking", "farmTickOffsetPrecision"));
		if (offset == null || precision == null || offset < 0 || (precision < tickMinutes && precision < 40))
		{
			return com.randommaxing.bonus.TimedActivities.UNKNOWN_OFFSET;
		}
		return offset;
	}

	/** Something about the contract changed: look at it again on the next tick. */
	private boolean contractDirty;
	/** Ticks spent in the Farming Guild: its patch values are only right once the area has loaded. */
	private int guildTicks;

	/**
	 * Follows the farming contract: what it asks for and what's in the guild's patches. Patches are read
	 * while you're in the guild and remembered; Time Tracking's own saved sightings fill in the rest.
	 */
	private void contractTick(int tick)
	{
		com.randommaxing.bonus.BonusState st = bonusCtl.getState();
		com.randommaxing.bonus.BonusSettings s = buildBonusSettings();
		if (!s.allows(com.randommaxing.bonus.BonusKind.FARM_CONTRACT) && !s.allows(com.randommaxing.bonus.BonusKind.GUILD_PATCHES))
		{
			st.setContract(null);
			st.setGuildView(null);
			st.setGuildTimers(null);
			return;
		}
		net.runelite.api.Player me = client.getLocalPlayer();
		boolean inGuild = me != null && me.getWorldLocation().getRegionID() == com.randommaxing.bonus.GuildCrops.REGION;
		guildTicks = inGuild ? guildTicks + 1 : 0;
		if (!contractDirty && !bonusRefreshNow && tick % 5 != 0)
		{
			return;
		}
		contractDirty = false;
		long now = System.currentTimeMillis();
		Map<com.randommaxing.bonus.GuildCrops.Patch, com.randommaxing.bonus.FarmContract.Seen> ours = new java.util.EnumMap<>(com.randommaxing.bonus.GuildCrops.Patch.class);
		Map<com.randommaxing.bonus.GuildCrops.Patch, com.randommaxing.bonus.FarmContract.Seen> tracked = new java.util.EnumMap<>(com.randommaxing.bonus.GuildCrops.Patch.class);
		boolean saw = false;
		for (com.randommaxing.bonus.GuildCrops.Patch p : com.randommaxing.bonus.GuildCrops.Patch.values())
		{
			com.randommaxing.bonus.FarmContract.Seen mine = com.randommaxing.bonus.FarmContract.Seen.parse(st.getGuildPatches().get(p.name()));
			if (guildTicks > 5)
			{
				int value = client.getVarbitValue(p.varbit);
				if (mine == null || mine.value != value || now - mine.at > 5 * 60_000L)
				{
					mine = new com.randommaxing.bonus.FarmContract.Seen(value, now);
					st.getGuildPatches().put(p.name(), mine.save());
					saw = true;
				}
			}
			com.randommaxing.bonus.FarmContract.Seen other = com.randommaxing.bonus.FarmContract.Seen.parse(configManager.getRSProfileConfiguration("timetracking",
				com.randommaxing.bonus.GuildCrops.REGION + "." + p.varbit));
			if (mine != null)
			{
				ours.put(p, mine);
			}
			if (other != null)
			{
				tracked.put(p, other);
			}
		}
		Map<com.randommaxing.bonus.GuildCrops.Patch, com.randommaxing.bonus.FarmContract.Seen> seen = com.randommaxing.bonus.FarmContract.newest(ours, tracked);
		int open = st.open().size();
		com.randommaxing.bonus.GuildPatches.update(s, st, seen, this::farmTickOffset, now, mainKey(), bonusCtl.getSessionIgnored());
		if (open != st.open().size())
		{
			bonusRefreshNow = true;
			panelDirty = true;
		}
		if (!s.allows(com.randommaxing.bonus.BonusKind.FARM_CONTRACT))
		{
			st.setContract(null);
			if (saw)
			{
				panelDirty = true;
				bonusCtl.save();
			}
			return;
		}
		com.randommaxing.bonus.FarmContract.Status before = st.getContract();
		com.randommaxing.bonus.FarmContract.Status c = com.randommaxing.bonus.FarmContract.status(client.getVarbitValue(net.runelite.api.gameval.VarbitID.FARMGUILD_CONTRACT_TYPE), client.getVarbitValue(net.runelite.api.gameval.VarbitID.FARMGUILD_CONTRACT_COMPLETE) > 0,
			client.getRealSkillLevel(Skill.FARMING) >= 45, seen, this::farmTickOffset, now);
		com.randommaxing.bonus.FarmContract.update(s, st, c, now, mainKey(), bonusCtl.getSessionIgnored());
		boolean changed = before == null || before.step != c.step || !before.text.equals(c.text);
		if (changed)
		{
			log.debug("Random Maxing: farming contract {}: {}", c.step, c.text);
			// Look once more next tick: after a hand-in, the next contract may be ready to do already.
			contractDirty = true;
			bonusRefreshNow = true;
			panelDirty = true;
		}
		if (changed || saw)
		{
			panelDirty = true;
			bonusCtl.save();
		}
	}

	private static String patchKey(com.randommaxing.bonus.RunType t)
	{
		switch (t)
		{
			case HERB:
				return "bonusHerbPatches";
			case TREE:
				return "bonusTreePatches";
			case FRUIT_TREE:
				return "bonusFruitTreePatches";
			case BIRDHOUSE:
			case HESPORI:
			default:
				return "bonusBirdhouses";
		}
	}

	/** "How many herb patches do you do?" answered on the run card. */
	private void requestPatchCount(com.randommaxing.bonus.RunType t, int n)
	{
		clientThread.invoke(() ->
		{
			configManager.setConfiguration(RandomMaxingConfig.GROUP, patchKey(t), n);
			if (bonusActive() && n > 0)
			{
				com.randommaxing.bonus.BonusEngine.setPatches(bonusCtl.getState(), t, n);
				bonusCtl.save();
			}
			panelDirty = true;
		});
	}

	private void checkBonusComplete()
	{
		List<com.randommaxing.bonus.BonusObjective> done = com.randommaxing.bonus.BonusEngine.complete(bonusCtl.getState(), xp,
			System.currentTimeMillis());
		if (done.isEmpty())
		{
			return;
		}
		// Save the bonus state first: if anything goes wrong after this, a bonus can't pay out twice.
		bonusCtl.save();
		for (com.randommaxing.bonus.BonusObjective b : done)
		{
			String msg = "Bonus objective complete: " + b.getTitle();
			chat(msg);
			earnPoints(com.randommaxing.engine.PointsEngine.BONUS, com.randommaxing.engine.PointsEngine.Source.BONUS, "Bonus: " + b.getTitle());
			if (config.notifyOnComplete())
			{
				notifier.notify("Random Maxing: " + msg);
			}
		}
		save();
		refreshBonus();
		panelDirty = true;
	}

	private void bonusTick()
	{
		if (!bonusActive())
		{
			return;
		}
		int tick = client.getTickCount();
		bonusCtl.expire(tick);
		contractTick(tick);
		com.randommaxing.bonus.BonusObjective cur = bonusCtl.getState().getCurrent();
		if (cur != null && cur.getQuestId() >= 0 && tick % 10 == 0 && questReader.isFinished(cur.getQuestId()))
		{
			com.randommaxing.bonus.BonusEngine.onQuestFinished(bonusCtl.getState(), cur.getQuestId());
		}
		if (cur != null || !bonusCtl.getState().getQueue().isEmpty())
		{
			checkBonusComplete();
		}
		// Inside a raid or other instance, nothing new comes up: it waits until you're out.
		if (client.isInInstancedRegion())
		{
			bonusRefreshNow = true;
			return;
		}
		if (challengeRollPending && mainKey() != 0)
		{
			challengeRollPending = false;
			rollChallenge(com.randommaxing.bonus.BonusTrigger.BETWEEN);
		}
		// Timed activities come from their timers alone: checked every few seconds and right after login.
		if (bonusRefreshNow || tick % 10 == 0)
		{
			bonusRefreshNow = false;
			refreshBonus();
		}
	}

	/** A box hidden by its right-click menu: for an hour, or until you show it again (a login also shows it). */
	private static final class Hidden
	{
		private boolean manual;
		private String area;
		private long until;

		boolean now()
		{
			return manual || area != null || System.currentTimeMillis() < until;
		}

		void login()
		{
			manual = false;
			area = null;
		}

		/** Called every tick: leaving the area it was hidden in shows it again. */
		void moved(String here)
		{
			if (area != null && !area.equals(here))
			{
				area = null;
			}
		}

		void clear()
		{
			login();
			until = 0;
		}

		/** For the box menu and the Home tab: how the box is hidden. */
		com.randommaxing.bonus.BoxMenu.BoxState state(long now)
		{
			com.randommaxing.bonus.BoxMenu.HideMode mode = manual ? com.randommaxing.bonus.BoxMenu.HideMode.MANUAL
				: area != null ? com.randommaxing.bonus.BoxMenu.HideMode.AREA
				: now < until ? com.randommaxing.bonus.BoxMenu.HideMode.TIMED : com.randommaxing.bonus.BoxMenu.HideMode.NONE;
			return new com.randommaxing.bonus.BoxMenu.BoxState(true, mode, (until - now + 59_999) / 60_000);
		}
	}

	private final Hidden mainHidden = new Hidden();
	private final Hidden bonusHidden = new Hidden();
	private int lastHiddenBoxes;

	/** For the Home tab's buttons: the box was hidden from its right-click menu. */
	private boolean xpBoxHidden()
	{
		return config.bonusOverlay() && mainHidden.now();
	}

	private boolean bonusBoxHidden()
	{
		return bonusBoxExists() && bonusHidden.now();
	}
	/** Last tick you hit or were hit (the box hides in combat). */
	private int lastCombatTick = -100;
	/** The box whose bonus is glowing, or null (read by the mouse listener, off the client thread). */
	private volatile com.randommaxing.bonus.BonusOverlay glowingBox;

	/** Where you are, for "hide until I leave this area": a whole instance (raids) or one map region. */
	private String areaKey()
	{
		if (client.getLocalPlayer() == null)
		{
			return "";
		}
		if (client.isInInstancedRegion())
		{
			return "instance";
		}
		return "region " + client.getLocalPlayer().getWorldLocation().getRegionID();
	}

	/** What the in-game progress box shows, or null to hide it. */
	private com.randommaxing.bonus.BonusOverlay.View bonusBoxView()
	{
		com.randommaxing.bonus.BonusOverlay.View v = config.bonusOverlay() && boxesAllowed() && !mainHidden.now()
			? buildBoxView(config.bonusBox() == com.randommaxing.bonus.BonusBoxMode.TOGETHER && !bonusHidden.now()) : null;
		if (v != null)
		{
			v.alertsOn = config.alertsOn();
		}
		return noteGlow(bonusOverlay, v);
	}

	/** Activity alerts, once a tick: feeds the monitor and alerts when an activity stops. Off: does nothing. */
	private void tickAlerts()
	{
		net.runelite.api.Player me = client.getLocalPlayer();
		if (!config.alertsOn() || client.getGameState() != GameState.LOGGED_IN || me == null)
		{
			activityMonitor.reset();
			lastAlertPos = null;
			return;
		}
		net.runelite.api.coords.WorldPoint here = me.getWorldLocation();
		boolean moving = lastAlertPos != null && !here.equals(lastAlertPos);
		lastAlertPos = here;
		activityMonitor.setDelayTicks(com.randommaxing.alerts.ActivityMonitor.ticksFor(config.alertDelay().getSeconds()));
		com.randommaxing.alerts.AlertActivity idle = activityMonitor.tick(client.getTickCount(), me.getAnimation(), moving);
		if (idle != null)
		{
			com.randommaxing.alerts.AlertDecider.Delivery d = alertDecider.decide(idle, alertSettings(), clientUi.isFocused(),
				System.currentTimeMillis());
			if (d == com.randommaxing.alerts.AlertDecider.Delivery.SOUND || d == com.randommaxing.alerts.AlertDecider.Delivery.BOTH)
			{
				playAlertSound();
			}
			if (d == com.randommaxing.alerts.AlertDecider.Delivery.FLASH || d == com.randommaxing.alerts.AlertDecider.Delivery.BOTH)
			{
				flashScreen();
			}
		}
	}

	private com.randommaxing.alerts.AlertSettings alertSettings()
	{
		java.util.Set<com.randommaxing.alerts.AlertActivity> on = java.util.EnumSet.noneOf(com.randommaxing.alerts.AlertActivity.class);
		for (String part : config.alertActivities().split(","))
		{
			for (com.randommaxing.alerts.AlertActivity a : com.randommaxing.alerts.AlertActivity.values())
			{
				if (a.name().equals(part.trim()))
				{
					on.add(a);
				}
			}
		}
		return new com.randommaxing.alerts.AlertSettings(config.alertsOn(), on, config.alertSound(), config.alertFlash(),
			config.alertOnlyUnfocused());
	}

	/** Our own sound file, through RuneLite's audio player: RuneLite's notification settings don't apply. */
	private void playAlertSound()
	{
		String file = config.alertSoundChoice().getFile();
		float gain = config.alertVolume().getGainDb();
		executor.submit(() ->
		{
			try
			{
				audioPlayer.play(com.randommaxing.alerts.ActivityFlashOverlay.class, file, gain);
			}
			catch (Exception ex)
			{
				log.warn("Couldn't play the activity alert sound", ex);
			}
		});
	}

	private void flashScreen()
	{
		flashOverlay.flash(config.alertFlashColor().getColor(), config.alertFlashStrength(),
			config.alertFlashLength().getMillis(), System.currentTimeMillis());
	}

	/** What the separate bonus box shows, or null to hide it. */
	private com.randommaxing.bonus.BonusOverlay.View ownBonusBoxView()
	{
		com.randommaxing.bonus.BonusOverlay.View v = null;
		if (config.bonusBox() == com.randommaxing.bonus.BonusBoxMode.SEPARATE && boxesAllowed() && !bonusHidden.now())
		{
			List<com.randommaxing.bonus.BonusObjective> open = shownBonuses();
			v = open.isEmpty() ? null : others(open, glow(new com.randommaxing.bonus.BonusOverlay.View(open.get(0).getCategory().getLabel(),
				open.get(0).getTitle(), open.get(0).progressText(xp), allAcknowledged(open))));
		}
		return noteGlow(ownBonusOverlay, v);
	}

	/** Logged in and not in combat. */
	private boolean boxesAllowed()
	{
		return state != null && !loginPending && client.getTickCount() - lastCombatTick >= 8;
	}

	private com.randommaxing.bonus.BonusOverlay.View noteGlow(com.randommaxing.bonus.BonusOverlay box, com.randommaxing.bonus.BonusOverlay.View v)
	{
		if (v != null && v.glowing())
		{
			glowingBox = box;
		}
		else if (glowingBox == box)
		{
			glowingBox = null;
		}
		return v;
	}

	private com.randommaxing.bonus.BonusOverlay.View glow(com.randommaxing.bonus.BonusOverlay.View v)
	{
		v.glowColor = config.glowColor();
		v.glowStrength = config.glowStrength();
		return v;
	}

	/** Every bonus to do now, the main one first. */
	private List<com.randommaxing.bonus.BonusObjective> shownBonuses()
	{
		return bonusActive() && bonusCtl.getState() != null ? bonusCtl.shown() : java.util.Collections.emptyList();
	}

	private boolean allAcknowledged(List<com.randommaxing.bonus.BonusObjective> open)
	{
		return open.stream().allMatch(b -> bonusCtl.getState().getAcknowledged().contains(b.getId()));
	}

	/** Adds the other open activities and the "ready soon" note to the box. */
	private com.randommaxing.bonus.BonusOverlay.View others(List<com.randommaxing.bonus.BonusObjective> open, com.randommaxing.bonus.BonusOverlay.View v)
	{
		if (open.size() > 1)
		{
			v.more = new ArrayList<>();
			for (com.randommaxing.bonus.BonusObjective b : open.subList(1, open.size()))
			{
				v.more.add(new String[]{b.getTitle(), b.progressText(xp)});
			}
		}
		quickIds(open, v);
		long now = System.currentTimeMillis();
		if (now - soonAt >= 1000)
		{
			// The box is drawn many times a second; the note only changes by the minute.
			soonAt = now;
			soonText = client.isInInstancedRegion() ? null : com.randommaxing.bonus.TimedActivities.soon(buildBonusSettings(), bonusCtl.getState(),
				config.bonusSoonMinutes(), now, mainKey(), bonusCtl.getSessionIgnored());
		}
		v.soon = soonText;
		return v;
	}

	private long soonAt;
	private String soonText;

	private com.randommaxing.bonus.BonusOverlay.View buildBoxView(boolean withBonus)
	{
		String mainTitle = null;
		String mainProgress = null;
		double fraction = -1;
		List<java.awt.image.BufferedImage> icons = new ArrayList<>();
		LogState ls = logActive() ? logs.getState() : null;
		if (state.getCurrent() != null)
		{
			Objective o = state.getCurrent();
			mainTitle = o.getTitle();
			if (o.getTasks().size() == 1)
			{
				mainTitle = o.getTasks().get(0).getSkill().getName() + ": " + mainTitle;
			}
			long have = o.getProgressXp(xp);
			long need = o.getRequiredXp(xp);
			fraction = o.getProgressFraction(xp);
			mainProgress = String.format("%,d / %,d XP (%d%%)", have, need, Math.round(fraction * 100));
		}
		else if (ls != null && ls.getCurrent() != null && ls.isPrimary() && logs.getStructure() != null)
		{
			LogObjective o = ls.getCurrent();
			mainTitle = o.getTitle();
			LogProgress lp = LogEngine.progress(o, logs.getStructure(), ls);
			mainProgress = lp == null ? "" : lp.have + " / " + lp.need;
			fraction = lp == null || lp.need <= 0 ? -1 : lp.have / (double) lp.need;
			for (int id : o.getHunting())
			{
				icons.add(itemManager.getImage(id));
			}
		}
		String category = null;
		String title = null;
		String progress = null;
		boolean ack = false;
		List<com.randommaxing.bonus.BonusObjective> open = withBonus ? shownBonuses() : java.util.Collections.emptyList();
		if (!open.isEmpty())
		{
			com.randommaxing.bonus.BonusObjective b = open.get(0);
			category = b.getCategory().getLabel();
			title = b.getTitle();
			progress = b.progressText(xp);
			ack = allAcknowledged(open);
		}
		if (mainTitle == null && category == null)
		{
			return null;
		}
		com.randommaxing.bonus.BonusOverlay.View view = glow(new com.randommaxing.bonus.BonusOverlay.View(mainTitle, mainProgress, fraction,
			icons, category, title, progress, ack));
		if (!open.isEmpty())
		{
			others(open, view);
		}
		if (state.getCurrent() != null)
		{
			List<java.awt.image.BufferedImage> skills = new ArrayList<>();
			for (com.randommaxing.model.ObjectiveTask t : state.getCurrent().getTasks())
			{
				skills.add(skillIconManager.getSkillImage(t.getSkill(), true));
			}
			view.skillIcons = skills;
		}
		else if (ls != null && ls.getCurrent() != null && ls.isPrimary() && ls.getCurrent().getSkill() != null)
		{
			for (Skill sk : Skill.values())
			{
				if (sk.getName().equalsIgnoreCase(ls.getCurrent().getSkill()) || sk.name().equalsIgnoreCase(ls.getCurrent().getSkill()))
				{
					view.skillIcons = java.util.Collections.singletonList(skillIconManager.getSkillImage(sk, true));
				}
			}
		}
		return view;
	}

	@Subscribe
	public void onHitsplatApplied(net.runelite.api.events.HitsplatApplied e)
	{
		net.runelite.api.Player me = client.getLocalPlayer();
		if (me == null || e.getActor() == null)
		{
			return;
		}
		// You were hit, or you hit what you're fighting.
		if (e.getActor() == me || (e.getHitsplat().isMine() && e.getActor() == me.getInteracting()))
		{
			lastCombatTick = client.getTickCount();
		}
	}

	private void acknowledgeBonus()
	{
		List<com.randommaxing.bonus.BonusObjective> open = shownBonuses();
		if (open.isEmpty())
		{
			return;
		}
		List<String> seen = bonusCtl.getState().getAcknowledged();
		seen.clear();
		open.forEach(b -> seen.add(b.getId()));
		bonusCtl.save();
	}

	/** Snooze or ignore the bonus on show (the panel asks for confirmation before an ignore). */
	/** "Start tracking now" on the bonus card: runs with no timer yet count as ready now. */
	private void requestStartRuns()
	{
		clientThread.invoke(() ->
		{
			if (!bonusActive() || bonusCtl.getState() == null)
			{
				return;
			}
			if (com.randommaxing.bonus.TimedActivities.startNow(buildBonusSettings(), bonusCtl.getState(), System.currentTimeMillis()) > 0)
			{
				bonusCtl.save();
				refreshBonus();
				panelDirty = true;
			}
		});
	}

	/** Right-click "Make optional" / "Make required" on a clog. */
	private void requestOptional(int itemId, boolean makeOptional)
	{
		clientThread.invoke(() ->
		{
			if (!logActive() || logs.getState() == null || logs.getStructure() == null)
			{
				return;
			}
			com.randommaxing.clog.SkillCollections.setOptional(logs.getStructure(), logs.getState(), itemId, makeOptional,
				config.skillClogPets(), config.skillClogRare());
			logs.save();
			panelDirty = true;
		});
	}

	/** Click on a missing clog in the skill list: hunt it (or stop hunting it). */
	private void requestHunt(int itemId)
	{
		clientThread.invoke(() ->
		{
			if (!logActive() || logs.getState() == null || logs.getStructure() == null)
			{
				return;
			}
			LogObjective o = logs.getState().getCurrent();
			String skill = o == null || o.getSkill() == null ? "" : Skill.valueOf(o.getSkill()).getName();
			boolean was = o != null && o.getHunting().contains(itemId);
			if (LogEngine.toggleHunt(o, itemId, logs.getStructure(), logs.getState(), skill))
			{
				logs.save();
				chat(was && !o.isHunting() ? "Back to your normal goal: " + o.getTitle() : "Goal: " + o.getTitle());
				panelDirty = true;
			}
		});
	}

	private void requestRunDone(String id, com.randommaxing.bonus.RunType part)
	{
		clientThread.invoke(() ->
		{
			if (bonusActive() && id != null && com.randommaxing.bonus.BonusEngine.markDone(bonusCtl.getState(), id, part,
				System.currentTimeMillis(), farmTickOffset(part)))
			{
				bonusCtl.save();
				checkBonusComplete();
				refreshBonus();
				pushPanel();
			}
		});
	}

	private void requestBonusAction(com.randommaxing.bonus.BonusAction action, String id)
	{
		clientThread.invoke(() ->
		{
			if (!bonusActive() || id == null)
			{
				return;
			}
			if (action == com.randommaxing.bonus.BonusAction.DISABLE)
			{
				disableObjective(id);
				return;
			}
			if (com.randommaxing.bonus.BonusEngine.act(action, id, bonusCtl.getState(), System.currentTimeMillis(), mainKey(),
				bonusCtl.getSessionIgnored()))
			{
				bonusCtl.save();
				refreshBonus();
				pushPanel();
			}
		});
	}

	/** Every skill is 99 and no maxed skill is kept in rotation (or they're all at 200M). */
	private boolean journeyOver()
	{
		return ProgressionService.isFullyMaxed(xp)
			&& com.randommaxing.engine.SkillSelector.eligible(buildSettings(), xp).isEmpty();
	}

	/** Moves anyone following a merged pathway to its replacement (the current objective is kept). */
	private void migrateRetiredPathway()
	{
		PathwayId active = PathwayId.fromId(state.getActivePathway());
		if (active == null || !active.isRetired())
		{
			return;
		}
		PathwayId to = active.replacement();
		state.setActivePathway(to == null ? null : to.name());
		chat(active.getDisplayName() + " was merged into " + (to == null ? "Random Roll" : to.getDisplayName())
			+ ". You're now following " + (to == null ? "Random Roll" : to.getDisplayName()) + ".");
		save();
	}

	private void announceMaxed()
	{
		if (state.isMaxedAnnounced())
		{
			return;
		}
		state.setMaxedAnnounced(true);
		state.setCurrent(null);
		state.setAwaitingManual(false);
		String msg = journeyOver() ? "MAXED! Every skill is level 99. The random journey is complete."
			: "MAXED! Every skill is level 99. Your chosen skills stay in rotation towards 200M XP.";
		chat(msg);
		notifier.notify("Random Maxing: " + msg);
		save();
		panelDirty = true;
	}

	private void chat(String text)
	{
		if (!config.chatMessage())
		{
			return;
		}
		sendChat(text);
	}

	private void sendChat(String text)
	{
		String message = new ChatMessageBuilder()
			.append(ChatColorType.HIGHLIGHT)
			.append("[Random Maxing] ")
			.append(ChatColorType.NORMAL)
			.append(text)
			.build();
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.GAMEMESSAGE)
			.runeLiteFormattedMessage(message)
			.build());
	}

	// ---------------------------------------------------------------- Collection Log

	private boolean logActive()
	{
		return logs != null && config.collectionLog() && logs.getState() != null;
	}

	/** Once per tick: structure, counts, drawn log items, delayed announcements. */
	private void logTick()
	{
		boolean hadStructure = logs != null && logs.getStructure() != null;
		if (!logActive() || !logs.ensureStructure())
		{
			return;
		}
		if (!hadStructure)
		{
			// The log just loaded: pathway status and clog lists can now be filled in.
			panelDirty = true;
		}
		LogState ls = logs.getState();
		long now = System.currentTimeMillis();
		boolean changed = false;
		// Re-read occasionally as well: cheap, and covers counts that arrived before we listened.
		if (logCountsDirty || tickCounter % 100 == 0)
		{
			logCountsDirty = false;
			int before = ls.getCounts().getTotal();
			int beforeMax = ls.getCounts().getMax();
			LogTracker.updateCounts(ls, logs.readCounts());
			changed = before != ls.getCounts().getTotal() || beforeMax != ls.getCounts().getMax();
			if (ls.getCounts().isReady())
			{
				changed |= LogTracker.applyCompletedPages(ls, logs.getStructure(), logs.readCompletedPages(), now) > 0;
			}
		}
		if (!pendingLogNews.isEmpty())
		{
			for (LogEntry e : pendingLogNews)
			{
				announceLogEntry(e);
			}
			pendingLogNews.clear();
		}
		LogTracker.SyncResult pageRead = logs.readOpenPage(now);
		if (pageRead != null)
		{
			pendingLogNews.addAll(pageRead.newEntries);
			changed |= !pageRead.rejected && (!pageRead.newEntries.isEmpty() || pageRead.existingAdded > 0 || pageRead.pagesSynced > 0);
		}
		if (logs.hasBufferedItems())
		{
			LogTracker.SyncResult r = logs.flushDrawnItems(now);
			pendingLogNews.addAll(r.newEntries);
			changed |= !r.rejected && (!r.newEntries.isEmpty() || r.existingAdded > 0 || r.pagesSynced > 0);
			if (fullSyncArmed && !r.rejected && allPagesSynced())
			{
				fullSyncArmed = false;
				sendChat(String.format("Collection Log synced: %,d items recorded across %d pages.",
					ls.getObtained().size(), logs.getStructure().getPages().size()));
				changed = true;
			}
		}
		if (changed)
		{
			evaluateLog();
			ensureLogObjective();
			logs.save();
			panelDirty = true;
		}
		else if (ls.getCurrent() == null)
		{
			// Counts may only now be ready for a first objective.
			ensureLogObjective();
		}
	}

	private void onLogItemAnnounced(String itemName)
	{
		LogEntry e = LogTracker.confirmNew(logs.getState(), logs.getStructure(), itemName, System.currentTimeMillis());
		if (e == null)
		{
			return;
		}
		pendingLogNews.add(e);
		logCountsDirty = true;
		evaluateLog();
		logs.save();
		panelDirty = true;
	}

	private void announceLogEntry(LogEntry e)
	{
		LogState ls = logs.getState();
		String where = e.getPage() == null ? "" : " (" + e.getPage() + ")";
		String msg = ls.getCounts().isReady()
			? String.format("New Collection Log entry: %s%s. %,d / %,d (%.1f%%)", e.getName(), where,
				ls.getCounts().getTotal(), ls.getCounts().getMax(), ls.getCounts().fraction() * 100)
			: "New Collection Log entry: " + e.getName() + where;
		if (config.logChat())
		{
			sendChat(msg);
		}
		if (config.logNotify())
		{
			notifier.notify("Random Maxing: " + msg);
		}
	}

	LogSettings buildLogSettings()
	{
		LogSettings s = new LogSettings();
		s.types = EnumSet.noneOf(LogObjectiveType.class);
		addIf(s.types, config.logNewAny(), LogObjectiveType.NEW_ANY);
		addIf(s.types, config.logNewMulti(), LogObjectiveType.NEW_MULTI);
		addIf(s.types, config.logNewCategory(), LogObjectiveType.NEW_IN_CATEGORY);
		addIf(s.types, config.logNewSkilling(), LogObjectiveType.NEW_SKILLING);
		addIf(s.types, config.logNewPage(), LogObjectiveType.NEW_FROM_PAGE);
		addIf(s.types, config.logCompletePage(), LogObjectiveType.COMPLETE_PAGE);
		addIf(s.types, config.logCompleteCategory(), LogObjectiveType.COMPLETE_CATEGORY);
		s.categories = EnumSet.noneOf(LogCategory.class);
		addIf(s.categories, config.logBosses(), LogCategory.BOSSES);
		addIf(s.categories, config.logRaids(), LogCategory.RAIDS);
		addIf(s.categories, config.logClues(), LogCategory.CLUES);
		addIf(s.categories, config.logMinigames(), LogCategory.MINIGAMES);
		addIf(s.categories, config.logOther(), LogCategory.OTHER);
		s.skilling = config.logSkilling();
		s.excludedPages = LogSettings.parsePages(config.logExcludedPages());
		s.multiCounts = LogSettings.parseCounts(config.logMultiCounts());
		s.completePageMaxMissing = config.logCompletePageMaxMissing();
		return s;
	}

	private static <T> void addIf(Set<T> set, boolean on, T value)
	{
		if (on)
		{
			set.add(value);
		}
	}

	/** Assigns a new Collection Log objective (linked to a skill objective in Challenge mode). */
	private boolean newLogObjective(long linkTo)
	{
		LogState ls = logs.getState();
		LogObjective o = logEngine.generate(buildLogSettings(), logs.getStructure(), ls, System.currentTimeMillis());
		if (o == null)
		{
			return false;
		}
		o.setLinkedTo(linkTo);
		ls.setCurrent(o);
		chat("New Collection Log objective: " + o.getTitle());
		return true;
	}

	/** Combined mode: makes a Collection Log objective the main objective. */
	private boolean startPrimaryLogObjective()
	{
		LogState ls = logs.getState();
		if (ls.getCurrent() == null && !newLogObjective(0))
		{
			return false;
		}
		ls.getCurrent().setLinkedTo(0);
		ls.setPrimary(true);
		logs.save();
		return true;
	}

	/**
	 * Turns a CLog Based Skilling pick into the main objective "obtain 1 new item from <activity>"
	 * for the picked skill. False (keep the XP objective) when the Collection Log isn't available.
	 */
	private boolean startSkillClog(Objective pick)
	{
		if (!logActive() || logs.getStructure() == null || logs.getState() == null || pick.getTasks().isEmpty())
		{
			return false;
		}
		Skill skill = pick.getTasks().get(0).getSkill();
		LogObjective o = logEngine.skillClog(skill.name(), skill.getName(), logs.getStructure(), logs.getState(), config.skillClogPets(), config.skillClogRare(), config.skillClogScope(),
			System.currentTimeMillis());
		if (o == null)
		{
			return false;
		}
		String extra = "";
		if (PathwayId.SKILLING_CLOGS_XP.name().equals(pick.getPathway()))
		{
			// Backup: twice the XP objective the pathway picked for this skill.
			com.randommaxing.model.ObjectiveTask t = pick.getTasks().get(0);
			int start = xp.getOrDefault(skill, t.getStartXp());
			int target = (int) Math.min(200_000_000L, start + 2L * Math.max(1, t.getRequiredXp()));
			if (target > start)
			{
				o.setBackupXp(start, target);
				extra = String.format(" (or gain %,d %s XP)", target - start, skill.getName());
			}
		}
		LogState ls = logs.getState();
		ls.setCurrent(o);
		ls.setPrimary(true);
		logs.save();
		state.setCurrent(null);
		activeSince = System.currentTimeMillis();
		chat("New objective: " + o.getTitle() + extra);
		panelDirty = true;
		return true;
	}

	/** Challenge mode: pairs the Collection Log part with a new skill objective (an unfinished part carries over). */
	private void linkLogPart(Objective skillObjective)
	{
		LogState ls = logs.getState();
		if (logs.getStructure() == null)
		{
			return;
		}
		if (ls.getCurrent() != null)
		{
			ls.getCurrent().setLinkedTo(skillObjective.getAssignedAt());
		}
		else
		{
			newLogObjective(skillObjective.getAssignedAt());
		}
		logs.save();
	}

	private boolean challengeHold(Objective skillObjective)
	{
		if (!logActive() || config.logMode() != LogMode.CHALLENGE)
		{
			return false;
		}
		LogState ls = logs.getState();
		LogObjective part = ls.getCurrent();
		return ls.getLinkedDoneFor() != skillObjective.getAssignedAt() && part != null
			&& part.getLinkedTo() == skillObjective.getAssignedAt();
	}

	/** Fills in a missing Collection Log objective according to the integration mode. */
	private void ensureLogObjective()
	{
		if (!logActive() || logs.getStructure() == null || !logs.getState().getCounts().isReady())
		{
			return;
		}
		LogState ls = logs.getState();
		if (ls.isPrimary() && (ls.getCurrent() == null || state.getCurrent() != null))
		{
			// Nothing to show as the main log objective (or a skill objective already took over).
			ls.setPrimary(false);
			ensureObjective();
		}
		if (ls.getCurrent() != null)
		{
			return;
		}
		LogMode mode = config.logMode();
		boolean changed = false;
		if (mode == LogMode.CHALLENGE && state.getCurrent() != null && config.skillObjectives())
		{
			if (ls.getLinkedDoneFor() != state.getCurrent().getAssignedAt())
			{
				changed = newLogObjective(state.getCurrent().getAssignedAt());
			}
		}
		else if (mode == LogMode.SECONDARY || (mode != LogMode.INDEPENDENT && !config.skillObjectives()))
		{
			changed = newLogObjective(0);
		}
		if (changed)
		{
			logs.save();
			panelDirty = true;
		}
	}

	/** CLog Based Skilling (XP backup): the goal's skill has reached its backup XP. */
	private boolean backupReached(LogObjective o)
	{
		if (o == null || !o.hasXpBackup())
		{
			return false;
		}
		try
		{
			return xp.getOrDefault(Skill.valueOf(o.getSkill()), 0) >= o.getBackupTargetXp();
		}
		catch (IllegalArgumentException e)
		{
			return false;
		}
	}

	/** Completes the Collection Log objective if it's done, then continues according to the mode. */
	private void evaluateLog()
	{
		LogState ls = logs.getState();
		LogObjective o = ls.getCurrent();
		if (o == null || logs.getStructure() == null)
		{
			return;
		}
		boolean viaXp = !LogEngine.progress(o, logs.getStructure(), ls).isComplete();
		if (viaXp && !backupReached(o))
		{
			return;
		}
		boolean wasPrimary = ls.isPrimary();
		CompletedLogObjective done = LogEngine.complete(ls, logs.getStructure(), config.logMode(), System.currentTimeMillis());
		String msg = String.format("Collection Log objective complete%s! %s. %,d done.", viaXp ? " (XP backup)" : "",
			done.getTitle(), ls.getCompletedObjectives());
		chat(msg);
		earnPoints(o.getType() == LogObjectiveType.SKILL_CLOG ? com.randommaxing.engine.PointsEngine.SKILL_CLOG : com.randommaxing.engine.PointsEngine.LOG_OBJECTIVE,
			com.randommaxing.engine.PointsEngine.Source.CLOG,
			o.getType() == LogObjectiveType.SKILL_CLOG ? "Skilling clog" : "Collection Log objective");
		if (config.notifyOnComplete())
		{
			notifier.notify("Random Maxing: " + msg);
		}
		if (config.sound())
		{
			client.playSoundEffect(SoundEffectID.LEAGUE_TROPHY_DING);
		}

		if (wasPrimary)
		{
			ls.setPrimary(false);
			if (!config.skillObjectives())
			{
				newLogObjective(0);
			}
			else if (state.getCurrent() == null)
			{
				if (config.autoNext())
				{
					generateNext();
				}
				else
				{
					state.setAwaitingManual(true);
				}
			}
		}
		else if (o.getLinkedTo() != 0)
		{
			// Challenge: the skill objective may have been waiting on this.
			evaluate();
		}
		else if (config.autoNext() && (config.logMode() == LogMode.SECONDARY
			|| (config.logMode() != LogMode.INDEPENDENT && !config.skillObjectives())))
		{
			newLogObjective(0);
		}
		save();
		logs.save();
		panelDirty = true;
	}

	private void requestLogNew()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending || !logActive() || logs.getState().getCurrent() != null)
			{
				return;
			}
			long link = config.logMode() == LogMode.CHALLENGE && state.getCurrent() != null ? state.getCurrent().getAssignedAt() : 0;
			if (!newLogObjective(link))
			{
				chat("No Collection Log objective fits your settings right now.");
			}
			logs.save();
			pushPanel();
		});
	}

	private void requestLogReroll()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending || !logActive() || logs.getState().getCurrent() == null)
			{
				return;
			}
			LogState ls = logs.getState();
			if (ls.getCurrent().getType() == LogObjectiveType.SKILL_CLOG && ls.isPrimary())
			{
				// A new skilling clog from the pathway (another skill or activity).
				LogEngine.reroll(ls);
				ls.setPrimary(false);
				generateNext();
				logs.save();
				save();
				pushPanel();
				return;
			}
			long link = ls.getCurrent().getLinkedTo();
			LogEngine.reroll(ls);
			if (!newLogObjective(link))
			{
				if (ls.isPrimary())
				{
					ls.setPrimary(false);
					ensureObjective();
				}
				chat("No other Collection Log objective fits your settings right now.");
			}
			else if (ls.isPrimary())
			{
				ls.getCurrent().setLinkedTo(0);
			}
			// A rerolled Challenge part leaves its skill objective free to finish if its XP is done.
			if (state.getCurrent() != null)
			{
				evaluate();
			}
			logs.save();
			save();
			pushPanel();
		});
	}

	private boolean allPagesSynced()
	{
		for (com.randommaxing.clog.LogPage p : logs.getStructure().getPages())
		{
			if (!p.getItems().isEmpty() && !LogTracker.isSynced(logs.getState(), p))
			{
				return false;
			}
		}
		return true;
	}

	private void requestFullSync()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending || !logActive() || logs.getStructure() == null)
			{
				return;
			}
			fullSyncArmed = true;
			sendChat("Collection Log sync: open your Collection Log and click each page (or the WikiSync button, if you have that plugin, to record everything at once).");
			pushPanel();
		});
	}

	private void requestLogReset()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending || logs.getState() == null)
			{
				return;
			}
			logs.reset();
			pendingLogNews.clear();
			ensureObjective();
			ensureLogObjective();
			logs.save();
			pushPanel();
		});
	}

	private LogPanelData buildLogData()
	{
		if (!logActive())
		{
			return LogPanelData.disabled(config.skillObjectives());
		}
		LogState ls = logs.getState();
		LogState copy = gson.fromJson(gson.toJson(ls), LogState.class);
		LogProgress progress = ls.getCurrent() == null || logs.getStructure() == null ? null
			: LogEngine.progress(ls.getCurrent(), logs.getStructure(), ls);
		boolean held = state.getCurrent() != null && state.getCurrent().isComplete(xp) && challengeHold(state.getCurrent());
		LogPanelData d = new LogPanelData(true, config.logMode(), config.skillObjectives(), logs.getStructure(), copy, progress, held,
			logs.newItemOption(), fullSyncArmed);
		d.petsRequired = config.skillClogPets();
		d.rareRequired = config.skillClogRare();
		if (copy.getCurrent() != null && copy.getCurrent().hasXpBackup())
		{
			d.backupXpNow = xp.getOrDefault(Skill.valueOf(copy.getCurrent().getSkill()), 0);
		}
		return d;
	}

	// ---------------------------------------------------------------- panel

	/** Pathway information for the panel: status line, settings, normalized progress. */
	private PathPanelData buildPathData()
	{
		PathwaySettings ps = buildPathwaySettings();
		long now = System.currentTimeMillis();
		PathwayId active = PathwayId.fromId(state.getActivePathway());
		String status = active == null ? null : pathwayEngine.status(active, ps, xp, state, now);

		Map<PathwayId, List<String>> summaries = new EnumMap<>(PathwayId.class);
		for (PathwayId id : PathwayId.selectable())
		{
			summaries.put(id, PathwayInfo.settingsSummary(id, ps));
		}
		Map<Skill, Double> normalized = new EnumMap<>(Skill.class);
		for (Skill s : Skills.TRAINABLE)
		{
			int start = ps.baseline == BaselineMode.LEVEL_ONE ? 0 : state.getBaselineXp().getOrDefault(s.name(), Skills.xp(xp, s));
			normalized.put(s, PathwayContext.normalized(Skills.xp(xp, s), start));
		}
		PathPanelData data = new PathPanelData(state.getActivePathway(), status, summaries, normalized);
		data.setup = currentPathSetup();
		data.options.put("mode", config.mode());
		data.options.put("difficulty", config.difficulty());
		data.options.put("pathwayKind", config.pathwayKind());
		data.options.put("levelScaledXp", config.levelScaledXp());
		data.options.put("minXp", config.minXp());
		data.options.put("maxXp", config.maxXp());
		data.options.put("minLevels", config.minLevels());
		data.options.put("maxLevels", config.maxLevels());
		data.options.put("fixedIncrement", config.fixedIncrement());
		data.options.put("fixedLevels", config.fixedLevels());
		data.options.put("xpTable", config.xpTable());
		data.options.put("pathwayDifficulty", config.pathwayDifficulty());
		data.options.put("skillsPerAssignment", config.skillsPerAssignment());
		data.options.put("multiSkillCount", config.multiSkillCount());
		data.options.put("skillClogScope", config.skillClogScope());
		data.options.put("skillClogPets", config.skillClogPets());
		data.options.put("skillClogRare", config.skillClogRare());
		return data;
	}

	private com.randommaxing.ui.PathSetup currentPathSetup()
	{
		com.randommaxing.ui.PathSetup setup = new com.randommaxing.ui.PathSetup();
		setup.includeCombat = config.includeCombat();
		setup.skills.clear();
		for (Skill s : Skills.TRAINABLE)
		{
			String v = configManager.getConfiguration(RandomMaxingConfig.GROUP, RandomMaxingConfig.SKILL_KEY_PREFIX + s.getName());
			if (v == null || Boolean.parseBoolean(v))
			{
				setup.skills.add(s);
			}
		}
		setup.maxed = config.maxedSkills();
		setup.maxedChosen = SkillOption.toSkills(config.maxedChosen());
		setup.clogMaxed = config.clogMaxed();
		setup.clogChosen = SkillOption.toSkills(config.clogMaxedChosen());
		return setup;
	}

	/** Builds an immutable snapshot on the client thread and hands it to Swing. */
	private void pushPanel()
	{
		panelDirty = false;
		RandomMaxingPanel p = panel;
		if (p == null)
		{
			return;
		}
		PanelSnapshot snap;
		if (state == null)
		{
			snap = PanelSnapshot.loggedOut();
		}
		else
		{
			// Deep copy via JSON so Swing never reads objects the client thread is mutating.
			ProgressionState copy = gson.fromJson(gson.toJson(state), ProgressionState.class);
			long liveMillis = 0;
			if (activeSince > 0 && state.getCurrent() != null)
			{
				liveMillis = System.currentTimeMillis() - activeSince;
			}
			Set<Skill> enabled = enabledSkills();
			// Nothing assigned, not held for manual mode, not maxed: the pool is empty for this system.
			boolean noneEligible = state.getCurrent() == null && !state.isAwaitingManual()
				&& !journeyOver() && config.skillObjectives()
				&& !(logActive() && logs.getState().isPrimary());
			snap = new PanelSnapshot(new EnumMap<>(xp), copy, liveMillis, enabled, noneEligible,
				config.autoNext(), journeyOver(), buildPathData(), config.showXpRate(), buildLogData());
			snap.clogDone = clogDone();
			{
				com.randommaxing.ui.FirstRun f = new com.randommaxing.ui.FirstRun();
				f.pathway = copy.getActivePathway();
				f.setup = currentPathSetup();
				f.collectionLog = config.collectionLog();
				f.notify = config.notifyOnComplete();
				f.chatMessage = config.chatMessage();
				f.sound = config.sound();
				f.progressBox = config.bonusOverlay();
				f.logMode = config.logMode();
				f.markPages = config.markUnsyncedPages();
				f.clogScope = config.skillClogScope();
				f.clogPets = config.skillClogPets();
				f.clogRare = config.skillClogRare();
				f.timedEnabled = config.bonusTimedEnabled();
				f.challengesEnabled = config.bonusChallengesEnabled();
				f.challengeFrequency = config.bonusChallengeFrequency();
				f.patches.put(com.randommaxing.bonus.RunType.HERB, config.bonusHerbPatches());
				f.patches.put(com.randommaxing.bonus.RunType.TREE, config.bonusTreePatches());
				f.patches.put(com.randommaxing.bonus.RunType.FRUIT_TREE, config.bonusFruitTreePatches());
				f.patches.put(com.randommaxing.bonus.RunType.BIRDHOUSE, config.bonusBirdhouses());
				f.bonusKinds = buildBonusSettings().kinds;
				snap.setupDraft = f;
				if (!copy.isSetupDone())
				{
					snap.firstRun = f;
				}
			}
			com.randommaxing.bonus.BonusSettings bs = buildBonusSettings();
			snap.bonus = bs.anyOn() && bonusCtl.getState() != null
				? new com.randommaxing.ui.BonusPanelData(true, bonusCtl.getState().copy(), System.currentTimeMillis(),
					com.randommaxing.engine.PointsEngine.BONUS, bs.timed, bs.challenges) : null;
			if (snap.bonus != null)
			{
				snap.bonus.settings = bs;
			}
		}
		if (snap.loggedIn && loadoutHost.loadouts() != null)
		{
			snap.loadouts = loadouts.getState().getLoadouts().stream().map(com.randommaxing.loadout.Loadout::copy).collect(Collectors.toList());
		}
		if (snap.loggedIn && harvest.getState() != null)
		{
			snap.harvest = harvest.getState().copy();
		}
		snap.xpBoxHidden = state != null && xpBoxHidden();
		snap.bonusBoxHidden = state != null && bonusBoxHidden();
		snap.xpBoxHiddenText = snap.xpBoxHidden ? com.randommaxing.bonus.BoxMenu.hiddenText(mainHidden.state(System.currentTimeMillis())) : null;
		snap.bonusBoxHiddenText = snap.bonusBoxHidden ? com.randommaxing.bonus.BoxMenu.hiddenText(bonusHidden.state(System.currentTimeMillis())) : null;
		snap.settings.putAll(panelSettings());
		snap.fine = fineOptions();
		SwingUtilities.invokeLater(() -> p.update(snap));
	}

}
