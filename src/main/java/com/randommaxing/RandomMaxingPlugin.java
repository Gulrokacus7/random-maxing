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

	private com.randommaxing.bonus.BonusOverlay bonusOverlay;

	/** A click inside the bonus box acknowledges it (stops the glow); the click doesn't reach the game. */
	private final net.runelite.client.input.MouseListener bonusBoxClick = new net.runelite.client.input.MouseAdapter()
	{
		@Override
		public java.awt.event.MouseEvent mousePressed(java.awt.event.MouseEvent e)
		{
			if (javax.swing.SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && bonusOverlay != null
				&& boxGlowing && bonusOverlay.getBounds() != null && bonusOverlay.getBounds().contains(e.getPoint()))
			{
				clientThread.invoke(RandomMaxingPlugin.this::acknowledgeBonus);
				e.consume();
			}
			return e;
		}
	};

	/** True only in the developer client (gradlew run / --developer-mode): test mode is offered there. */
	@Inject
	@javax.inject.Named("developerMode")
	private boolean developerMode;

	/** Test mode: progress runs on a copy that is never saved; fake XP is layered on top of the real XP. */
	private boolean testMode;
	private ProgressionState realState;
	private final Map<Skill, Integer> testXp = new EnumMap<>(Skill.class);

	private com.randommaxing.clog.UnsyncedPagesOverlay unsyncedOverlay;

	/** Random Roll: the original generator, used unchanged. */
	private final ObjectiveGenerator generator = new ObjectiveGenerator(new SecureRandom());
	/** Progression Pathways. */
	private final PathwayEngine pathwayEngine = new PathwayEngine(new SecureRandom());
	/** Cached pathway previews; recomputed when progress or settings change. */
	private Map<PathwayId, List<List<Skill>>> previewCache;
	private String previewKey;
	private int configVersion;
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
	/** Set only while generating an objective for a skill bought with points. */
	private Skill forcedSkill;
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
		migrateBonusSwitches();
		unsyncedOverlay = new com.randommaxing.clog.UnsyncedPagesOverlay(client, () -> logs.getStructure(), () -> logs.getState(),
			() -> config.collectionLog() && config.markUnsyncedPages());
		overlayManager.add(unsyncedOverlay);
		bonusOverlay = new com.randommaxing.bonus.BonusOverlay(this::bonusBoxView);
		overlayManager.add(bonusOverlay);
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
		panel.setHuntAction(this::requestHunt);
		panel.setOptionalAction(this::requestOptional);
		panel.setPatchCountAction(this::requestPatchCount);
		panel.setStartRuns(this::requestStartRuns);
		panel.setPathSetupHandler(this::applyPathSetup);
		panel.setPathOptionHandler(this::applyPathOption);
		panel.setFirstRunHandler(this::applyFirstRun);
		panel.setIncludeClogMaxed(this::includeClogMaxed);
		panel.setFullReset(this::requestFullReset);
		panel.setTestActions(new TestControls());
		panel.setPointsActions(new com.randommaxing.ui.PointsActions()
		{
			@Override
			public void skip()
			{
				requestPaidSkip();
			}

			@Override
			public void chooseNext(Skill skill)
			{
				requestChooseNext(skill);
			}

			@Override
			public void buy(com.randommaxing.engine.PointsEngine.Unlock unlock)
			{
				requestBuyUnlock(unlock);
			}
		});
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
			pushPanel();
		});
		log.debug("Random Maxing started");
	}

	@Override
	protected void shutDown()
	{
		endTest();
		overlayManager.remove(unsyncedOverlay);
		overlayManager.remove(bonusOverlay);
		mouseManager.unregisterMouseListener(bonusBoxClick);
		flushActiveTime();
		save();
		logs.unload();
		bonusCtl.unload();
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
				flushActiveTime();
				activeSince = 0;
				save();
				logs.save();
				bonusCtl.save();
				break;
			case LOGIN_SCREEN:
				boxHiddenUntilLogin = false;
				boxHiddenArea = null;
				endTest();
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
		if (boxHiddenArea != null && !boxHiddenArea.equals(areaKey()))
		{
			boxHiddenArea = null;
		}
		if (loginPending)
		{
			tryLoadProfile();
		}
		if (state != null && !loginPending)
		{
			logTick();
			bonusTick();
		}
		// Refresh every ~30s anyway so the time-on-objective display keeps moving.
		if (panelDirty || (state != null && ++tickCounter % 50 == 0))
		{
			pushPanel();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Skill skill = event.getSkill();
		if ("OVERALL".equals(skill.name()))
		{
			return;
		}
		Integer before = xp.put(skill, event.getXp() + testXp.getOrDefault(skill, 0));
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
		configVersion++;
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
			pushPanel();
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
			logs.load(key);
			bonusCtl.load(key);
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
		if (testMode || state == null || profileKey == null)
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
			state.getCurrent().addActiveMillis(now - activeSince);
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
		earnPoints(com.randommaxing.engine.PointsEngine.forObjective(state.getCurrentStreak()), "Objective (streak " + state.getCurrentStreak() + ")");
		// Random challenges roll for the new objective, on the next tick once it has been assigned.
		challengeRollPending = bonusActive();
		// Pathway objectives let their pathway update its memory (rotation, marathon, chapters...).
		PathwayId from = PathwayId.fromId(current.getPathway());
		if (from != null)
		{
			String news = pathwayEngine.onCompleted(from, current, buildPathwaySettings(), xp, state, now);
			if (news != null && (from == PathwayId.BOSS || from == PathwayId.SEASONAL))
			{
				earnPoints(com.randommaxing.engine.PointsEngine.PATHWAY_MILESTONE, from == PathwayId.BOSS ? "Boss defeated" : "Seasonal chapter");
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
		// A skill bought with points: this one objective only uses that skill.
		String chosen = state.getPoints().getChosenNext();
		forcedSkill = chosen == null ? null : Skill.valueOf(chosen);
		Objective next;
		try
		{
			next = pathway == null
				? generator.generate(buildSettings(), xp, state.getRecentSkills(), now)
				: pathwayEngine.generate(pathway, buildPathwaySettings(), xp, state, now);
		}
		finally
		{
			forcedSkill = null;
		}
		if (chosen != null)
		{
			state.getPoints().setChosenNext(null);
			if (next == null)
			{
				com.randommaxing.engine.PointsEngine.refund(state.getPoints(), com.randommaxing.engine.PointsEngine.CHOOSE_NEXT_COST, "Refund: " + Skill.valueOf(chosen).getName() + " not possible", now);
				chat(Skill.valueOf(chosen).getName() + " couldn't be assigned, so your points were refunded.");
				next = pathway == null
					? generator.generate(buildSettings(), xp, state.getRecentSkills(), now)
					: pathwayEngine.generate(pathway, buildPathwaySettings(), xp, state, now);
			}
		}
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

	private void earnPoints(int amount, String reason)
	{
		if (state == null || amount <= 0)
		{
			return;
		}
		com.randommaxing.engine.PointsEngine.earn(state.getPoints(), amount, reason, System.currentTimeMillis());
		chat(String.format("+%d points (%s). Balance: %,d.", amount, reason, state.getPoints().getBalance()));
		panelDirty = true;
	}

	/** Skip for points: a new objective, streak kept, no pathway skip penalty. */
	private void requestPaidSkip()
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending || state.getCurrent() == null)
			{
				return;
			}
			if (!com.randommaxing.engine.PointsEngine.spend(state.getPoints(), com.randommaxing.engine.PointsEngine.SKIP_COST, "Skip: " + state.getCurrent().getTitle(), System.currentTimeMillis()))
			{
				chat("Not enough points to skip (" + com.randommaxing.engine.PointsEngine.SKIP_COST + " needed).");
				return;
			}
			ProgressionService.paidSkip(state);
			generateNext();
			save();
			pushPanel();
		});
	}

	private void requestChooseNext(Skill skill)
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending || skill == null)
			{
				return;
			}
			if (state.getPoints().getChosenNext() != null)
			{
				chat("You've already chosen your next skill.");
				return;
			}
			if (!buildSettings().canAssign(skill, Skills.xp(xp, skill)))
			{
				chat(skill.getName() + " can't be assigned (disabled or maxed).");
				return;
			}
			if (!com.randommaxing.engine.PointsEngine.spend(state.getPoints(), com.randommaxing.engine.PointsEngine.CHOOSE_NEXT_COST, "Next skill: " + skill.getName(), System.currentTimeMillis()))
			{
				chat("Not enough points (" + com.randommaxing.engine.PointsEngine.CHOOSE_NEXT_COST + " needed).");
				return;
			}
			state.getPoints().setChosenNext(skill.name());
			chat("Your next objective will be " + skill.getName() + ".");
			if (state.getCurrent() == null && !state.isAwaitingManual())
			{
				ensureObjective();
			}
			save();
			pushPanel();
		});
	}

	private void requestBuyUnlock(com.randommaxing.engine.PointsEngine.Unlock unlock)
	{
		clientThread.invoke(() ->
		{
			if (state == null || loginPending)
			{
				return;
			}
			if (com.randommaxing.engine.PointsEngine.buy(state.getPoints(), unlock, System.currentTimeMillis()))
			{
				chat("Unlocked: " + unlock.getTitle() + ".");
			}
			else
			{
				chat("Can't unlock " + unlock.getTitle() + " (already owned or not enough points).");
			}
			save();
			pushPanel();
		});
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
			previewCache = null;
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
		previewCache = null;
		save();
		pushPanel();
	}

	// ---------------------------------------------------------------- test mode (developer client only)

	private void startTest()
	{
		if (!developerMode || testMode || state == null || loginPending)
		{
			return;
		}
		flushActiveTime();
		save();
		logs.save();
		bonusCtl.save();
		realState = state;
		state = gson.fromJson(gson.toJson(state), ProgressionState.class);
		logs.setSuspended(true);
		bonusCtl.setSuspended(true);
		testXp.clear();
		testMode = true;
		previewCache = null;
		chat("Test mode on. Nothing is saved until you leave it.");
		pushPanel();
	}

	/** Leaves test mode: removes fake XP and brings back the real progress, log and bonus data. */
	private void endTest()
	{
		if (!testMode)
		{
			return;
		}
		testMode = false;
		for (Map.Entry<Skill, Integer> e : testXp.entrySet())
		{
			xp.computeIfPresent(e.getKey(), (k, v) -> v - e.getValue());
		}
		testXp.clear();
		state = realState;
		realState = null;
		logs.setSuspended(false);
		bonusCtl.setSuspended(false);
		if (profileKey != null)
		{
			logs.load(profileKey);
			bonusCtl.load(profileKey);
		}
		pendingLogNews.clear();
		previewCache = null;
		logCountsDirty = true;
		chat("Test mode off. Your real progress is back.");
	}

	private void fakeXp(Skill s, int amount)
	{
		int now = xp.getOrDefault(s, 0);
		int add = Math.max(0, Math.min(amount, 200_000_000 - now));
		if (add == 0)
		{
			return;
		}
		xp.put(s, now + add);
		testXp.merge(s, add, Integer::sum);
	}

	private final class TestControls implements com.randommaxing.ui.TestActions
	{
		private void run(Runnable r)
		{
			clientThread.invoke(() ->
			{
				if (state == null || loginPending)
				{
					return;
				}
				r.run();
				pushPanel();
			});
		}

		private boolean inTest()
		{
			return testMode && state != null;
		}

		@Override
		public void start()
		{
			clientThread.invoke(RandomMaxingPlugin.this::startTest);
		}

		@Override
		public void stop()
		{
			run(RandomMaxingPlugin.this::endTest);
		}

		@Override
		public void give(Skill skill)
		{
			run(() ->
			{
				if (!inTest())
				{
					return;
				}
				long now = System.currentTimeMillis();
				forcedSkill = skill;
				Objective next;
				try
				{
					next = generator.generate(buildSettings(), xp, state.getRecentSkills(), now);
				}
				finally
				{
					forcedSkill = null;
				}
				if (next == null)
				{
					chat("Test: no objective possible for " + skill.getName() + " (already at its cap?).");
					return;
				}
				flushActiveTime();
				ProgressionService.assign(state, next);
				activeSince = System.currentTimeMillis();
				chat("Test objective: " + describe(next));
			});
		}

		@Override
		public void addXp(Skill skill, int amount)
		{
			run(() ->
			{
				if (!inTest())
				{
					return;
				}
				fakeXp(skill, amount);
				evaluate();
				if (logActive() && logs.getState() != null && backupReached(logs.getState().getCurrent()))
				{
					evaluateLog();
				}
			});
		}

		@Override
		public void finish()
		{
			run(() ->
			{
				if (!inTest())
				{
					return;
				}
				LogObjective lo = logActive() && logs.getState() != null ? logs.getState().getCurrent() : null;
				if (state.getCurrent() == null && lo != null && lo.hasXpBackup())
				{
					// CLog Based Skilling (XP backup): finish it through its backup XP.
					Skill s = Skill.valueOf(lo.getSkill());
					fakeXp(s, lo.getBackupTargetXp() - xp.getOrDefault(s, 0));
					evaluateLog();
					return;
				}
				if (state.getCurrent() == null)
				{
					return;
				}
				for (com.randommaxing.model.ObjectiveTask t : state.getCurrent().getTasks())
				{
					fakeXp(t.getSkill(), t.getTargetXp() - xp.getOrDefault(t.getSkill(), 0));
				}
				evaluate();
			});
		}

		@Override
		public void max(Skill skill)
		{
			run(() ->
			{
				if (!inTest())
				{
					return;
				}
				fakeXp(skill, net.runelite.api.Experience.getXpForLevel(99) - xp.getOrDefault(skill, 0));
				evaluate();
				previewCache = null;
			});
		}

		@Override
		public void clog()
		{
			run(() ->
			{
				if (!inTest() || !logActive() || logs.getState() == null || logs.getState().getCurrent() == null)
				{
					chat("Test: there's no Collection Log goal to fake an item for.");
					return;
				}
				java.util.List<Integer> items = new java.util.ArrayList<>(LogEngine.scope(logs.getState().getCurrent(), logs.getStructure()));
				Integer pick = null;
				if (items != null)
				{
					for (Integer id : items)
					{
						if (!logs.getState().getObtained().containsKey(id))
						{
							pick = id;
							break;
						}
					}
				}
				if (pick == null)
				{
					chat("Test: this Collection Log goal has no single missing item to fake.");
					return;
				}
				onLogItemAnnounced(itemManager.getItemComposition(pick).getName());
			});
		}

		@Override
		public void bonus()
		{
			run(() ->
			{
				if (!inTest() || !buildBonusSettings().challenges)
				{
					chat("Test: turn on Random challenges in the settings first.");
					return;
				}
				com.randommaxing.bonus.BonusState st = bonusCtl.getState();
				if (st.getCurrent() != null && st.getCurrent().getCategory() == com.randommaxing.bonus.BonusCategory.CHALLENGE)
				{
					com.randommaxing.bonus.BonusEngine.clearCurrent(st);
				}
				st.getQueue().removeIf(x -> x.getCategory() == com.randommaxing.bonus.BonusCategory.CHALLENGE);
				com.randommaxing.bonus.BonusSettings s = buildBonusSettings();
				s.chance = 100;
				s.between = true;
				s.cooldownMinutes = 0;
				com.randommaxing.bonus.BonusObjective b = bonusEngine.rollChallenge(com.randommaxing.bonus.BonusTrigger.BETWEEN, s, st, xp,
					com.randommaxing.engine.SkillSelector.eligible(buildSettings(), xp), questReader::eligible,
					System.currentTimeMillis(), mainKey(), bonusCtl.getSessionIgnored());
				chat(b == null ? "Test: no challenge could be offered (check which kinds are on; quests need one you qualify for)."
					: "Test challenge: " + b.getTitle());
				refreshBonus();
			});
		}

		@Override
		public void runsReady()
		{
			run(() ->
			{
				if (!inTest() || !buildBonusSettings().timed)
				{
					chat("Test: turn on Timed activities in the settings first.");
					return;
				}
				com.randommaxing.bonus.BonusState st = bonusCtl.getState();
				long now = System.currentTimeMillis();
				for (com.randommaxing.bonus.RunType t : com.randommaxing.bonus.RunType.values())
				{
					long cycle = com.randommaxing.bonus.TimedActivities.cycleMs(st, t);
					st.getPlantedAt().put(t.name(), now - cycle);
					st.getReadyAt().put(t.name(), now - 1);
					st.getReadyOffered().remove(t.name());
					st.getSnoozedUntil().remove(t.name());
				}
				chat("Test: every run is now ready (fake timers, not saved).");
				refreshBonus();
			});
		}
	}

	/**
	 * Reset plugin: every Random Maxing setting back to its default, and the saved progress,
	 * Collection Log tracking and bonus timers of every account removed. The setup card shows again.
	 */
	private void requestFullReset()
	{
		clientThread.invoke(this::endTest);
		String g = RandomMaxingConfig.GROUP;
		for (net.runelite.client.config.ConfigItemDescriptor item : configManager.getConfigDescriptor(config).getItems())
		{
			configManager.unsetConfiguration(g, item.getItem().keyName());
		}
		for (net.runelite.client.config.RuneScapeProfile p : configManager.getRSProfiles())
		{
			for (String key : new String[]{STATE_KEY, LogController.STATE_KEY, "bonus"})
			{
				configManager.unsetConfiguration(g, p.getKey(), key);
			}
		}
		log.debug("Random Maxing: plugin reset (settings and every account's data)");
		requestReset();
	}

	private void requestReset()
	{
		clientThread.invoke(() ->
		{
			endTest();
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
		if (forcedSkill != null && (testMode || s.enabledSkills.contains(forcedSkill)))
		{
			s.enabledSkills = EnumSet.of(forcedSkill);
		}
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
				case FARM_AND_BIRDHOUSE: on = config.bonusFarmAndBirdhouse(); break;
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
		b.burstSize = config.bonusBurstSize();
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
		if (shown != null)
		{
			String msg = shown.getCategory().getLabel() + ": " + shown.getTitle();
			chat("Bonus objective · " + msg);
			if (config.notifyOnComplete() && shown.getCategory() == com.randommaxing.bonus.BonusCategory.TIMED)
			{
				notifier.notify("Random Maxing: " + msg);
			}
		}
		if (shown != null || queued != st.getQueue().size())
		{
			bonusCtl.save();
			panelDirty = true;
		}
	}

	private void onBonusPlant(com.randommaxing.bonus.RunType.Planting p)
	{
		com.randommaxing.bonus.BonusEngine.onPlant(bonusCtl.getState(), p.type, p.item, System.currentTimeMillis(),
			buildBonusSettings().groupingMs());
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
			earnPoints(com.randommaxing.engine.PointsEngine.forBonus(state.getPoints()), "Bonus: " + b.getTitle());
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

	/** Box hidden by its right-click menu: until you leave this area / until you log out. */
	private String boxHiddenArea;
	private boolean boxHiddenUntilLogin;
	private long boxHiddenUntil;
	/** Last tick you hit or were hit (the box hides in combat). */
	private int lastCombatTick = -100;
	/** The bonus in the box is glowing (read by the mouse listener, off the client thread). */
	private volatile boolean boxGlowing;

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
		com.randommaxing.bonus.BonusOverlay.View v = buildBoxView();
		boxGlowing = v != null && v.glowing();
		return v;
	}

	private com.randommaxing.bonus.BonusOverlay.View buildBoxView()
	{
		if (!config.bonusOverlay() || state == null || loginPending || boxHiddenUntilLogin || boxHiddenArea != null
			|| System.currentTimeMillis() < boxHiddenUntil)
		{
			return null;
		}
		if (client.getTickCount() - lastCombatTick < 8)
		{
			return null; // in combat
		}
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
		com.randommaxing.bonus.BonusObjective b = bonusActive() && bonusCtl.getState() != null ? bonusCtl.getState().getCurrent() : null;
		if (b != null)
		{
			category = b.getCategory().getLabel();
			title = b.getTitle();
			progress = b.progressText(xp);
			ack = b.getId() != null && b.getId().equals(bonusCtl.getState().getAcknowledgedId());
		}
		if (mainTitle == null && category == null)
		{
			return null;
		}
		com.randommaxing.bonus.BonusOverlay.View view = new com.randommaxing.bonus.BonusOverlay.View(mainTitle, mainProgress, fraction,
			icons, category, title, progress, ack);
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
	public void onOverlayMenuClicked(net.runelite.client.events.OverlayMenuClicked e)
	{
		if (e.getOverlay() != bonusOverlay)
		{
			return;
		}
		String option = e.getEntry().getOption();
		if (option.startsWith(com.randommaxing.bonus.BonusOverlay.HIDE_FOR))
		{
			int minutes = Integer.parseInt(option.replaceAll("\\D", ""));
			boxHiddenUntil = System.currentTimeMillis() + minutes * 60_000L;
		}
		else if (com.randommaxing.bonus.BonusOverlay.HIDE_AREA.equals(option))
		{
			boxHiddenArea = areaKey();
		}
		else if (com.randommaxing.bonus.BonusOverlay.HIDE_LOGIN.equals(option))
		{
			boxHiddenUntilLogin = true;
		}
		else if (com.randommaxing.bonus.BonusOverlay.HIDE.equals(option))
		{
			configManager.setConfiguration(RandomMaxingConfig.GROUP, "bonusOverlay", false);
			chat("Progress box hidden. Turn it back on with \"Progress box in game\" in the settings.");
		}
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
		if (!bonusActive() || bonusCtl.getState() == null || bonusCtl.getState().getCurrent() == null)
		{
			return;
		}
		bonusCtl.getState().getCurrent().ensureId();
		bonusCtl.getState().setAcknowledgedId(bonusCtl.getState().getCurrent().getId());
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

	private void requestBonusAction(com.randommaxing.bonus.BonusAction action)
	{
		clientThread.invoke(() ->
		{
			if (!bonusActive() || bonusCtl.getState().getCurrent() == null)
			{
				return;
			}
			if (com.randommaxing.bonus.BonusEngine.act(action, bonusCtl.getState(), System.currentTimeMillis(), mainKey(),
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
			previewCache = null;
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

	/** Pathway information for the panel: status line, previews, settings, normalized progress. */
	private PathPanelData buildPathData()
	{
		PathwaySettings ps = buildPathwaySettings();
		long now = System.currentTimeMillis();
		PathwayId active = PathwayId.fromId(state.getActivePathway());
		String status = active == null ? null : pathwayEngine.status(active, ps, xp, state, now);

		String key = state.getTotalCompleted() + "|" + state.getRerolls() + "|" + state.getReplaced() + "|" + configVersion
			+ "|" + (state.getCurrent() == null ? 0 : state.getCurrent().getAssignedAt());
		if (previewCache == null || !key.equals(previewKey))
		{
			Map<PathwayId, List<List<Skill>>> previews = new EnumMap<>(PathwayId.class);
			for (PathwayId id : PathwayId.selectable())
			{
				previews.put(id, PathwayEngine.preview(id, ps, xp, state, 6, id.ordinal() * 7919L + state.getTotalCompleted()));
			}
			previewCache = previews;
			previewKey = key;
		}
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
		PathPanelData data = new PathPanelData(state.getActivePathway(), status, previewCache, summaries, normalized);
		data.setup = currentPathSetup();
		data.options.put("mode", config.mode());
		data.options.put("difficulty", config.difficulty());
		data.options.put("pathwayKind", config.pathwayKind());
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
			snap.testMode = !developerMode ? 0 : testMode ? 2 : 1;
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
					com.randommaxing.engine.PointsEngine.forBonus(state.getPoints()), bs.timed, bs.challenges) : null;
		}
		SwingUtilities.invokeLater(() -> p.update(snap));
	}

}
