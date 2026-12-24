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

The last step shows what you picked and asks how you want to be told about objectives: the progress box in game, chat messages, a desktop notification and a sound. Press **Start** and your first objective appears. Everything can be changed later in the **Paths** and **Settings** tabs.

To pick a different path later, press **Change path** at the top of the Paths tab. It walks you through the path, skills and Collection Log steps again; pressing **Switch** asks what to do with the objective you have going. The path you follow also shows its own choices (objective type, size, skills per objective, or for CLog Based Skilling the clog goal and whether pets and rare items are required) right on its card, where you can change them.

## Modes

**Recommended**

- **Random Roll (classic):** a random amount of XP (50k–250k by default, smaller for low-level skills) in a random skill that isn't 99. Settings can switch it to fixed XP, levels, milestones or a mix, and turn on special challenges (off by default).
- **CLog Based Skilling:** each objective is to get one missing Collection Log item ("clog") from a skill's activities. No XP target. Pets and extremely rare items (the evil chicken outfit, golden tench) count if you get one, but they're only ever required if you turn that on. Each clog in the skill list has a dot on its corner: gold means needed, silver means optional. Right-click any clog to make it optional or required yourself. Want a specific item? Click one or more missing items in the skill's list on the Home tab and the goal becomes just those (click again to drop one).
- **CLog Skilling + XP backup:** the same, plus a backup XP target in that skill (twice a normal objective), so a long dry streak still ends. Whichever comes first completes it.
- **Harmonized:** keeps every skill moving by favouring the ones furthest from 99.

**Other modes:** Next Level (always the skill with the least XP left to its next level), Skill Rotation, Skill Marathon, Dependency, Rogue, Weighted Random, Reverse Maxing, Level Brackets, Boss Mode, Mix of All (each objective from a different mode) and Seasonal Journey.

Hover a mode in the dropdown for a description. The **Paths** tab shows your mode with its options at the top; click any other mode to read what it does and follow it. Which skills to train, and what to do about 99s, is in the **Settings** tab.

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

- **XP sized for your level** (on by default): pathway XP objectives come from a table by the skill's current level, from 250–1.5k XP at level 1 up to 25k–250k at 95–98. Most land in the middle of the range, with small and big ones now and then. An objective can carry you over several levels but never past 99, and if less than the minimum is left to 99 you get just the rest. Past 99 (only for skills you let past 99) a second table keeps growing with virtual level, up to 75k–1M from virtual level 120, and stops at 200M. Turn the setting off to use your own Minimum/Maximum XP instead. Random Roll is unchanged: it keeps your range, shrunk at low levels. XP bursts use the same table with the top cut to "XP burst size" (25% by default), so a level 50 skill gets 4k–8.75k.
- **Any XP counts:** objectives check your total XP, so quest rewards, lamps, books and XP earned while the plugin was off (on mobile, for example) all count towards them.

## Bonus objectives, points and stats

- **Never during a raid:** a new bonus objective waits until you leave the raid (or any instance) before it comes up.
- **Your own XP amounts:** **Edit XP table** in the Settings tab opens the table of XP per skill level. Change any number, press **Copy** to share your table as text, or **Paste** one from a friend or a spreadsheet. Pathways and XP bursts use it; tick **Use it for Random Roll** to use it there too.
- **Progress box in game:** a box on the game screen with your objective's progress (and the clogs you picked to hunt) plus any bonus objective. A new bonus makes it glow until you click it, and an unfinished one glows again next time you log in. If several activities are ready (say birdhouses and a farming contract), it shows them all, with a note for anything ready within the next hour (type your own number of minutes in the Settings tab, 0 = off). Want the bonus to stand out? In the Settings tab, give it its own box (moved and hidden separately), pick the glow color, and make the glow brighter. Shift+right-click a box for **Activity Alerts** and **XP Tracker** (each: hide for 1 hour, or hide/show), one entry per objective, and **Manage** (unsnooze all, Settings). Each label says whether that box is hidden and for how long (and how many activities are snoozed), and its submenu offers only what makes sense now: hide for 1h, 1h 30m or 2h, until you leave the area (a whole raid or instance counts as one area), until you next log in, or turn it off; **Show now** for a hidden box; **Unsnooze all** while anything is snoozed. Either box can manage the other. A hidden box also gets a Show button on the Home tab, which says why it is hidden. It hides itself in combat, coming back about 10 seconds after the last hit, and for the whole of a raid. Hold Alt and drag to move it.

