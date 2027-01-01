# Plank Replay

A RuneLite plugin that saves a local 3D MP4 replay of your death (10 seconds before and up to 3 seconds after)
with configurable post-death combat & prayer telemetry overlays, plus optional posting to your own Discord webhook.

There is no screen capture, no live combat overlay or in-game hints, no account or relay server, and no external
software. If you leave the Discord webhook URL empty, the plugin stays 100% offline.

## How it works

1. While you are logged in (and local saving or a Discord webhook is configured), the last 10 seconds are kept in memory
   as lightweight game data (positions, animations, hitsplats, projectiles, prayers, and scenery). Nothing is filmed,
   no live hints are shown, and nothing is written to disk while you play.
2. When you die, it continues recording for up to 3 seconds (ending early if you respawn, teleport, or log out).
3. After the clip ends, models are loaded from the game cache in small slices on the client thread, then the 3D scene
   and any enabled combat overlays are redrawn and encoded to a 960×540 H.264 MP4 in pure Java on a background thread.
4. The MP4 is saved locally via RuneLite's `Plugin.getPluginDirectory()` (`.runelite/plugin-data/plank-replay/`) and,
   if configured, uploaded to your Discord webhook(s). Failed uploads are retried up to four times and fall back to a
   local copy.

## Combat & prayer telemetry (all configurable)

Every overlay component is rendered strictly post-death into the MP4 and can be individually toggled in settings:

- **Bottom HUD bar:** HP & Prayer bars, active overhead prayer pill (`MELEE` / `RANGE` / `MAGE` / `NO PRAY`), active
  offensive prayer badge (`PIETY` / `RIGOUR` / `AUGURY` / etc.), recent switch/flick/`1T LATE!`/`0 PRAY!` pulses, and
  relative death clock.
- **Rolling 10s HP timeline graph:** Live HP sparkline with color-coded hit (off-pray red, on-pray green, hazard amber)
  and heal (cyan) markers.
- **Scrolling combat feed:** Top-left event feed showing incoming hits, `ON-PRAY`, `OFF-PRAY`, `1T LATE`, `DROPPED`,
  `NO PRAY`, `HAZARD`, `DOT`, heals, and prayer switches, plus a live on-pray accuracy pill.
- **End-of-clip Death Recap card:** Holds on your fallen character for 1–6 seconds with Prayer Accuracy %, Peak 1.8s
  Damage Burst, Supplies Left at Death, Damage Breakdown by Source, full 10s HP Timeline, and Key Findings.

## Optional Discord webhook setup

1. In Discord: channel settings > **Integrations** > **Webhooks** > **New Webhook** > **Copy Webhook URL**.
2. In RuneLite: open **Plank Replay** settings and paste the URL into **Discord webhook URL** (separate multiple
   Discord webhook URLs with spaces).
3. Customize **Message** with any of these placeholders:
   - `%USERNAME%` — your player name
   - `%KILLER%` — best-guess killer name
   - `%WORLD%` — world number
   - `%ONPRAY%` — on-pray accuracy (e.g. `67% (4/6)`)
   - `%BURST%` — peak 1.8-second damage burst (e.g. `68 dmg in 1.2s`)
   - `%FOOD%` — food left in inventory at death (e.g. `4 food left`)
   - `%SUMMARY%` — compact one-line recap of prayer, burst, food, and fatal blow

Only HTTPS Discord webhook URLs (`discord.com`, `discordapp.com`, `canary.discord.com`, `ptb.discord.com` under
`/api/webhooks/`) are accepted.

## Commands

- `::plankreplaytest` — records and delivers a test 3D replay clip ending 3 seconds later.
- `::plankreplayperf` — reports how much client frame time the plugin has used.

## Settings

- **Save clips locally:** Saves each clip in `.runelite/plugin-data/plank-replay/` (on by default; failed webhook
  uploads always fall back to a local copy).
- **Use my camera angle:** Follows your camera angle and zoom during the replay (off uses a steady north-facing view
  at the zoom you were using). Scenery is rebuilt up to 20 tiles around where you died, so its
  edge can show when zoomed out.
- **Frame rate:** 10–50 FPS (default 25). Encoding runs on a background thread and does not affect gameplay.
- **Max file size (MB):** Automatically lowers encoding quality until the MP4 fits within this limit (default 19 MB,
  safely under Discord's 20 MB unboosted server limit).
- **Combat overlay & recap:** Individual toggles for Bottom HUD bar, HP timeline graph, Prayer & flick telemetry,
  Scrolling combat feed, End-of-clip Death Recap card, Recap card duration (1–6s), and PvM boss style tracking.
- **Discord webhook URL (optional):** Leave empty for 100% offline local saving.
- **Message:** Text posted alongside the MP4.

## Privacy

- **Offline by default:** No network requests are made unless you configure a Discord webhook URL.
- Uploading to a Discord webhook sends your IP address, the MP4 clip, and the configured message (which includes your
  username and best-guess killer — in PvP this can be another player's name) directly to Discord.
- No screen, chat, or input capture. Nearby characters appear in the 3D replay without names.
- Treat your webhook URL like a password; Plank Replay never logs it.

## Credits

- 3D recording and rendering: cut down from [HC Kill Cam](https://github.com/Dextiz/hcw-killcam) by SANDR,
  which includes RuneLite's cache readers and Creators Kit's palettes.
- Pure-Java H.264 encoder and MP4 writer: [Death Recap](https://github.com/M4S4T0-V01D/death-recap).

Plank Replay is licensed under the BSD 2-Clause [license](LICENSE), as are all credited components; see
[THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES). The icon is the plank from Old School RuneScape, © Jagex Ltd.
