# Plank Replay

A 100% offline RuneLite plugin that saves a local 3D MP4 replay of your death (10 seconds before and up to 3 seconds
after) directly into your RuneLite plugin data folder, with optional combat and prayer overlays.

There is no screen capture, no external software, and **no network traffic** of any kind.

## How it works

1. While you are logged in, the last 10 seconds are kept in memory as lightweight game data (positions, animations,
   hitsplats, projectiles, prayers, and scenery). Nothing is filmed, nothing is written to disk, and nothing is shown
   in the client while you play.
2. When you die, it continues recording for up to 3 seconds (ending early if you respawn, teleport, or log out).
3. After the clip ends, models are loaded from the game cache in small slices on the client thread, then the 3D scene
   is redrawn and encoded to a 960×540 H.264 MP4 in pure Java on a background thread.
4. The MP4 is saved locally via RuneLite's `Plugin.getPluginDirectory()` (`.runelite/plugin-data/plank-replay/`).

## Video overlays

These are drawn only into the saved MP4, after you have died. Each can be turned off in the settings.

- **Status bar:** HP, Prayer, and a clock counting to your death.
- **HP graph:** your HP across the clip, scaled to the most you had in it, with a marker for each hit and heal (part
  of the status bar).
- **Prayer labels:** your overhead and offensive prayer in the status bar, a brief `2t late` or `0 pray` warning, and
  which recognised hits you prayed against in the combat log, with a running tally.
- **Combat log:** the latest damage, heals, and prayer switches, and the hit that killed you.
- **Inventory:** what you were carrying, updated as you eat, drink, and switch gear.

## Commands

- `::plankreplaytest` — saves a test 3D replay clip ending 3 seconds later.
- `::plankreplayperf` — reports how much client frame time the plugin has used.

## Settings

- **Use my camera angle:** Follows your camera angle and zoom during the replay (off uses a steady north-facing view
  at the zoom you were using). Scenery is rebuilt up to 20 tiles around where you died, so its
  edge can show when zoomed out.
- **Frame rate:** 10–50 FPS (default 25). Encoding runs on a background thread and does not affect gameplay.
- **Max file size (MB):** Automatically lowers encoding quality until the MP4 fits within this limit (default 20 MB).
- **Status bar, HP graph, Prayer labels, Combat log, Inventory:** Turn each [video overlay](#video-overlays) on or off.
- **NPC attack styles:** Labels recognised NPC attacks (major bosses) as Melee, Ranged, or Magic. Off labels only
  attacks by players.

## Privacy

- **Zero network requests.** Everything stays on your PC.
- No screen, chat, or input capture, and no overlays or hints during gameplay.
- Nearby characters appear in the 3D replay without names. If a player attacks you, the combat log in your saved video
  names them.

## Credits

- 3D recording and rendering: cut down from [HC Kill Cam](https://github.com/Dextiz/hcw-killcam) by SANDR,
  which includes RuneLite's cache readers and Creators Kit's palettes.
- Pure-Java H.264 encoder and MP4 writer: [Death Recap](https://github.com/M4S4T0-V01D/death-recap).

Plank Replay is licensed under the BSD 2-Clause [license](LICENSE), as are all credited components; see
[THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES). The icon is the plank from Old School RuneScape, © Jagex Ltd.
