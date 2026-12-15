# Block ESP (Fabric, Minecraft 1.21.11)

Client-side only. Nothing is sent to the server.

## Controls
- **X** = toggle ESP on/off (rebindable)
- **Right Shift** = open the menu (rebindable) or type `/blockesp menu`

## Menu
- Blocks tab: search every Minecraft block A-Z, click to add/remove,
  click a tracked block to change its colour (palette, R/G/B sliders, Auto).
- Settings tab: ESP on/off, all-blocks mode, range, opacity,
  presets (Ores / Nether / Valuables), clear all, reset colours.
- Everything is saved in `config/blockesp.txt` (format: `block_id=#RRGGBB`).

## Commands
`/blockesp menu | toggle | add <block> | remove <block> | list | clear | range <4-128> | all on|off`

## Build
1. Install JDK 21.
2. In this folder run `gradle wrapper --gradle-version 9.2.1` once, then `./gradlew build`.
3. Jar: `build/libs/blockesp-1.0.0.jar` -> put in `mods/` with Fabric API.
4. Dev test: `./gradlew runClient`.

If a dependency version is not found, update `loader_version`, `loom_version`,
`fabric_version` in gradle.properties to the newest 1.21.11 ones.
