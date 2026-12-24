# Random Maxing: systems and build

Developer notes on how each system works. Written 2026-12-17 for version 1.3.1; some details may lag behind the code.

## Build

| | |
|---|---|
| Plugin | `com.randommaxing.RandomMaxingPlugin`, display name "Random Maxing" |
| Toolchain | Java 11, Gradle 8.10 wrapper, Lombok |
| RuneLite | `net.runelite:client` `latest.release` (1.13.10 when last resolved) |
| Size | 118 source files, ~25,500 lines; 20 test files, ~6,000 lines |
| Tests | 250, all passing: PathwayTest 39, BonusTest 40, ActivityMonitorTest 19, ActivityAlertsUiTest 6, LoadoutTest 30, CollectionLogTest 28, ObjectiveGeneratorTest 17, XpScalingTest 16, ProgressionTest 10, FarmContractTest 12, GuildPatchesTest 6, HarvestTrackerTest 5, XpTableTest 5, PointsTest 4, LevelScalingTest 3, SettingsViewTest 4, XpRateTest 3, ClogSheetTest 2, RandomRollGoldenTest 1 |
| Settings | 138 options, all on the panel's Settings or Paths tab or set by the plugin, and hidden on RuneLite's page. That page only has a note and a link that opens the Settings tab (`settingsNote`, `openSettingsTab`). The 56 options with a `section` are listed under **Advanced** at the bottom of the Settings tab, built from RuneLite's config descriptor (`FineOption`, `SettingsView.FINE`) |
| Run | `./gradlew run` starts a dev client; `./gradlew test` runs the suite |

Packages:

| Package | Files | Role |
|---|---|---|
| (root) | 4 | Plugin, config, `MaxedSkills`, `SkillOption` |
| `engine` | 13 | Random Roll generator, skill selection, progression bookkeeping, XP/hr |
| `pathway` | 14 | Pathway engine, the 12 pathways (plus 6 retired), objective sizing |
| `model` | 7 | Saved state: objectives, tasks, history, per-pathway memory |
| `clog` | 17 | Collection Log structure, tracking, sync, objectives, skill links |
| `bonus` | 20 | Bonus objectives: timed activities, farming contracts, random challenges, quest eligibility, planting detection, the game boxes |
| `loadout` | 10 | Bank loadouts: saved items, what they're for, the dice tab in the bank |
| `harvest` | 3 | Counts what you harvest. Crops: inventory gains in the same tick as Farming XP. Herbs going into an open herb sack: one per XP drop at a herb patch, told apart by XP (the last herb also pays the planting XP). Birdhouses: the game's message |
| `ui` | 24 | Side panel (Home, Paths, Log, Stats and Settings tabs) and the setup window |

Logic and RuneLite are kept apart. Every engine (`ObjectiveGenerator`, `PathwayEngine`, `LogEngine`/`LogTracker`, `BonusEngine`) is plain Java that takes settings snapshots and returns results, which is why it can be tested without a game client. Only the plugin and the `*Controller` classes touch the client, config manager or events.

## 1. Skill objectives

An objective has one or more tasks (skill, start XP, target XP, optional target level) and a required count (for "any 2 of these" challenges). Completion is checked on every `StatChanged`. Progress and time on objective come from the same XP map. XP/hr only counts XP gained while logged in with the plugin on: XP from another client or mobile counts as progress, not towards the rate.

**Random Roll** (the original system) lives in `ObjectiveGenerator`. Modes: XP range, fixed XP, levels, milestones, mixed, with optional challenges (XP in 2 or 3 skills, 1 level in any 2, milestone). `RandomRollGoldenTest` locks its exact output for a fixed seed, so later changes can't alter it unnoticed.

**Combat skills** are optional: with "Include combat skills" off (the default), Attack, Strength, Defence, Hitpoints, Ranged and Magic are never assigned, whatever their checkboxes say. Prayer and Slayer are always treated as normal skills. Overall progress still counts all 24. Setup's Skills step shows every skill's checkbox (combat ones greyed out while combat is off) and saves them to the same Enabled skills keys. The skill checkboxes and the 99s settings are on the panel's Settings tab. The setup's Ready step also sets the progress box, chat message, desktop notification and sound.

**Skill selection** (`SkillSelector`): enabled skills, no repeats in a row, repeat cooldown, per-skill weights, optional "favor low skills". If the rules leave too few skills they relax step by step instead of failing.

**Maxed skills** (new). Setting: Off / All maxed skills / Only the chosen skills. A skill at 99 that is allowed stays eligible until 200M. Its tasks are always XP tasks capped at 200M; level and milestone objectives switch to XP for it, and level challenges leave it out. The journey only ends (and the panel only shows "maxed") when every skill is 99 and nothing allowed is left below 200M.