- **Bonus objectives** are optional extras next to your main objective. They never replace or change it, only one shows at a time, and each one finished is worth points. There are two kinds, switched on separately:
  - **Timed activities:** herb, tree, fruit tree and birdhouse runs, Hespori, Farming Guild contracts, and, with herbs and birdhouses both on, an option to time them together (one reminder when both are ready). Setup asks which patches you use (tick them off); not sure, and your first run counts them. Plant more than your number and that becomes the new number. When a run you planted is ready, it's offered, every time. Plantings and birdhouses are detected from the game and timed from what you planted, and the timers keep running while you're logged out. The plugin only knows about runs it has seen you plant; if it missed one, set that timer yourself in the Settings tab. You can also follow Farming Guild patches of your choice (tree, redwood, bush, flower...): they come up beside your next farm or birdhouse run, or by themselves. Bushes, cacti and fruit trees can come up each time they're full again, or only when newly grown, and the compost bin can be followed too. Contracts can also wait for your next run. If a run missed something you did, **I did this** finishes it.
  - **Farming contracts:** follows your Farming Guild contract from start to finish: get one, plant it, harvest or check it, hand it in. It looks at what's in each guild patch, so it knows if a patch is empty, dead or busy with something else. It hides while the crop grows and comes back when it's ready. If your next contract's crop is already grown, that one comes up straight away. Open **Guild patches** on the card to see every patch.
  - **Random challenges:** a specific quest you haven't done and meet the game's listed requirements for, any raid, any combat achievement task, or a short XP burst. They turn up when an objective starts or is halfway done. A "How often" slider from 1 (rare) to 10 (often) sets how likely they are and how long you wait between them. Never the same kind twice in a row.
  - Five words, each with one meaning. **Snooze** = remind me later: for 1 hour, or **Skip this time** (a run comes back after one growth cycle). **Complete** = I did it (runs only; real plantings are still detected from the game). **Dismiss** = stop reminding me: until you log out, or **Disable permanently**, which asks first and switches that kind off in Settings, where one tick brings it back. **Hide** only takes a box off your screen. Snooze and dismiss are on the objective's card and in the box's Shift+right-click menu, where each objective has one entry with its own actions (its name appears once). Hover an objective in the box for a clock (snooze 1 hour), a check (complete) and "…" (everything else). None of these cost or pay points.
- **Points:** finishing objectives, streak milestones, bonus objectives and clogs earn points. They are a score: there is nothing to spend them on and the number only goes up. The Stats tab shows your total, today, the last 7 days, your best day and where the points came from.
- **Settings tab:** the game boxes, messages, the XP table, run timers (ready now, just did it, set the time left), patch counts, random challenges, bank loadouts, Collection Log and the skills to train. Fine-tuning is behind the **Advanced** button at the bottom. RuneLite's own settings page for the plugin only links here.
- **Stats tab:** what you've harvested (each herb and crop, birdhouses, nests), totals, streaks, time per objective, progress by mode, every skill's way to 99 and recent history.

<img src="docs/stats.png" width="230" alt="Stats tab">

## Activity alerts

A sound, a glow around the screen edges, or both, when you stop mining, fishing, woodcutting and more. You don't need RuneLite's notification settings. Click **Activity alerts** at the top of the game box to turn them on or off; it stays how you leave it. Pick the activities, the sound and the flash under **Activity alerts** in the Settings tab.

## Bank loadouts

A dice tab at the top of your bank's tab column that shows what to bring. It needs RuneLite's **Bank Tags** plugin switched on.

**Don't want it?** It's on by default and moves your tag tabs down one spot. Turn off **Dice tab in my bank** in the plugin's **Settings** tab and your bank looks like it did before.

- **Set up:** right-click the dice and choose **Set up**. There's a box for every skill and, under a line, one for every bonus. Right-click a box to add your inventory, your worn gear or both, or press **Show my bank** and drag items onto a box, like onto a tag tab. Gear goes on the left like your equipment screen, pouch runes under it, and your inventory on the right, slot for slot. Other items in the box move below. You can also drag items onto the dice itself, in setup or not: they go in the box you opened last, and the chat says which. Click a box to see what's in it, clear it, duplicate items, or drag its items to any spot, gaps included. Your bank's own swap/insert button decides what happens to an item already there. It stays open until you press **Done**.
- **Use it:** click the dice. Your bank shows the items for your current objective and, under a line each, the items for every open bonus. With more than one, the button on the first line goes through them: all, then one at a time. It changes by itself when your objective or bonus does. You can drag the items around here too. Click again for the whole bank.
- Notes and other details are under **Bank loadouts** in the Settings tab.
- The plugin never withdraws, deposits or moves anything in your bank, and it doesn't change your tag tabs.

## Resetting

At the bottom of the Settings tab:

- **Reset…:** pick **Delete my progress** (this account's progress, history, points, bonus timers and Collection Log tracking; settings and bank loadouts stay) or **Reset everything** (every setting back to default and every account's data cleared).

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
