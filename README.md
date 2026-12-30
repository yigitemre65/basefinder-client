<div align="center">

<img src="docs/logo.png" alt="BaseFinder logo: a purple pixel crown next to the name" width="720">

# BaseFinder Client

**Free Fabric mod for Minecraft Java 26.3 that finds hidden bases, stashes and bastions, plus PvP tools.**

[![Download from the official website](https://img.shields.io/badge/%E2%AC%87%EF%B8%8F_DOWNLOAD-from_the_official_website-2ea44f?style=for-the-badge)](https://basefinder.basefinder-client.workers.dev/)

[![Release](https://img.shields.io/github/v/release/yigitemre65/basefinder-client?include_prereleases&label=release&color=8b5cf6)](https://github.com/yigitemre65/basefinder-client/releases)
![Status: beta](https://img.shields.io/badge/status-beta-orange)
![Minecraft Java 26.3](https://img.shields.io/badge/Minecraft_Java-26.3-3c8527)
![Fabric Loader 0.19.5+](https://img.shields.io/badge/Fabric_Loader-0.19.5%2B-dbd0b4)
![Java 25+](https://img.shields.io/badge/Java-25%2B-e76f00)

[![VirusTotal: 0/66 clean](https://img.shields.io/badge/VirusTotal-0%2F66_clean-brightgreen?style=for-the-badge&logo=virustotal)](https://www.virustotal.com/gui/file/831470a2221f5f19201d1370cbfbbbc720ad5b76b99cedb842bdc33ed729b4bd)

[Website](https://basefinder.basefinder-client.workers.dev/) ·
[Discord](https://discord.gg/7cTvf3f2k6) ·
[YouTube](https://www.youtube.com/@basefinderclient) ·
[All releases](https://github.com/yigitemre65/basefinder-client/releases) ·
[Changelog](CHANGELOG.md)

</div>

> [!WARNING]
> **Many servers, including DonutSMP, forbid X-Ray, ESP and combat automation.** Auto RTP is automation too. Using these features on such
> servers can get you banned. Read the server rules first. You use this mod at your own risk.

> [!NOTE]
> **This is a BETA release.** Expect bugs, unfinished features and breaking changes between versions.

## Contents

- [Screenshots](#screenshots)
- [Features](#features)
- [Requirements](#requirements)
- [Installation](#installation)
- [Is it safe?](#is-it-safe)
- [Privacy and network use](#privacy-and-network-use)
- [FAQ](#faq)
- [Known issues and limitations](#known-issues-and-limitations)
- [Roadmap](#roadmap)
- [Help and feedback](#help-and-feedback)
- [License](#license)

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

## Features

BaseFinder is a client-side mod focused on finding bases, stashes and player activity, plus a set of PvP and
quality-of-life tools. The economy helpers (shop, spawner selling, orders, auction tools) are made for DonutSMP.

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
- **Auto RTP**: repeats your RTP command, scans each spot, then stops and alerts you at a base above your score limit or
  a block you picked, or once you land close enough to a position you entered. Off by default; check the server rules first, automation can get you banned.
- **X-Ray** (cage style), **Fullbright**, **Freecam**, **Free Look**, **Zoom**, **No Fog**.

<details>
<summary><b>PvP</b></summary>

- **Pro PvP** (hold-key package: totem, crystals, obsidian, sword combo, gapple, pearl escape).
- **Auto Totem**, **Crystal Macro**, **Auto Crystal**, **Anchor Macro / Double / Safe Anchor**, **Predict Double Hand**,
  **TriggerBot**, **AimAssist**, **Pearl Chase**, **Key Pearl**, **Auto Mace**, **Shield Breaker**, **Hitboxes**,
  **Jump Reset**, **Target HUD**, **Friends / Teams**.

</details>

<details>
<summary><b>Utilities</b></summary>

- **Screenshot** and **Screen Recorder**: one key each. Videos are MP4 with game sound (Windows only). You choose what to hide:
  name, coordinates, money, chat, scoreboard or the whole HUD.
- **Skin Changer**: changes your skin on your own screen only: a player name, a PNG file or a random skin with one key.
- **Music Player** (Windows only): shows and controls the song playing in Spotify, your browser or another player. It can also
  show a YouTube or Spotify window inside the game.
- **Streamer Mode**: hides your name and coordinates on screen while you record or stream.
- DonutSMP helpers (shop, spawner sell, orders, auction tools), **Auto Tpa**, **Staff Alert**, **Waypoints**,
  **Printer**, **Auto Enchant**, **Farm Optimizer**, HUD widgets (coordinates, stats, keybinds, notifications).

</details>

**Languages:** English, Turkish, Spanish and Brazilian Portuguese. The mod follows the game language.

## Requirements

| | |
|---|---|
| Minecraft | Java Edition **26.3** |
| [Fabric Loader](https://fabricmc.net/use/installer/) | **0.19.5** or newer |
| [Fabric API](https://modrinth.com/mod/fabric-api) | the build for 26.3 |
| Java | **25** or newer |
| Sodium | optional, supported |

BaseFinder is client-side only. It does not need to be installed on the server.

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 26.3.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) and
   [basefinder-1.0.10-beta.jar](https://github.com/yigitemre65/basefinder-client/releases/download/v1.0.10-beta/basefinder-1.0.10-beta.jar)
   into `.minecraft/mods`.
3. Start the game and press `Right Shift` to open the **ClickGUI**. The **Info** page there explains every module in detail.

**Updating:** close Minecraft, delete the old BaseFinder jar from `.minecraft/mods`, then add the new one.
Your settings and saved bases are kept.

## Is it safe?

**Only download the mod from the [official website](https://basefinder.basefinder-client.workers.dev/) or this GitHub page.** Jars sent to you in DMs or posted on other sites are not official.

The release jar was scanned on VirusTotal: **0 of 66 antivirus engines flagged it**
([full report](https://www.virustotal.com/gui/file/831470a2221f5f19201d1370cbfbbbc720ad5b76b99cedb842bdc33ed729b4bd)).
To check that your download is the official file, compare its SHA-256 hash:

```
831470a2221f5f19201d1370cbfbbbc720ad5b76b99cedb842bdc33ed729b4bd  basefinder-1.0.10-beta.jar
```

On Windows: `certutil -hashfile basefinder-1.0.10-beta.jar SHA256`

You can also check your jar on the [website](https://basefinder.basefinder-client.workers.dev/#safety). The file is not uploaded.
Modified jars are not supported and do not work.

## Privacy and network use

- **Anonymous user count.** The mod sends a small signal to the developer when you join a world or server and one when you
  leave, to count how many people use it. It contains only a random number for your installation, the mod version and whether
  you joined or left, never your name, server, coordinates, saved bases or settings. The counter does not store your IP address.
  It is always on and cannot be turned off.
- **Update check.** When you join a world or server, the mod reads the latest version number from its website. If yours
  is older, it shows one line in your chat. It sends no information about you and downloads nothing. It is always
  on and cannot be turned off.
- **Market prices.** The mod contacts the DonutSMP API (`api.donutsmp.net`) only while the **Market** module is on and you have
  entered your own API key.
- **Skins.** When you use a player name or a random player's skin in **Skin Changer**, the mod asks Mojang's servers for it. For
  random skins it sends made-up names. It sends nothing about you.
- **Video window.** Only when you open a video in **Music Player**, the mod starts Edge or Chrome with a separate profile. It shows
  that window's picture in the game and does not read your normal browser, cookies or tabs. The site you open there works as in
  any browser and has its own privacy rules.
- **Music.** Music Player reads the song title, artist and cover from Windows and sends them nowhere.
- **Recordings stay on your computer.** Screen Recorder uses the video encoder built into Windows, records only the game's own
  sound (not your microphone or other apps) and uploads nothing.
- **Links open only when you ask.** The Discord button asks for confirmation before it opens your browser.
- **Your data stays on your computer**, in `.minecraft/config/basefinder.properties` and `.minecraft/config/basefinder/`.

> [!IMPORTANT]
> Your DonutSMP API key is saved as plain text in `basefinder.properties` **and in every saved profile**
> (`config/basefinder/profiles/`). Before you share one of these files, delete the value after `market.apikey=`.
> The other files in `config/basefinder/` can contain base coordinates and server addresses.

## FAQ

**Can I get banned?**
Yes, it is possible. Many servers forbid X-Ray, ESP and combat automation. The developer uses the mod daily on
DonutSMP and has had no bans, but that is not a guarantee: anti-cheats change, and combat automation is riskier than
the finder features.

**Is BaseFinder affiliated with DonutSMP?**
No. It is tested there, but it is not affiliated with or endorsed by DonutSMP.

**Which Minecraft versions are supported?**
Only Java Edition 26.3 with Fabric.

**The menu does not open, or another client uses the same key.**
Change the key in Minecraft's **Controls** screen, or in **Settings → Menu key** inside the ClickGUI.

**Where are my settings saved?**
In `.minecraft/config/basefinder.properties`.

**Is it open source?**
No. BaseFinder is closed source and all rights are reserved. Every official jar has a SHA-256 hash in its release notes. See [License](#license).

## Known issues and limitations

- This is a beta: features can change or break between versions.
- Base Finder can only scan chunks that the server has sent to your client.
- Auto RTP has only been tested in singleplayer. If your server uses a different command for the Nether or the End, change
  it in the module's settings.
- Auto Totem's optional "Open inventory, equip totem, close" mode is new in 1.0.2-beta, off by default and has not been
  tested on real servers yet. You can't move or attack for a moment while it runs.
- Streamer Mode does not hide coordinates with fewer than 4 digits by default. You can lower the limit to 3 in its settings.

Found something else? [Report it](https://github.com/yigitemre65/basefinder-client/issues/new/choose).

## Roadmap

Plans can change, and there are no fixed dates.

- **Auto Enchant** (planned): fix it getting stuck when your inventory is full.

Ideas are welcome in `#suggestions` on [Discord](https://discord.gg/7cTvf3f2k6).

## Help and feedback

- **Questions, ideas and help:** [Discord](https://discord.gg/7cTvf3f2k6)
- **Bugs and crashes:** [GitHub Issues](https://github.com/yigitemre65/basefinder-client/issues/new/choose) or Discord.
  Please attach `.minecraft/logs/latest.log`.
- **Security problems:** please don't post them publicly, see [SECURITY.md](SECURITY.md).
- **Contributing:** see [CONTRIBUTING.md](CONTRIBUTING.md).

## License

**All rights reserved.** BaseFinder is closed source. Copying, modifying, redistributing,
re-uploading or using this software (in whole or in part) in other projects is **not permitted** without written
permission from the author. See [LICENSE](LICENSE).

Third-party: the bundled Poppins font is licensed under the SIL Open Font License (`LICENSE-Poppins-OFL.txt`).
