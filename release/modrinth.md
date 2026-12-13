# Modrinth page: Enchantment Config

Paste each part into the matching field on Modrinth. Nothing has been uploaded.

## Project settings

- **Name:** Enchantment Config
- **Slug (suggested):** enchantment-config
- **Summary** (Modrinth allows 256 characters):
  Configure every enchantment and every way to get one: levels, weights, conflicts, supported items, anvil, grindstone, enchanting table, trades, loot and mob gear. Works with modded enchantments. Server-side, with commands, presets and a GUI.
- **Categories:** Game Mechanics, Magic, Utility (additional: Management)
- **Client side:** Optional
- **Server side:** Required
- **License:** MIT
- **Source code:** https://github.com/faganmirzayev/enchantment-config-mod
- **Issue tracker:** https://github.com/faganmirzayev/enchantment-config-mod/issues
- **Icon:** `release/icon-512.png` (the same artwork as the in-jar 128×128 icon)

## Version upload (1.0.0)

- **File:** `build/libs/enchanmentconfig-1.0.0.jar` (not the `-sources` jar)
- **Version number:** 1.0.0
- **Version title:** Enchantment Config 1.0.0
- **Release channel:** Release
- **Loaders:** Fabric
- **Game versions:** 26.4
- **Dependencies:**
  - Fabric API: required
  - YetAnotherConfigLib (YACL): optional
  - Mod Menu: optional
- **Changelog:** paste the 1.0.0 section of `CHANGELOG.md`.

## Description

```markdown
**Configure every enchantment, and every way to get one.** Enchantment Config gives server owners and modpack makers one config file, a set of commands and an optional in-game screen for everything enchanting. Modded enchantments are included automatically.

## Per enchantment
- **Enable or disable** any enchantment. A disabled one is no longer offered by the enchanting table, loot, villagers or mob gear.
- **Max level** (up to 255) and **weight** (how often it is rolled).
- **Supported items**: allow Looting on axes, or keep Mending off elytra.
- **Conflicts**: allow Sharpness with Smite, or make two modded enchantments exclusive. One switch turns off every conflict.
- **Sources**: switch an enchantment off for villager trades, loot or mob equipment separately, and cap the level librarians sell.

## Global rules
- **Anvil**: raise or remove "Too Expensive!", change the prior-work penalty, make books or items cheaper, and choose whether two equal levels combine.
- **Grindstone**: XP refund, and *transfer to book* to keep enchantments instead of destroying them.
- **Enchanting table**: lapis and level cost per slot, bookshelf multiplier and cap, minimum and maximum enchantments per roll, and a preview of every enchantment a slot gives.
- **Enchantability** per material or item.
- **Villager book prices**, **loot** enchant chance and levels (chests, fishing, mob drops), and **mob equipment** chance and power.
- **Existing items**: leave them, clamp levels to the new max, or strip what's over it.

## Tools
- `/enchconfig` commands for everything. Anyone can read the settings; only operators can change them.
- **Presets**: Vanilla, Balanced, Overpowered and Hardcore, plus your own.
- **Share strings** (`EC1:...`) and exported files, to copy a setup between servers.
- **Balance warnings**, for example when protection types can stack, Mending meets Infinity, or Lure goes high enough to break fishing.
- **In-game GUI** with search and filters (YACL for the detailed editors, Mod Menu for the button; both optional).
- **Book descriptions**: a short explanation under each enchantment on enchanted books.

## Server and client
The mod is **required on the server**, or in singleplayer, and **optional on clients**. Every rule is enforced by the server. Clients with the mod receive the server's settings, so anvil costs, table previews and the GUI match the server exactly.

## Good to know
- `max_level` and `weight` apply after a world or server restart. Everything else applies right away or on reload.
- A broken config file never wipes your settings: the last good settings stay active and the file isn't overwritten.
- Settings for enchantments from a removed mod are kept, so they come back if you reinstall it.
- Mods that grant enchantments with their own code, instead of vanilla's loot and enchanting systems, aren't covered by the per-source switches.

The config file is `config/enchanmentconfig.json` (the missing "t" is part of the mod ID). The full option list and commands are in the [README](https://github.com/faganmirzayev/enchantment-config-mod#readme).

Requires Fabric API. Made for Minecraft 26.4. MIT licensed.
```
