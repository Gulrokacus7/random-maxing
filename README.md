# Random Maxing

A RuneLite plugin that turns the road to max into a randomized progression game. It decides what you train next, tracks your progress from your in-game XP and Collection Log, and gives you the next objective when you finish. You never type anything in or tick anything off.

<p>
<img src="docs/setup.png" width="300" alt="Setup window, bonus objectives step">
<img src="docs/home.png" width="230" alt="Home tab">
<img src="docs/paths.png" width="230" alt="Paths tab">
</p>

## Getting started

Open the **die icon** in RuneLite's sidebar. The first time, click **Begin setup**. A small window walks you through it one step at a time:

- **How objectives are picked:** Random Roll, or one of the pathways below.
- **Skills:** whether to include combat skills, which skills to train, and what to do with skills already at 99.
- **Collection Log:** whether to track it, how log objectives fit in, and the CLog Based Skilling options.
- **Bonus objectives:** timed activities and random challenges, each on or off, and which kinds.

The last step shows what you picked and asks how you want to be told about objectives: the progress box in game, chat messages, a desktop notification and a sound. Press **Start** and your first objective appears. Everything can be changed later in the Paths tab and the plugin settings.

To pick a different path later, press **Change path** at the top of the Paths tab. It walks you through the path, skills and Collection Log steps again; pressing **Switch** asks what to do with the objective you have going. The path you follow also shows its own choices (objective type, difficulty, skills per objective, or for CLog Based Skilling the clog goal and whether pets and rare items are required) right on its card, where you can change them.

## Modes

**Recommended**

- **Random Roll (classic):** a random amount of XP (50k–250k by default, smaller for low-level skills) in a random skill that isn't 99. Settings can switch it to fixed XP, levels, milestones or a mix, and turn on special challenges (off by default).
- **CLog Based Skilling:** each objective is to get one missing Collection Log item ("clog") from a skill's activities. No XP target. Pets and extremely rare items (the evil chicken outfit, golden tench) count if you get one, but they're only ever required if you turn that on. Each clog in the skill list has a dot on its corner: gold means needed, silver means optional. Right-click any clog to make it optional or required yourself. Want a specific item? Click one or more missing items in the skill's list on the Home tab and the goal becomes just those (click again to drop one).
- **CLog Skilling + XP backup:** the same, plus a backup XP target in that skill (twice a normal objective), so a long dry streak still ends. Whichever comes first completes it.
- **Harmonized:** keeps every skill moving by favouring the ones furthest from 99.

**Other modes:** Skill Rotation, Skill Marathon, Dependency, Rogue, Weighted Random, Reverse Maxing, Level Brackets, Boss Mode, Mix of All (each objective from a different mode) and Seasonal Journey.

Hover a mode in the dropdown for a description. Each mode's card in the **Paths** tab explains how it works, shows its settings, and has a **Setup** section for combat skills and 99s.

**Switching modes doesn't cost you anything.** Choose *Save for later* and your current objective is stored with the mode you left. It comes back when you switch back to that mode (and completes straight away if you reached it in the meantime).

<img src="docs/pathway-menu.png" width="230" alt="Mode menu">

## Collection Log

With Collection Log tracking on, the plugin can give Collection Log objectives alongside (or instead of) skill objectives, and shows the missing clogs for the skill you're training under your objective.

**Syncing your log.** The plugin only reads what the game shows you:

- **Open a page** in your in-game Collection Log and it's recorded. Pages the plugin hasn't seen yet get a **blue dot** in the game's page list (turn this off with *Mark unsynced pages*).
- If you use the **WikiSync** plugin, clicking its button in the Collection Log loads every page at once, and Random Maxing records that too.
- New items are picked up live from the game's "new item" message.

When CLog Based Skilling has no required clogs left, it says so and offers to include your 99s (if they still have missing clogs) or to choose another path.

<p>
<img src="docs/log.png" width="230" alt="Log tab">
<img src="docs/clog-done.png" width="230" alt="CLog Based Skilling complete">
</p>

