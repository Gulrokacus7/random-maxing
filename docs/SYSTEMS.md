# Random Maxing: systems and build

Developer notes on how each system works. Written 2026-12-17 for version 1.2.0; some details may lag behind the code.

## Build

| | |
|---|---|
| Plugin | `com.randommaxing.RandomMaxingPlugin`, display name "Random Maxing" |
| Toolchain | Java 11, Gradle 8.10 wrapper, Lombok |
| RuneLite | `net.runelite:client` `latest.release` (1.13.10 when last resolved) |
| Size | 89 source files, ~16,700 lines; 11 test files, ~3,400 lines |
| Tests | 153, all passing: PathwayTest 37, BonusTest 34, XpScalingTest 16, LevelScalingTest 3, CollectionLogTest 28, ObjectiveGeneratorTest 17, ProgressionTest 10, PointsTest 3, ClogSheetTest 2, XpRateTest 2, RandomRollGoldenTest 1 |
| Settings | 123 options in 14 sections |
| Run | `./gradlew run` starts a dev client; `./gradlew test` runs the suite |

Packages:

| Package | Files | Role |
|---|---|---|
| (root) | 4 | Plugin, config, `MaxedSkills`, `SkillOption` |
| `engine` | 8 | Random Roll generator, skill selection, progression bookkeeping, XP/hr |
| `pathway` | 14 | Pathway engine, the 12 pathways (plus 6 retired), objective sizing |
| `model` | 7 | Saved state: objectives, tasks, history, per-pathway memory |
| `clog` | 17 | Collection Log structure, tracking, sync, objectives, skill links |
| `bonus` | 14 | Bonus objectives: timed activities, random challenges, quest eligibility, planting detection |
| `ui` | 20 | Side panel (Home, Paths, Skills, Stats and Log tabs) and the setup window |

Logic and RuneLite are kept apart. Every engine (`ObjectiveGenerator`, `PathwayEngine`, `LogEngine`/`LogTracker`, `BonusEngine`) is plain Java that takes settings snapshots and returns results, which is why it can be tested without a game client. Only the plugin and the `*Controller` classes touch the client, config manager or events.

## 1. Skill objectives

An objective has one or more tasks (skill, start XP, target XP, optional target level) and a required count (for "any 2 of these" challenges). Completion is checked on every `StatChanged`. Progress, time on objective and XP/hr come from the same XP map.

**Random Roll** (the original system) lives in `ObjectiveGenerator`. Modes: XP range, fixed XP, levels, milestones, mixed, with optional challenges (XP in 2 or 3 skills, 1 level in any 2, milestone). `RandomRollGoldenTest` locks its exact output for a fixed seed, so later changes can't alter it unnoticed.

**Combat skills** are optional: with "Include combat skills" off (the default), Attack, Strength, Defence, Hitpoints, Ranged and Magic are never assigned, whatever their checkboxes say. Prayer and Slayer are always treated as normal skills. Overall progress still counts all 24. Setup's Skills step shows every skill's checkbox (combat ones greyed out while combat is off) and saves them to the same Enabled skills keys. The 99s settings live in their own collapsed **Your 99s** section. The setup's Ready step also sets the progress box, chat message, desktop notification and sound.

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

- The level comes from current XP (virtual level from `Experience.getLevelForXp` past 99). The tables are the arrays at the top of `XpScaling`; rebalancing means editing them only. The post-99 numbers are a first guess to tune after play.
- One target per objective, drawn from a triangular spread peaking at 35% of the range (`PEAK`), rounded to 50 / 250 / 500 by size. u=0 gives the minimum, u=1 the maximum. A draw within 3% of the previous one is drawn again once.
- Size multipliers (pathway difficulty, Boss mode, Rogue) scale the range before the draw. Then the caps: below 99, at most the XP left to 99 (the whole remainder when it is under the minimum); from 99, at most the XP left to 200M; at 200M nothing (0), and such skills are never picked (`canAssign`). Objectives aren't stopped at the next level, and the amount is fixed when made.
- Applies to the pathways' Random XP range and Multi-skill XP kinds, and to every maxed-skill XP objective in pathways. Fixed XP stays your fixed amount. Level and milestone kinds are unchanged. With the setting off, pathways use Minimum/Maximum XP as before.
- **XP bursts** use the same range with the top cut to `burstSize` percent (config "XP burst size", default 25; the minimum stays), and the same caps. They draw from the challenge roller's own `XpScaling` and random source, separate from main objectives. A skill at 200M gets no burst. This replaces the old XP burst minimum/maximum settings.
- **Random Roll is unchanged.** It still uses your range and the older `LevelScaling` bands (×0.04 at 1–19 up to full from 65) when the setting is on; RandomRollGoldenTest still holds its exact output.
- **Saved data.** Objectives store absolute target XP, so active objectives made with the old sizes load and finish exactly as they were. Nothing is migrated.

