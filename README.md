# BaseFinder Client (BETA)

### ⬇️ [Download basefinder-1.0.0-beta.jar](https://github.com/yigitemre65/basefinder-client/releases/download/v1.0.0-beta/basefinder-1.0.0-beta.jar)
Minecraft Java 26.3 · Fabric · put the jar into `.minecraft/mods` · all versions: [Releases](https://github.com/yigitemre65/basefinder-client/releases)

🌐 **Website:** [yigitemre65.github.io/basefinder-client](https://yigitemre65.github.io/basefinder-client/) – DonutSMP base finder & stash finder mod for Fabric 26.3

[![VirusTotal: 0/64](https://img.shields.io/badge/VirusTotal-0%2F64%20clean-brightgreen?logo=virustotal)](https://www.virustotal.com/gui/file/c5ac696d35e70c298aa2bee13576ad5e39157ab06a11eb1d1069d80cbe9611d4)

> ⚠️ **This is a BETA release.** Expect bugs, unfinished features and breaking changes between versions.
> Please report problems and ideas in the feedback group:
> **Telegram: https://t.me/+kpTBOKKk08hkOTFk**

BaseFinder is a client-side Fabric mod for **Minecraft Java 26.3** (Java 25), focused on finding bases,
stashes and player activity, plus a set of PvP and quality-of-life tools.

🍩 **Tested on DonutSMP.** The economy helpers (shop, spawner selling, orders, auction tools) are made for it.
*Not affiliated with or endorsed by DonutSMP.*

✅ **Used daily by the developer on DonutSMP with no bans.** This is not a guarantee: anti-cheats change,
and combat automation is riskier than the finder features.

## Screenshots

| Base Finder + Base ESP | X-Ray (cage style) |
|---|---|
| ![Base Finder and Base ESP marking a hidden storage base](docs/screenshots/base-esp.png) | ![X-Ray showing dug-out rooms and tunnels through stone](docs/screenshots/xray.png) |
| **Bastion Finder** | **Pro PvP: crystal combo** |
| ![Bastion Finder outlining a bastion with chests in the Nether](docs/screenshots/bastion-finder.png) | ![Pro PvP placing obsidian and an end crystal next to the target](docs/screenshots/propvp-combo.png) |
| **Pro PvP: target HUD** | **Auto Totem** |
| ![Pro PvP target info: health, distance, totems, crystals, obsidian](docs/screenshots/propvp-target.png) | ![Auto Totem refilling the offhand right after a totem pop](docs/screenshots/auto-totem.png) |
| **ClickGUI** | **Settings** |
| ![ClickGUI with the Finder module list](docs/screenshots/clickgui.png) | ![Interface settings page](docs/screenshots/settings.png) |

## Features (overview)

**Base & stash finding**
- **Base Finder**: scans loaded chunks for player traces (storage, shulkers, ender chests, beacons, beds, hoppers,
  redstone, farms, hidden light, player-placed spawners), scores them (camp / base / large base) and remembers every
  site per world and dimension.
- **Base Map** (`,`): top-down map of all remembered sites, hunt suggestions and scanned area.
- **Storage ESP / Base ESP / Block ESP / Item ESP / Entity ESP**, **Tunnel ESP**, **Hole ESP**, **Light Finder**,
  **Suspicious ESP**, **Player Chunks**, **F3 Radar**.
- **Natural Chunks**: marks untouched vs. modified chunks while flying.
- **Special Chunks**: growth-based traces of long player presence (amethyst, cave vines, bee nests, berries, crops).
- **Bastion Finder** with persistent memory, **Ancient Debris Finder** with route planning, **Ore Sim** (seed-based).
- **X-Ray** (cage style), **Fullbright**, **Freecam**, **Free Look**, **Zoom**, **No Fog**.

**PvP**
- **Pro PvP** (hold-key package: totem, crystals, obsidian, sword combo, gapple, pearl escape).
- **Auto Totem**, **Crystal Macro**, **Auto Crystal**, **Anchor Macro / Double / Safe Anchor**, **Predict Double Hand**,
  **TriggerBot**, **AimAssist**, **Pearl Chase**, **Key Pearl**, **Auto Mace**, **Shield Breaker**, **Hitboxes**,
  **Jump Reset**, **Target HUD**, **Friends / Teams**.

**Utilities**
- DonutSMP helpers (shop, spawner sell, orders, auction tools), **Auto Tpa**, **Staff Alert**, **Waypoints**,
  **Printer**, **Auto Enchant**, **Farm Optimizer**, HUD widgets (coordinates, stats, keybinds, notifications).

Open the **ClickGUI** with `Right Shift`. Settings are saved in `config/basefinder.properties`.

## Installation

1. Install [Fabric Loader](https://fabricmc.net/) for Minecraft 26.3 and [Fabric API](https://modrinth.com/mod/fabric-api).
2. [Download the jar](https://github.com/yigitemre65/basefinder-client/releases/download/v1.0.0-beta/basefinder-1.0.0-beta.jar)
   (or pick a version on the [Releases](https://github.com/yigitemre65/basefinder-client/releases) page) and put it in `.minecraft/mods`.
3. Optional: Sodium is supported.

## Is it safe?

The release jar was scanned on VirusTotal: **0 of 64 antivirus engines flagged it**
([full report](https://www.virustotal.com/gui/file/c5ac696d35e70c298aa2bee13576ad5e39157ab06a11eb1d1069d80cbe9611d4)).

To check that your download is the official file, compare its SHA-256 hash:

```
c5ac696d35e70c298aa2bee13576ad5e39157ab06a11eb1d1069d80cbe9611d4  basefinder-1.0.0-beta.jar
```

On Windows: `certutil -hashfile basefinder-1.0.0-beta.jar SHA256`

Only download the mod from this GitHub page. Jars sent to you in DMs or posted on other sites are not official.

## Disclaimer

Many servers, including DonutSMP, forbid X-Ray, ESP and combat automation. Using these features on such servers
can get you banned.
You use this mod at your own risk.

## Feedback

Bug reports, crash logs (`.minecraft/logs/latest.log`) and feature requests:
**https://t.me/+kpTBOKKk08hkOTFk**

## License

**All rights reserved.** The source code is published for viewing only. Copying, modifying, redistributing,
re-uploading or using this code (in whole or in part) in other projects is **not permitted** without written
permission from the author. See [LICENSE](LICENSE).

Third-party: the bundled Poppins font is licensed under the SIL Open Font License (`LICENSE-Poppins-OFL.txt`).