## Objective sizes

- **XP sized for your level** (setting "Smaller objectives at low levels", on by default): pathway XP objectives come from a table by the skill's current level, from 250–1.5k XP at level 1 up to 25k–250k at 95–98. Most land in the middle of the range, with small and big ones now and then. An objective can carry you over several levels but never past 99, and if less than the minimum is left to 99 you get just the rest. Past 99 (only for skills you let past 99) a second table keeps growing with virtual level, up to 75k–1M from virtual level 120, and stops at 200M. Turn the setting off to use your own Minimum/Maximum XP instead. Random Roll is unchanged: it keeps your range, shrunk at low levels. XP bursts use the same table with the top cut to "XP burst size" (25% by default), so a level 50 skill gets 4k–8.75k.
- **Any XP counts:** objectives check your total XP, so quest rewards, lamps, books and XP earned while the plugin was off (on mobile, for example) all count towards them.

## Bonus objectives, points and stats

- **Never during a raid:** a new bonus objective waits until you leave the raid (or any instance) before it comes up.
- **Progress box in game:** a box on the game screen with your objective's progress (and the clogs you picked to hunt) plus any bonus objective. A new bonus makes it glow until you click it. Right-click it to hide it for 60, 90 or 120 minutes, until you leave the area (a whole raid or instance counts as one area), until you next log in, or for good. It hides itself in combat. Hold Alt and drag to move it.

- **Bonus objectives** are optional extras next to your main objective. They never replace or change it, only one shows at a time, and each one finished is worth points. There are two kinds, switched on separately:
  - **Timed activities:** herb, tree, fruit tree and birdhouse runs, Hespori, or herbs and birdhouses together (offered when both are ready, even with the single runs off). Setup asks which patches you use (tick them off); not sure, and your first run counts them. Plant more than your number and that becomes the new number. When a run you planted is ready, it's offered, every time. Plantings and birdhouses are detected from the game and timed from what you planted, and the timers keep running while you're logged out. The plugin only knows about runs it has seen you plant.
  - **Random challenges:** a specific quest you haven't done and meet the game's listed requirements for, any raid, any combat achievement task, or a short XP burst. They turn up when an objective starts or is halfway done. A "How often" slider from 1 (rare) to 10 (often) sets how likely they are and how long you wait between them. Never the same kind twice in a row.
  - Any bonus can be **snoozed** (a run comes back after one growth cycle; a challenge goes back in the pool), **ignored until your next objective**, or **ignored until you log out**. None of these cost or pay points.
- **Points:** finishing objectives, streak milestones, bonus objectives and clogs earn points. Spend them to skip an objective without losing your streak, to choose your next skill, or on unlocks.
- **Stats tab:** totals, streaks, XP/hr, time per objective, progress by mode, objectives per skill and recent history.

<img src="docs/stats.png" width="230" alt="Stats tab">

## Resetting

At the bottom of the Stats tab:

- **Reset… (Stats tab):** pick **Delete my progress** (this account's progress, history, points, bonus timers and Collection Log tracking; settings stay) or **Reset everything** (every setting back to default and every account's data cleared).

Both ask first, then show **Begin setup** again.

## Privacy and fair play

- The plugin makes **no network requests**. Everything comes from the game client on your computer.
- It **never clicks, types or runs game actions** for you. It reads XP, Collection Log counts and what the game draws, and it draws its markers on top.
- Data is saved in your RuneLite settings, per account.
- **The developer receives nothing.** No data about you, your account or your progress is sent anywhere, so the developer can't look into problems with your account or the plugin. When you [report a problem](https://github.com/Gulrokacus7/random-maxing/issues), please include screenshots of the panel (and the game, if it helps) and say what you expected to happen.

## Building

Requires Java 11.

```
./gradlew test
./gradlew run
```

`run` starts a RuneLite developer client with the plugin loaded. Developer notes on each system are in [docs/SYSTEMS.md](docs/SYSTEMS.md).

## License

BSD 2-Clause. See [LICENSE](LICENSE).
