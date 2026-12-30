# Changelog

All notable changes to the mod are listed here, newest first. Downloads are on the
[Releases page](https://github.com/yigitemre65/basefinder-client/releases).

## 1.0.10-beta - 2026-12-30

### Changed
- Better protection against modified and fake copies of the mod. A modified jar does not work.
- Safer update notice.
- You can check on the [website](https://basefinder.basefinder-client.workers.dev/#safety) if your jar is the official one.

## 1.0.9-beta - 2026-12-28

### Added
- **Skin Changer** (Render): changes your skin on your own screen only, for making videos. Use a player name or a PNG file, for
  yourself, other players or everyone. Others keep seeing your real skin. Looking up a player name asks Mojang's servers.
  One key gives you a random skin, from any player, the players on the server or your own folder. Random skins are not filtered.
- **Music Player** (Misc): a card with the title, artist, cover and time of the song playing in Spotify, YouTube Music, your browser
  or another player, with keys and buttons for play/pause, next and previous. No login needed. Windows only.
  The card has three sizes, a scale and a key to shrink it. A larger player screen adds seeking, shuffle, repeat and volume;
  which of them work depends on the player.
- **Video in the game** (Music Player, optional): opens YouTube, Spotify or another supported site in a separate Edge or Chrome
  window with its own profile and shows that window's picture in the game. Drag over the picture to keep only the video.
- **Auto RTP** can now look for a position: enter X Z and a distance, and it stops once you land close enough.

### Fixed
- Skins and capes that failed to load because the texture server refused plain http are now downloaded over https.

## 1.0.8-beta - 2026-12-27

### Added
- **Screenshot** and **Screen Recorder** (Misc). Each works with one key. Videos are MP4 with the game's sound only, saved
  in Videos/BaseFinder; nothing is uploaded and no extra program is needed. In both you can choose what to hide: your name,
  coordinates, money, chat, the scoreboard or the whole HUD. Recording works on Windows only.
- **Spanish and Brazilian Portuguese.** The menus, settings, alerts and key names are translated. The mod follows the game
  language, or you can pick one in Interface Theme > Language. The long "How it works" texts are still in English,
  and no native speaker has checked the translations yet.

### Changed
- **Update Notifier** is now always on and cannot be turned off. It still only reads the version number and sends nothing
  about you.

## 1.0.7-beta - 2026-12-26

### Added
- **Update Notifier**: tells you in chat when a newer version is out, at most once per version each time you start the game.
  It only reads the version number from the website. On by default; turn it off in Misc > Update Notifier.
- Each release is now also scanned on [Modgrade](https://modgrade.com/), next to VirusTotal. The result is linked in the
  release notes and on the website.

## 1.0.6-beta - 2026-12-26

### Added
- Mod icon, shown in mod lists.

### Changed
- **User Count** is now always on and can no longer be turned off, including for players who had turned it off. What it sends
  has not changed: a random number for your installation, the mod version and whether you joined or left.

### Fixed
- **X-Ray**: ores and valuable blocks enclosed on every side are now drawn.
- The version number in the menu now always matches the installed version.

## 1.0.5-beta - 2026-12-25

### Added
- **Alert Sounds**: each alert now has its own short tune, so you can tell a large base, a bastion, a sale or a staff warning apart
  without looking. Danger alerts interrupt the others. Set each alert to its new tune, the default sound or off in
  Misc > Alert Sounds.

### Changed
- **User Count**: the mod no longer sends a signal every 5 minutes. It sends one when you join a world or server and one when you
  leave. The signal contains the same random number and mod version, plus whether you joined or left.

## 1.0.4-beta - 2026-12-25

### Added
- **User Count**: the mod sends an anonymous signal every 5 minutes while you are in a world, so the developer can see how many
  people use it. It contains only a random number for your installation and the mod version. On by default; turn it off in
  Misc > User Count.

## 1.0.3-beta - 2026-12-24

### Added
- **Auto RTP**: repeats your RTP command, scans each spot, then stops and alerts you at a base above your score limit or a
  block you picked. It also stops on low health, after 3 failed teleports and at a teleport limit. Off by default.
  Suggested by a community member on Discord.
- **New menu**: glass panels, module cards with their own icons, search, live settings next to the list and short
  animations. Animations can be turned off in Settings.
- **How it works** tab for every module: what it does, how and what its limits are, in English and Turkish.
- Card on screen when Base Finder finds a base.

### Changed
- Boxes around bases, players and mobs have bright corners and thin edges. Names, health and distance are small labels
  that stay readable at any distance. Base cards, the chunk map and the module lists use the same glass style.
- The Base Finder list on screen is much smaller: one line per base, up to 3 bases.
- Base Finder no longer shows the same details in three places. The list, the label on the base and the card you get when
  you look at it have separate switches, and only the list is on by default. They replace the HUD list, Waypoint labels and
  Why marked card settings, so set them once again.
- The card, chat message and sound for a new base have separate switches, plus position, time and minimum score settings.
- The menu no longer freezes for a moment the first time you open it, and the menu and HUD take much less time per frame.
- English texts now use the right singular and plural: 1 site, 2 sites.
- The Discord invite in chat appears once each time you start the game, in the first world you join. Only you see it.
- Gold is the new default theme. The earlier themes are still there.
- Block clicking, TriggerBot timing, AimAssist and the packet filter were rewritten. Your saved settings are kept.
- Clearer names for the AimAssist settings.

### Removed
- **AutoTool** and **AutoSprint**.
- Leftover code and texts of modules that no longer exist.

### Licensing
- Parts of earlier versions were adapted from a third-party project whose license does not fit this one. Those parts were
  removed or rewritten from scratch.

## 1.0.2-beta - 2026-12-23

### Added
- Auto Totem: optional "Open inventory, equip totem, close" mode. Off by default.
- Discord button in the menu, and a one-time invite message in chat that only you can see.

### Fixed
- Auto Totem now refills the hotbar slot of a totem that popped in your hand.

## 1.0.1-beta - 2026-12-20

### Added
- Streamer Mode: hides your own name and large numbers that look like coordinates on your screen.

## 1.0.0-beta - 2026-12-15

- First public beta.