### Level-based sizes

**XP objective sizes (`engine/XpScaling`).** The one source of XP amounts for pathways and XP bursts. Progression strategies pick skills; `ObjectiveFactory` asks `XpScaling` how much, so every pathway gets the same sizes without its own copy of the rules.

| Level | Min | Max | | Virtual level (past 99) | Min | Max |
|---|---:|---:|---|---|---:|---:|
| 1–9 | 250 | 1,500 | | 99–101 | 25,000 | 300,000 |
| 10–19 | 500 | 3,000 | | 102–104 | 30,000 | 400,000 |
| 20–29 | 1,000 | 5,000 | | 105–109 | 40,000 | 500,000 |
| 30–39 | 1,500 | 10,000 | | 110–114 | 50,000 | 650,000 |
| 40–49 | 2,500 | 20,000 | | 115–119 | 60,000 | 800,000 |
| 50–59 | 4,000 | 35,000 | | 120–126 | 75,000 | 1,000,000 |
| 60–69 | 6,000 | 60,000 | | | | |
| 70–74 | 8,000 | 85,000 | | | | |
| 75–79 | 10,000 | 110,000 | | | | |
| 80–84 | 12,500 | 140,000 | | | | |
| 85–89 | 15,000 | 175,000 | | | | |
| 90–94 | 20,000 | 215,000 | | | | |
| 95–98 | 25,000 | 250,000 | | | | |

- The level comes from current XP (virtual level from `Experience.getLevelForXp` past 99). The built-in tables are the arrays at the top of `XpScaling`; rebalancing means editing them only. Players can set their own `XpTable` (config `xpTable`, text like `10-19: 500-3000` per line; empty = built-in) with **Edit XP table** on the Settings or Paths tab: change the numbers, copy the table as text, paste one, or go back to the default. A pasted table must cover levels 1-126 without gaps; otherwise it is refused with the reason. The post-99 numbers are a first guess to tune after play.
- One target per objective, drawn from a triangular spread peaking at 35% of the range (`PEAK`), rounded to 50 / 250 / 500 by size. u=0 gives the minimum, u=1 the maximum. A draw within 3% of the previous one is drawn again once.
- Size multipliers (pathway difficulty, Boss mode, Rogue) scale the range before the draw. Then the caps: below 99, at most the XP left to 99 (the whole remainder when it is under the minimum); from 99, at most the XP left to 200M; at 200M nothing (0), and such skills are never picked (`canAssign`). Objectives aren't stopped at the next level, and the amount is fixed when made.
- Applies to the pathways' Random XP range and Multi-skill XP kinds, and to every maxed-skill XP objective in pathways. Fixed XP stays your fixed amount. Level and milestone kinds are unchanged. With the setting off, pathways use Minimum/Maximum XP as before.
- **XP bursts** use the same range with the top cut to `burstSize` percent (config "XP burst size", default 25; the minimum stays), and the same caps. They draw from the challenge roller's own `XpScaling` and random source, separate from main objectives. A skill at 200M gets no burst. This replaces the old XP burst minimum/maximum settings.
- **Random Roll sizes** (`Difficulty`): Easy, Medium, Hard, Extreme, your own range, or "By level", which draws the XP amounts again from the XP table after the generator is done (`RandomRollSizes`). The Paths tab shows each choice with its real amounts.
- **The Random Roll generator is unchanged.** It still uses your range and the older `LevelScaling` bands (×0.04 at 1–19 up to full from 65) when the setting is on; RandomRollGoldenTest still holds its exact output.
- **Saved data.** Objectives store absolute target XP, so active objectives made with the old sizes load and finish exactly as they were. Nothing is migrated.

Progress always compares total XP with the target, so XP from any source counts (quests, lamps, offline gains).

## 2. Progression Pathways