Progress always compares total XP with the target, so XP from any source counts (quests, lamps, offline gains).

## 2. Progression Pathways

`PathwayEngine` builds a context (eligible skills, baseline XP, recent skills, the pathway's saved memory), asks the pathway which skills come next, and `ObjectiveFactory` turns that into amounts using the pathway objective settings and difficulty. Each pathway keeps its own memory, so switching away and back resumes where it was.

12 pathways: Harmonized, Skill Rotation, Skill Marathon, Dependency, Rogue, Weighted Random, Reverse Maxing, Level Brackets, Boss Mode, CLog Based Skilling, Mix of All, Seasonal Journey.

**Merged on 2026-12-17.** Six overlapping pathways are retired. They stay in the code, so old saves, history and Seasonal Journey's first chapter (which runs on Catch-Up) still work, but they aren't listed, picked or used by Mix of All. Anyone following one is moved on login, with a chat message:

- Pure Chaos, Milestones, Random Duos and Random Trios go to Random Roll. Their behavior is still available on the free-pick pathways through "Skills per assignment" (2 or 3) and the "Next milestone" objective type.
- Catch-Up goes to Harmonized.
- Completionist goes to Level Brackets.

The two newest pathways:

- **CLog Based Skilling.** Each objective is a Collection Log goal with no XP: "obtain 1 new item from <activity>" for a skill that still has missing skilling clogs. The skill is weighted by the square root of how many items it's missing, so Sailing's long list doesn't drown everything out, and skills at 99 count. The activity is a random one of that skill's groups with something missing (activity page, skilling pets, or shared items such as Jeweller's chisel). Only that group's missing items count, so another item from a shared page like Miscellaneous doesn't. The goal runs as the main objective (a `SKILL_CLOG` Collection Log objective). Home shows the skill's missing items, and Reroll picks again. Without Collection Log tracking, or with nothing missing, it gives a random XP objective instead.
- **Mix of All.** Each objective is handed to a random mode: Random Roll (using its own settings) or any pathway. Settings let you limit it to ticked pathways and turn Random Roll off. The objective keeps the pathway that made it, so completions and skips update that pathway's memory (rotations, boss chains, chapters), and the tag reads "Mix: <mode>". Paths tab previews work for it.

**Paths tab editing.** A **Change path** button at the top opens the setup window in path mode (`SetupWizard.PATH_STEPS`: Objectives, Skills, Collection Log, Ready; no welcome or bonus steps). Its draft is `PanelSnapshot.setupDraft`, filled from the current settings on every panel update. On Switch the Collection Log choices are saved, then the usual switch dialog runs (save / keep / abandon); the same path just saves the setup. The active card shows its options as controls, saved at once through `applyPathOption`, which only accepts a fixed list of config keys (`PATH_OPTIONS`): Random Roll mode and difficulty; pathway objective type, difficulty and skills per objective (or multi-skill count); and for CLog Based Skilling the clog goal, pets and rare items (plus backup XP type and difficulty for the XP-backup variant). Other pathway rules stay read-only there and live in Settings. Changes apply from the next objective. Inactive cards show their values read-only.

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
| Kinds | Herb, tree, fruit tree and birdhouse runs; herb + birdhouse run | Quests, raids, combat achievements, XP bursts |
| Offered when | A run you planted is grown. Every time: no roll, no cooldown, no link to the main objective | A roll when a main objective starts (rolled on the tick after it is assigned) or reaches halfway |
| Limits | Each crop is offered once (until snoozed or ignored) | One "how often" setting, 1 (rare) to 10 (often), sets the chance per roll (5% to 85%) and the cooldown after an offer or snooze (60 to 5 min); default 5 = 25% and 20 min, never the same kind twice in a row when another is possible, only one challenge at a time |
| Settings | `bonusTimedEnabled`, kind switches, patch and birdhouse counts (setup asks: tick the patches you use, from the OSRS Wiki lists; planting more than your number in one run saves the new number; 0 = learn: the first run asks for all your patches, counts them, and finishes 10 minutes after your last planting; later runs use the most you planted in one run), grouping window | `bonusChallengesEnabled`, kind switches, the two roll triggers, `bonusChallengeFrequency` (1-10), burst range |

**Code.** `TimedActivities` (timers, readiness, timed snooze), `RandomChallenges` (rolls, kind choice, repeat and cooldown rules), `QuestEligibility` (pure quest filter), `QuestReader` (RuneLite side of quests), `BonusEngine` (coordinates both: queue, progress, completion, the actions), `BonusController` (RuneLite side: saving, planting detection, the "until logout" set). All but the two RuneLite classes are plain Java and unit tested.

**Queue.** One bonus is on show; the rest wait. Timed activities wait ahead of challenges, and a waiting timed activity takes the slot from a challenge on show (the challenge waits with its progress kept), so a ready run is never stuck behind an old challenge. There is at most one challenge, and one that has waited 2 hours is dropped. A bonus whose kind or system is turned off is removed (its run can be offered again if turned back on). Plantings count towards a waiting run too, and a run finished while waiting still pays.

**Actions** (completing is detected from the game, never claimed by a button):

| | Timed activity | Random challenge | Points | Counts as |
|---|---|---|---|---|
| Complete | Plant the patches / fill the birdhouses | Raid or combat task message; a quest's state turning finished; XP for bursts | 15 (25 with the unlock), once per bonus id | completed |
| Snooze | Hidden for one growth cycle of that crop, then offered again if still waiting. Timers untouched | Hidden; cooldown restarts and the same kind isn't drawn next | none | snoozed |
| Ignore until next objective (confirmed) | Hidden while the current main objective lasts; back on the next one if still ready. Timers untouched | That kind is left out while the current main objective lasts | none | ignored |
| Ignore until logout (confirmed) | Hidden for the rest of the session; back at the next login if still ready, without a new planting | That kind is left out for the rest of the session; not guaranteed on the next login | none | ignored |

The objective key for "next objective" is the main objective's `assignedAt` (or the log objective's in Collection Log modes). Ignore entries for an earlier objective are cleared on the next refresh. Dismissing no longer exists; old dismissal counts are kept and shown in Stats.

**Session boundary for "ignore until logout".** The set lives only in `BonusController` memory and is never saved. It is cleared when a profile is loaded (login), on the login screen (logout), on reset, and it can't outlive the plugin object, so disabling the plugin, a client restart or a crash all clear it. World hops and reconnects keep the same profile loaded, so they stay in the same session. Login offers wait until the profile is loaded (`loginPending`), and the queue/offered-crop bookkeeping stops the same run being offered twice across a logout and login.

**Timers.** A planting stores timestamps: `plantedAt`, `readyAt` (grown time) and `cycleMs` (one growth cycle of the slowest item). Growth times come from what was planted (herbs 80 min, oak 200 to magic 480, fruit trees 960, birdhouses 50). Plantings within the grouping window (default 30 min) are one run, ready with its slowest patch. The herb + birdhouse run is offered when both are ready; if the two were planted within an hour of each other, neither single run comes up first. Because only timestamps are stored, timers keep running while logged out and survive plugin and client restarts. A run is only known once the plugin sees it planted: plantings made without the plugin running are not invented, so the first reminder comes after one run done with the plugin on.

**Planting detection.** A seed or sapling leaving the inventory within 3 ticks of Farming XP, or the game's "You plant ... in the herb patch" message (de-duplicated). Birdhouses: the four Fossil Island birdhouse varps (1626-1629) changing to a seeded value.

**Quests.** `QuestReader` reads each quest's state with RuneLite's `Quest.getState` and its requirements from the game cache's quest table (`DBTableID.Quest`: required stats, required quests, quest points, combat level, members flag). `QuestEligibility` offers a quest only if it isn't finished, its requirements were read, every listed level is met with real (unboosted) levels, every prerequisite quest is known and finished, quest points and combat level are met, and (on a free world) it isn't members. If the table yields no requirements at all, the read is treated as failed and no quest is offered that session. Requirements the table doesn't list (items, kills, other unlocks) can't be checked. Nothing is downloaded.

**Time Tracking link.** RuneLite's Time Tracking plugin only saves raw patch readings, and the code that turns them into ready times is private to that plugin. A hub plugin can't call it without reflection, which the Plugin Hub rejects. So the timers are Random Maxing's own, based on what you plant, and can be off by up to one 20-minute farming tick.

**Saved data and migration.** Old saves load as before: the current bonus gets an id, the queue starts empty, and stats, timers and dismissal counts are kept. Settings: the old single `bonusEnabled` switch becomes both new switches (both on if it was on), once, and `bonusEnabled`/`bonusWhenReady` are removed. Kind switches, counts, chance and burst keys are unchanged (the chance default is now 25% for anyone who never set it).

**Never inside a raid:** while you are in an instanced area (raids, and other instances), no new bonus is shown and no challenge is rolled; whatever came due waits in the queue and comes up once you are out. Progress and completion (e.g. a raid bonus) still count inside.

**Half-done runs start over:** if a run on show (or waiting) is left unfinished and the crops you planted for it have grown again (one growth cycle after your last planting for that part, e.g. 50 min for birdhouses), that part's progress goes back to 0. Herbs and birdhouses in the combined run reset separately.

**Game box** (`BonusOverlay`, setting `bonusOverlay` "Progress box in game", default on): top-left and movable. Shows the main objective (skill icons, title, XP or clog progress, bar, and icons of hunted clogs) and the bonus on show. A new bonus pulses until clicked; the click is caught by a RuneLite mouse listener only inside the box while it glows (it never reaches the game; the plugin sends no game input). The clicked bonus id is saved as `acknowledgedId`. Right-click menu (overlay menu entries): hide for 60/90/120 minutes, until you leave this area (instanced: until you leave the instance; otherwise the map region changes), until next login (cleared at the login screen), or Hide (turns the setting off). It hides for about 5 seconds after any hitsplat on you or one of yours on what you're fighting. Hides are in memory only.

**Test mode** (developer client): "Offer a random challenge now" (no roll or cooldown) and "Make my runs ready now" (fake timers, not saved).

## 4b. Points (Slayer-style)

Saved inside the account's progress, so a progress reset clears points too.

**Earning:**

| Source | Points |
|---|---|
| Objective completed | 10 |
| Streak milestone (by the streak the objective reaches; the biggest multiple wins) | 10th 50, 50th 150, 100th 250, 250th 350, 1000th 500 |
| Bonus objective | 15 (25 with the unlock) |
| CLog Based Skilling goal | 25 |
| Other Collection Log objective | 10 |
| Boss defeated (Boss Mode) or Seasonal chapter finished | 100 |

**Spending:**

- **Skip (30 points).** A new objective and the streak is kept, with no pathway skip penalty. The free reroll still exists but resets the streak, like a Turael skip.
- **Choose next skill (75 points).** That one objective uses only the chosen skill; your pathway or Random Roll still sets the amount. If the skill can't be assigned when the time comes, the points are refunded.
- **Unlock: Bigger bonus payouts (400 points, one time).** Bonus objectives pay 25 instead of 15.

There is no skill blocking: the Enabled skills checkboxes already exclude skills for free. Players start at 0 points; nothing is awarded for objectives completed before this version. Home shows the balance and the Skip button. Stats shows the balance, earned/spent totals, the next streak bonus, the choose-next picker, unlocks and the last 8 transactions.

## 5. Panel

- **Home:** current objective (badge, tasks, progress, XP/hr, time to finish), bonus card, Collection Log card (depending on mode), overall progress, the 24-skill journey grid, skill log links.
- **Paths:** every pathway with summary, how it works, its settings, a preview of the next 6 assignments, and switch buttons.
- **Skills:** per-skill progress.
- **Stats:** history, streaks, completion counts.
- **Log:** totals, tab bars, sync button and guidance, the item-draw option warning, objective, recent entries, unconfirmed pickups, reset.

## 6. Saved data

Saved per RuneScape profile in the `randommaxing` config group, so account switches and restarts keep everything:

- `progress`: objectives, history, pathway memory.
- `collectionlog`: entries, synced pages, log objective.
- `bonus`: bonus on show, the queue, run timers, snoozes, objective ignores, paid-out ids, totals. ("Ignore until logout" is never saved.)

Older saves load safely: every getter on saved state handles missing fields.

## 7. Policy

- No synthetic game input: no menu actions, clicks or key presses from the plugin.
- Reads only data the client already exposes: varps, varbits, scripts' arguments, chat, inventory, the cache.
- Never touches credentials.

## Not verified in game

All of this is tested in unit tests and panel renders only. The things most worth checking in game:

- The completed-page flags. Assumed: value 1 = complete. The client log prints how many pages are flagged at login.
- The planting message wording and seed/XP detection on a real herb run.
- The quest table read: the client log (debug) says how many quests had requirements read and how many are eligible. The tuple shape of the requirement columns is assumed.
- The combat achievement completion message wording.
- Maxed-skill objectives on a real 99.
- How Mix of All feels across a few objectives.

## Still to do

- `support=` in `runelite-plugin.properties` (needs the GitHub repository).
- First commit, public repository and the Plugin Hub pull request.
