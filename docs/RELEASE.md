# Releasing Random Maxing to the Plugin Hub

Checked against the plugin-hub README and the RuneLite "Rejected or Rolled Back Features" page on 2026-12-17.

## 1. Fix before submitting

| # | Item | Why | Status |
|---|---|---|---|
| 1 | Remove the developer-only clog spreadsheet export (`writeClogSheet` in `RandomMaxingPlugin`) | It writes a file with `java.io.File`, and the hub forbids java.io file APIs. Reviewers read every line, so code that only runs in the developer client still counts. | Done |
| 2 | Add `support=` to `runelite-plugin.properties` | The link players use to report problems. Set to `https://github.com/Gulrokacus7/random-maxing`. | Done (repo must be named `random-maxing`) |
| 3 | Decide `author=` | Shows in the hub. | Done: `Gulrokacus7` |
| 4 | Check the name "Random Maxing" isn't taken | Look in `plugins/` of runelite/plugin-hub for a file with the same name. | Checked 2026-12-18: no `random-maxing` or `randommaxing` file, and no hub page for it |
| 5 | Test in game | Nothing here has been verified in a real client by anyone but you. Do one full pass: setup, each tab, an objective done, a bonus done, the game box. | You |

Already fine:
- Java 11, Java only, `build=standard` with no extra dependencies (only RuneLite and Lombok).
- No reflection, JNI, subprocesses, own Gson or OkHttp, `Thread.sleep` or `System.getenv`.
- No network calls. The wiki button uses `LinkBrowser.browse`, which is allowed.
- No `menuAction` and no synthetic input. The game box only reacts to clicks on itself.
- Resources are read with `getResourceAsStream`.
- `icon.png` is 48x48 (the limit is 48x72), and there's a BSD 2-Clause LICENSE.
- Nothing on the rejected list: no PvP aids, boss helpers, chat insertion or player-data export.

## 2. Make the plugin repo

1. Create a public GitHub repo, for example `random-maxing`.
2. Make the first commit on `master` with everything in this folder.
3. Push:
   ```
   git remote add origin https://github.com/Gulrokacus7/random-maxing.git
   git push -u origin master
   ```
4. Copy the full 40-character commit hash: `git rev-parse HEAD`.

## 3. Submit to the hub

1. Fork https://github.com/runelite/plugin-hub and make a branch named `random-maxing`.
2. Add one file, `plugins/random-maxing`, containing exactly:
   ```
   repository=https://github.com/Gulrokacus7/random-maxing.git
   commit=<full 40-character hash>
   ```
   That file is the only change in the PR.
3. Open the PR against runelite/plugin-hub with a short description, for example: "Random skill objectives to guide you to max, with progression pathways, optional Collection Log goals and farm-run reminders. No network calls."
4. Wait for the `build` check to pass. If "RuneLite Plugin Hub Checks" says "Changes are needed", read it, fix the plugin repo, then update `commit=` in the same PR. Don't open a new PR.
5. Wait for review. There is no stated time.

## 4. Later updates

1. Commit and push the change to the plugin repo, and bump `version=` in `runelite-plugin.properties`.
2. In your plugin-hub fork, branch from upstream `master` and change `commit=` in `plugins/random-maxing` to the new hash.
3. Open a PR. Delete the branch after it's merged.

## 5. Things a reviewer may ask about

- **The game box catches clicks.** It only consumes a left click inside its own bounds while it glows, to stop the glow. It sends nothing to the game.
- **The developer test mode** only appears in the developer client (`developerMode`).
- **Data is per account**, saved through RuneLite's ConfigManager profile storage.