`PathwayEngine` builds a context (eligible skills, baseline XP, recent skills, the pathway's saved memory), asks the pathway which skills come next, and `ObjectiveFactory` turns that into amounts using the pathway objective settings and difficulty. Each pathway keeps its own memory, so switching away and back resumes where it was.

13 pathways: Harmonized, Next Level, Skill Rotation, Skill Marathon, Dependency, Rogue, Weighted Random, Reverse Maxing, Level Brackets, Boss Mode, CLog Based Skilling, Mix of All, Seasonal Journey.

**Next Level** takes the skill with the least XP to its next level (`Selection.oneLevel`: the target is always one level, size settings don't apply). The repeat rules still hold, 99s only come up when nothing else is left, and rerolled skills are passed over until an objective is finished (`PathwayData.skipped`).

**Merged on 2026-12-17.** Six overlapping pathways are retired. They stay in the code, so old saves, history and Seasonal Journey's first chapter (which runs on Catch-Up) still work, but they aren't listed, picked or used by Mix of All. Anyone following one is moved on login, with a chat message:

- Pure Chaos, Milestones, Random Duos and Random Trios go to Random Roll. Their behavior is still available on the free-pick pathways through "Skills per assignment" (2 or 3) and the "Next milestone" objective type.
- Catch-Up goes to Harmonized.
- Completionist goes to Level Brackets.

The two newest pathways:

- **CLog Based Skilling.** Each objective is a Collection Log goal with no XP: "obtain 1 new item from <activity>" for a skill that still has missing skilling clogs. The skill is weighted by the square root of how many items it's missing, so Sailing's long list doesn't drown everything out, and skills at 99 count. The activity is a random one of that skill's groups with something missing (activity page, skilling pets, or shared items such as Jeweller's chisel). Only that group's missing items count, so another item from a shared page like Miscellaneous doesn't. The goal runs as the main objective (a `SKILL_CLOG` Collection Log objective). Home shows the skill's missing items, and Reroll picks again. Without Collection Log tracking, or with nothing missing, it gives a random XP objective instead.
- **Mix of All.** Each objective is handed to a random mode: Random Roll (using its own settings) or any pathway. Settings let you limit it to ticked pathways and turn Random Roll off. The objective keeps the pathway that made it, so completions and skips update that pathway's memory (rotations, boss chains, chapters), and the tag reads "Mix: <mode>". Paths tab previews work for it.

**Paths tab editing.** A **Change path** button at the top opens the setup window in path mode (`SetupWizard.PATH_STEPS`: Objectives, Skills, Collection Log, Ready; no welcome or bonus steps). Its draft is `PanelSnapshot.setupDraft`, filled from the current settings on every panel update. On Switch the Collection Log choices are saved, then the usual switch dialog runs (save / keep / abandon); the same path just saves the setup. The active card shows its options as controls, saved at once through `applyPathOption`, which only accepts a fixed list of config keys (`PATH_OPTIONS`): Random Roll mode and difficulty; pathway objective type, difficulty and skills per objective (or multi-skill count); and for CLog Based Skilling the clog goal, pets and rare items (plus backup XP type and difficulty for the XP-backup variant). Other pathway rules live in RuneLite's settings. Changes apply from the next objective. The other modes are one-line rows that open to an explanation and a Follow button.

## 3. Collection Log

Optional and off by default. Separate from skill progress unless you choose a mode that combines them.

**Structure.** Read from the game cache at login: 5 tabs, 126 pages, 1,742 unique items. Matches the in-game total.

**Data sources:**

- Total and per-tab counts from varps (2943/2944 and the five tab pairs).
- New items from the chat message and the popup, de-duplicated.
- Page contents from the game's own item draw script whenever you open a page, including search results.
- **Per-page completed flags (new).** 126 varbits, one per page, sent at login without opening the log. Each one was matched to its page by hand and a test checks they're all distinct. A completed page counts all its items as obtained and as synced.
- Inventory pickups of log items, shown as unconfirmed until the game confirms them.
- **Whole-log rule.** Once the items recorded reach the game's own total (for example after the log's search has listed everything you own), every page counts as synced: anything not recorded is missing.

**Safety rules.** A sync can only add entries, never remove them. A sync is rejected if it would claim more items than the game's total, which protects against reading another player's log. "Sync entire log" is guided: you click through the pages. The plugin never sends game input.

**Objectives.** Types: any new item, several new items, new in a tab, new skilling item, new from a page, complete a page, complete a tab. Filters by tab, skilling pages and excluded pages. Page objectives need either a synced page or the completed flags (to know the page isn't finished). "Complete a page" needs the page synced, because it has to know exactly what's missing.

**Modes.** Independent (its own objective), Secondary goal (shown under the skill objective), Combined (sometimes replaces the next skill objective, chance in settings), Challenge (a skill objective isn't complete until its linked log part is).

**Skill links (information only).** Under the Home grid, the skill you're training lists its missing log items as icons. Sources: the wiki's Collection Log based skilling guide (35 activity pages), skilling pets, and single items on shared pages (for example Jeweller's chisel for Crafting, the fishing trophies, mining gloves, the evil chicken outfit, Pharaoh's sceptre). Pages that aren't synced show every item, with a note saying so. Each icon carries a corner dot (`ui/ClogIcon`): gold = needed for the skill's log, silver = optional (pets and rare items by default, or as marked with right-click Make optional / Make required).

## 4. Bonus objectives

Optional extras shown in their own card on Home. They never replace, delay or change the main objective. There are two separate systems, each off by default with its own master switch and settings section; either can be on without the other.

| | Timed activities | Random challenges |
|---|---|---|
| Kinds | Herb, tree, fruit tree and birdhouse runs; herb + birdhouse as one run (`bonusRunsTogether`, only with both on); Farming Guild contracts | Quests, raids, combat achievements, XP bursts |
| Offered when | A run you planted is grown. Every time: no roll, no cooldown, no link to the main objective | A roll when a main objective starts (rolled on the tick after it is assigned) or reaches halfway |
| Limits | Each crop is offered once (until snoozed or ignored) | One "how often" setting, 1 (rare) to 10 (often), sets the chance per roll (5% to 85%) and the cooldown after an offer or snooze (60 to 5 min); default 5 = 25% and 20 min, never the same kind twice in a row when another is possible, only one challenge at a time |
| Settings | `bonusTimedEnabled`, kind switches, patch and birdhouse counts (setup asks: tick the patches you use, from the OSRS Wiki lists; planting more than your number in one run saves the new number; 0 = learn: the first run asks for all your patches, counts them, and finishes 10 minutes after your last planting; later runs use the most you planted in one run), grouping window | `bonusChallengesEnabled`, kind switches, the two roll triggers, `bonusChallengeFrequency` (1-10), burst range |

**Code.** `TimedActivities` (timers, readiness, timed snooze), `RandomChallenges` (rolls, kind choice, repeat and cooldown rules), `QuestEligibility` (pure quest filter), `QuestReader` (RuneLite side of quests), `BonusEngine` (coordinates both: queue, progress, completion, the actions), `BonusController` (RuneLite side: saving, planting detection, the "until logout" set). All but the two RuneLite classes are plain Java and unit tested.

**Queue.** One bonus is the main one on show (`current`); the rest are in the queue. Timed activities in the queue are ready too, so they are shown beside it (`BonusState.open()`), each with its own progress, announcement, snooze and ignore; only challenges really wait. The bank's dice tab follows the main one. While something is open, the box also notes what comes up within `bonusSoonMinutes` (`TimedActivities.soon`, 0 = off). If herbs and birdhouses are timed together but one is already open alone, it becomes the combined run once the other is ready (`BonusEngine.joinRuns`). A contract's snooze ends when it is handed in. `GuildPatches` follows the picked Farming Guild patches from the same sightings as contracts (`contractTick`): one bonus lists the grown or dead ones, each is done once harvested, checked, cleared or seen freshly planted, and one that turns out not to be ready is dropped without paying. With `bonusGuildWithRuns` it is only offered while a run is open. The herb patch is left to herb runs. Bush, cactus and fruit tree have a choice (`bonusGuildRegrow`): due when all produce is back (regrow minutes and harvest stages are in `guild-crops.txt`) or only when newly grown; a partly picked one stays listed until it's empty. The big compost bin is a patch of type `COMPOST`. `bonusContractWithRuns` holds contracts back the same way. `BonusEngine.markDone` is the **I did this** button: it fills one part of a run and starts that timer only if no planting was seen. Timed activities wait ahead of challenges, and a waiting timed activity takes the slot from a challenge on show (the challenge waits with its progress kept), so a ready run is never stuck behind an old challenge. There is at most one challenge, and one that has waited 2 hours is dropped. A bonus whose kind or system is turned off is removed (its run can be offered again if turned back on). Plantings count towards a waiting run too, and a run finished while waiting still pays.

**Actions** (completing is detected from the game, never claimed by a button):

| | Timed activity | Random challenge | Points | Counts as |
|---|---|---|---|---|
| Complete | Plant the patches / fill the birdhouses | Raid or combat task message; a quest's state turning finished; XP for bursts | 15, once per bonus id | completed |
| Snooze | Hidden for one growth cycle of that crop, then offered again if still waiting. Timers untouched | Hidden; cooldown restarts and the same kind isn't drawn next | none | snoozed |
| Ignore until next objective (confirmed; no longer offered in the menus, kept for saves) | Hidden while the current main objective lasts; back on the next one if still ready. Timers untouched | That kind is left out while the current main objective lasts | none | ignored |
| Ignore until logout (confirmed) | Hidden for the rest of the session; back at the next login if still ready, without a new planting | That kind is left out for the rest of the session; not guaranteed on the next login | none | ignored |

The objective key for "next objective" is the main objective's `assignedAt` (or the log objective's in Collection Log modes). Ignore entries for an earlier objective are cleared on the next refresh. Dismissing no longer exists; old dismissal counts are kept and shown in Stats.

**Session boundary for "ignore until logout".** The set lives only in `BonusController` memory and is never saved. It is cleared when a profile is loaded (login), on the login screen (logout), on reset, and it can't outlive the plugin object, so disabling the plugin, a client restart or a crash all clear it. World hops and reconnects keep the same profile loaded, so they stay in the same session. Login offers wait until the profile is loaded (`loginPending`), and the queue/offered-crop bookkeeping stops the same run being offered twice across a logout and login.

**Timers.** A planting stores timestamps: `plantedAt`, `readyAt` (grown time) and `cycleMs` (one growth cycle of the slowest item). Growth times come from what was planted (herbs 80 min, oak 160 to magic 480, fruit trees 960, birdhouses 50), lined up to the account's farming ticks: crops grow on fixed ticks, so they are ready up to one tick before the full growth time. Plantings within the grouping window (default 30 min) are one run, ready with its slowest patch. With "Time herbs and birdhouses together" on, they come up as one run when both are ready, and neither comes up alone once both have a timer. The old setting (`bonusFarmAndBirdhouse`) is moved over once: both runs and the option turn on. Because only timestamps are stored, timers keep running while logged out and survive plugin and client restarts. A run is only known once the plugin sees it planted: plantings made without the plugin running are not invented, so the first reminder comes after one run done with the plugin on.

**Planting detection.** A seed or sapling leaving the inventory within 3 ticks of Farming XP, or the game's "You plant ... in the herb patch" message (de-duplicated). Birdhouses: the four Fossil Island birdhouse varps (1626-1629) changing to a seeded value.

**Quests.** `QuestReader` reads each quest's state with RuneLite's `Quest.getState` and its requirements from the game cache's quest table (`DBTableID.Quest`: required stats, required quests, quest points, combat level, members flag). `QuestEligibility` offers a quest only if it isn't finished, its requirements were read, every listed level is met with real (unboosted) levels, every prerequisite quest is known and finished, quest points and combat level are met, and (on a free world) it isn't members. If the table yields no requirements at all, the read is treated as failed and no quest is offered that session. Requirements the table doesn't list (items, kills, other unlocks) can't be checked. Nothing is downloaded.

**Time Tracking link.** RuneLite's Time Tracking plugin only saves raw patch readings, and the code that turns them into ready times is private to that plugin. A hub plugin can't call it without reflection, which the Plugin Hub rejects. So the timers are Random Maxing's own, based on what you plant. They use the farming tick offset Time Tracking saves for the account (`farmTickOffset`, `farmTickOffsetPrecision`), with the same tick maths, so ready times should match. Until Time Tracking has measured the offset, the full growth time is used, which can be up to one farming tick late (20 min for herbs) but never early.

**Saved data and migration.** Old saves load as before: the current bonus gets an id, the queue starts empty, and stats, timers and dismissal counts are kept. Settings: the old single `bonusEnabled` switch becomes both new switches (both on if it was on), once, and `bonusEnabled`/`bonusWhenReady` are removed. Kind switches, counts, chance and burst keys are unchanged (the chance default is now 25% for anyone who never set it).

**Never inside a raid:** while you are in an instanced area (raids, and other instances), no new bonus is shown and no challenge is rolled; whatever came due waits in the queue and comes up once you are out. Progress and completion (e.g. a raid bonus) still count inside.

**Half-done runs start over:** if a run on show (or waiting) is left unfinished and the crops you planted for it have grown again (one growth cycle after your last planting for that part, e.g. 50 min for birdhouses), that part's progress goes back to 0. Herbs and birdhouses in the combined run reset separately.

**Farming contracts** (`FarmContract`, `GuildCrops`, setting `bonusFarmContracts`, default off). Driven by what's really in the guild, not a timer:

- The contract comes from `FARMGUILD_CONTRACT_TYPE` (crop) and `FARMGUILD_CONTRACT_COMPLETE` (ready to hand in).
- Each of the 10 patches a contract can use is read from its varbit while you stand in the guild (region 4922, after 5 ticks so the area has loaded) and saved in `guildPatches`. Time Tracking's saved sightings (`timetracking.4922.<varbit>`) are used when they're newer.
- `guild-crops.txt` turns a varbit value into crop, state and stage. It was generated from RuneLite 1.13.10's Time Tracking code; a new crop in the game needs a new file.
- Growing crops are predicted with the account's farming tick offset.
- Steps: get, plant, clear (dead or finished crop in the way), cure, growing, harvest or check health, hand in. With two allotments the furthest along wins. If something else is still growing in the only patch, it waits for that crop instead of asking you to dig it up. Trees, bushes and cacti already checked don't count.
- One objective follows all the steps. It goes away while the crop grows, returns (and glows) when it's ready, and pays once, when the contract is handed in. If the next contract's crop is already grown, it comes up right after. Snooze is one hour.

**Editing timers.** The Settings tab's Edit menu per run: ready now, just did it, set time left (up to 48 h), clear. No points for edits; a run on show that is no longer ready goes away.

**Settings tab** (`SettingsView`). Shows the settings in `PanelSnapshot.settings`; changes go through `SettingsActions.set` to `applySetting`, which only accepts those keys. Those items are `hidden = true` in the config, so each setting is in one place.

**Bonus box and glow.** `bonusBox`: in the progress box (default), in its own box, or not shown. The own box is a second `BonusOverlay` named `RandomMaxingBonusBox`, so RuneLite saves its position separately; each box has its own hide state. `glowColor` (8 colors, gold by default) and `glowStrength` (Normal, Bright, Very bright: more rings and a pulsing background) apply to both.

**Game box** (`BonusOverlay`, setting `bonusOverlay` "Progress box", default on): top-left and movable. Shows the main objective (skill icons, title, XP or clog progress, bar, and icons of hunted clogs) and the bonus on show. A new bonus pulses until clicked; the click is caught by a RuneLite mouse listener only inside the box while it glows (it never reaches the game; the plugin sends no game input). The clicked bonus id is kept as `acknowledgedId` until you log out: an unfinished bonus glows again at the next login (world hops don't count). Shift+right-click menu (fixed overlay entries "Activity Alerts", "XP Tracker", "Both" (only with two boxes: show both; hide for 1 hour, until next login, or until I leave this area, where an area is an instance or one map region, checked every tick) and "Manage" on both boxes, from `BoxMenu.FIXED`; in `onMenuOpened` the plugin finds them by menu target, "Random Maxing" or "Random Maxing bonus", replaces the target with the state, adds one submenu each from `BoxMenu`, a plain-Java model that is unit tested, and adds one more top-level entry per open bonus, once, however many boxes are on screen). One submenu level only: a submenu inside a submenu crashes the client (the game asserts when it draws it; tested 2026-12-21), so each objective's entry holds flat actions. Words: Snooze = remind me later; Hide = take a box off the screen; Dismiss = stop reminding me about this objective. Activity Alerts (the bonus part: its own box, or its section of the progress box) and XP Tracker are hidden independently: "Hide for 1 hour", "Hide until next login" or "Hide until I leave this area" (an area is an instance or one map region), and when hidden just "Show <box>"; the state reads "hidden \u00b7 42m left". Each objective: Snooze 1 hour (`SNOOZE_HOUR`: every timed run, contract or patch group waits an hour; a challenge waits at least an hour), Skip this time (`SNOOZE`: one growth cycle; only for runs whose cycle is longer than an hour), Complete (runs, via `markDone`), Dismiss until logout (`IGNORE_FOR_SESSION`), Disable permanently\u2026 (`DISABLE`: asks, session-ignores, and sets the kind's config switch false, both kinds for a herb + birdhouse run; Settings > Bonus objectives turns it back on). `IGNORE_FOR_OBJECTIVE` stays in the engine for saves and tests but nothing offers it. Manage: Unsnooze all (if any timed snooze is running: clears `snoozedUntil`) and Settings\u2026. Hover icons: while the mouse is over an objective's rows the box draws a clock, a check (runs only) and "\u2026" on its title row (`BonusOverlay.Quick`); the plugin's mouse listener hit-tests them (left click, not Alt) and the tooltip goes through `TooltipManager`. "\u2026" opens a Swing popup with that objective's menu items. While a box is hidden the Home tab shows a "Show XP box" / "Show bonus box" button that clears the hide; its label says how long when short ("Show XP box (12m left)") and its tooltip always says why. It hides for about 5 seconds after any hitsplat on you or one of yours on what you're fighting. Hides are in memory only.

## 4b. Points

A score that only goes up; there is nothing to spend it on. Saved inside the account's progress, so a progress reset clears points too.

**Earning:**

| Source | Points |
|---|---|
| Objective completed | 10 |
| Streak milestone (by the streak the objective reaches; the biggest multiple wins) | 10th 50, 50th 150, 100th 250, 250th 350, 1000th 500 |
| Bonus objective | 15 |
| CLog Based Skilling goal | 25 |
| Other Collection Log objective | 10 |
| Boss defeated (Boss Mode) or Seasonal chapter finished | 100 |

**Tracked** (`PointsState`): the total (`earned`), points per source, per day (the last 31 days with points, by the computer's date), the best day, and the last 30 gains. Stats shows the total, today, the last 7 days, the best day, the next streak bonus, the sources and the 5 latest gains. Home shows the total and today's points.

**Older saves.** Points could be spent before. The score is everything ever earned, so spent points count again. Days and sources are filled in from the saved recent gains (`PointsEngine.upgrade`); the rest shows as "Earlier". The skip that kept the streak, choosing the next skill and the bigger-bonus unlock are gone; a reroll still resets the streak.

## 4c. Bank loadouts

| Class | Role |
|---|---|
| `Loadout`, `LoadoutItem`, `LoadoutState` | Saved data: name, items (id, name, amount, exact, note, spot, more spots for repeats), links, preferred, on/off, order |
| `LoadoutLinks` | What a loadout is for, as stable text keys (`SKILL:`, `BONUS:`, `ACTIVITY:`, `OBJECTIVE:`). The most specific match wins; a skill only counts for an XP burst |
| `LoadoutStock` | Which bank item stands for a loadout item |
| `LoadoutView` | What the open view holds: objective items, then a line and items for each open bonus, and which spot each gets. An item in several parts shows in each. A bonus without items still gets its line, unless none of the open ones has any. With two or more open, the button on the first line shows all of them or one at a time (`BankLoadoutTab.onlyBonus`, not saved) |
| `GearLayout` | Where imported gear, inventory and pouch runes go |
| `TabColumn` | Where the dice and the tag tabs go |
| `BankLoadoutTab` | The dice, setup mode and the view |
| `LoadoutController` | Saving and loading |

- **Setup mode:** one box per skill and bonus (`LoadoutState.box` / `makeBox`, found by link). The bank's item area is moved down on screen to make room. The tab follows the dragged item and works out the box or spot from the mouse when it is let go; `WidgetDrag` is only used to keep the drop from the game and Bank Tags.
- **Hidden items:** with no box open the bank's item area is hidden on screen, until **Show my bank** or another tab is clicked.
- **Dropping on the dice:** adds the item to the open box, else the one opened last this session, else the current objective's skill.
- **Importing:** `Loadout.importAt` puts items in their `GearLayout` places. Items in the way that aren't imported move below row 8 in the same arrangement; nothing is removed. Pouch runes get no amount, since what's in the pouch can't be counted as owned.
- **Duplicates:** `Loadout.duplicate` gives an item one more spot without changing its amount. Nothing is drawn over the items: no amounts, no missing marks.
- **Arranging:** `Loadout.moveTo` puts an item in any spot, swapping or inserting as the bank's own button is set. The first move fixes every item's spot; an item without one (-1) takes the first free spot. Several loadouts shown together each start on a new row. Works in an open box and in the normal view, where `LoadoutView.move` finds the loadout the item is from; items can't cross into another loadout's rows.
- **View:** it opens through `BankTagsPlugin.openTag` with a tag registered in memory and a `Layout` passed in, so Bank Tags shows real bank items and nothing is saved as a tag. The tag lets through exactly one bank item per loadout item: Bank Tags saves a layout when it finds items the layout lacks.
- **Bank Tag Layouts (hub plugin):** it puts the items of every tag in its own places, so its layout is switched off for our tag only (`banktaglayouts.layout_random maxing = DISABLED`, the mark its own menu leaves). Removed when the plugin stops.
- **Column:** the tag tabs are drawn one spot lower on screen. Bank Tags redraws them in their own places, which is how the tab knows to move them again. With no tag tabs the dice sits alone.
- **Remembered tab:** Bank Tags writes the last open tab to its own `tab` setting, ours included. The tab is reopened with our items when the bank opens, and the setting is cleared when the plugin stops if it holds ours.
- **Follows the objective:** the open view is worked out again each game tick and redrawn only when a spot changes, through the bank's own redraw script rather than by reopening the tag. A dragged item is put in its new place the moment it is let go.
- **Bonus items:** read from the live bonus state each time, never stored, so snoozed, ignored, waiting and finished bonuses have none. The loadout itself is always kept.
- **Without Bank Tags:** the dice says to turn it on. Loadouts can still be seen and edited from the Settings tab.

## 4d. Activity alerts

An idle alert of its own: a sound, a glow around the screen edges, or both, when an activity you picked stops. It doesn't use RuneLite's notification settings or its Idle Notifier plugin.

- **Switch:** "Activity alerts [ON/OFF]", the top row of the progress box. One click flips it (the plugin's mouse listener catches the click inside that row; it never reaches the game). The same switch is in the Settings tab. Saved in config `alertsOn` (default off). Only those two places write it: nothing turns it on or off by itself (`ActivityAlertsUiTest` checks the plugin writes it in one place). Off: no monitoring at all; the activity choices are kept.
- **Activities** (`AlertActivity`, config `alertActivities`, comma list; Mining, Fishing and Woodcutting on by default): Mining, Fishing, Woodcutting, Firemaking, Cooking, Fletching, Smithing, Crafting, Herblore, Agility. Runecraft (crafting at an altar is instant) and Hunter (traps can't be read reliably) are left out.
- **Detection** (`ActivityMonitor`, pure tick logic): the player's animation picks the activity (`ActivityAnimations`: the 318 animations RuneLite's Idle Notifier watches, sorted by skill, plus plain log lighting). The activity stays going while its animation plays or its skill gets XP. Agility has no animation: an Agility XP drop starts it. Walking keeps Agility and Firemaking going (running a course, stepping along a line of fires); for the rest, walking away (to the bank) cancels the alert. When nothing has kept it going for the delay (config `alertDelay`, default 5 seconds; never shorter than the activity's own gap: 2 ticks, Smithing 3, Firemaking 4, Agility 6), it alerts once. Starting again begins a new idle event. Logging out, hopping and losing connection forget the activity.
- **Decision** (`AlertDecider`): needs the switch on and the activity ticked; "only when RuneLite isn't the active window" (`ClientUI.isFocused`) skips it while focused; at least 3 seconds between alerts.
- **Sound:** our own WAVs (`resources/com/randommaxing/alerts`: soft chime, short bell, ping; made for this plugin) through RuneLite's `AudioPlayer` at the chosen volume, on RuneLite's executor.
- **Flash:** `ActivityFlashOverlay`, a full-screen overlay that glows the edges twice and fades (color, strength, length). It draws once per alert.
- Settings tab "Activity alerts": the switch, the activities, delay, sound and its choice and volume, flash and its color, strength and length, focus, Test sound and Test flash.

## 5. Panel

- **Home:** current objective (badge, tasks, progress, XP/hr, time to finish), bonus card, Collection Log card (depending on mode), overall progress, the 24-skill journey grid, skill log links.
- **Paths:** your mode with its options and Change path, then every other mode as a row that opens.
- **Stats:** history, streaks, completion counts, per-skill progress.
- **Settings:** game boxes and glow, messages, runs and their timers, random challenges, skills and 99s, reset.
- **Log:** totals, tab bars, sync button and guidance, the item-draw option warning, objective, recent entries, unconfirmed pickups, reset.

## 6. Saved data

Saved per RuneScape profile in the `randommaxing` config group, so account switches and restarts keep everything:

- `progress`: objectives, history, pathway memory.
- `collectionlog`: entries, synced pages, log objective.
- `harvest`: harvest counts. Time on the objective is saved about once a minute while you play.
- `loadouts`: bank loadouts. A save that can't be read is copied to `loadoutsUnreadable` before starting fresh.
- `bonus`: bonus on show, the queue, run timers, guild patches, snoozes, objective ignores, paid-out ids, totals. ("Ignore until logout" is never saved.)

Older saves load safely: every getter on saved state handles missing fields.

## 7. Policy

- No synthetic game input: no menu actions, clicks or key presses from the plugin.
- Reads only data the client already exposes: varps, varbits, scripts' arguments, chat, inventory, the cache.
- Never touches credentials.

## Not verified in game

All of this is tested in unit tests and panel renders only. The things most worth checking in game:

- Everything about the dice tab in the bank: its place and size, moving the tag tabs, setup mode and its boxes, dragging items onto them, the view changing with the objective, and that no tag or layout is left in Bank Tags.
- The completed-page flags. Assumed: value 1 = complete. The client log prints how many pages are flagged at login.
- The planting message wording and seed/XP detection on a real herb run.
- Farming contracts: the hand-in step and the next contract coming up right after it, and that the patch readings follow what you do in the guild.
- The separate bonus box: dragging, clicking and hiding it on its own.
- Activity alerts: every activity's detection (the alert coming once, after the delay, and not while still working or walking to the bank), the sound playing, the flash, the box switch click, and "only when not focused".
- The quest table read: the client log (debug) says how many quests had requirements read and how many are eligible. The tuple shape of the requirement columns is assumed.
- The combat achievement completion message wording.
- Maxed-skill objectives on a real 99.
- How Mix of All feels across a few objectives.

