# CurseForge page: Enchantment Config

Paste each part into the matching field on CurseForge. Nothing has been uploaded.

## Project settings

- **Name:** Enchantment Config
- **Summary** (CurseForge allows 50 to 300 characters):
  Configure every enchantment and every way to get one: levels, weights, conflicts, supported items, anvil, grindstone, enchanting table, villager trades, loot and mob gear. Works with modded enchantments. Server-side config with commands, presets and an optional GUI.
- **Main category:** Magic
- **Additional categories:** Server Utility, Utility & QoL
- **License:** MIT License
- **Source:** https://github.com/faganmirzayev/enchantment-config-mod
- **Issues:** https://github.com/faganmirzayev/enchantment-config-mod/issues
- **Logo:** `release/icon-512.png`
- **Description editor:** switch it to Markdown, then paste the description below.

## File upload (1.0.0)

- **File:** `build/libs/enchanmentconfig-1.0.0.jar` (not the `-sources` jar)
- **Display name:** Enchantment Config 1.0.0
- **Release type:** Release
- **Game version:** 26.4
- **Mod loader:** Fabric
- **Java:** 25
- **Environment:** Server (required), Client (optional)
- **Relations:**
  - Fabric API: Required Dependency
  - YetAnotherConfigLib (YACL): Optional Dependency
  - Mod Menu: Optional Dependency
- **Changelog:** paste the 1.0.0 section of `CHANGELOG.md` (Markdown).

## Description

```markdown
# Enchantment Config

**Configure every enchantment, and every way to get one.** One config file, a set of commands and an optional in-game screen for everything enchanting. Modded enchantments are included automatically.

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
- **Villager book prices**, **loot** enchant chance and levels, and **mob equipment** chance and power.
- **Existing items**: leave them, clamp levels to the new max, or strip what's over it.

## Tools
- `/enchconfig` commands for everything. Anyone can read the settings; only operators can change them.
- **Presets**: Vanilla, Balanced, Overpowered and Hardcore, plus your own.
- **Share strings** and exported files, to copy a setup between servers.
- **Balance warnings** for risky combinations and levels where vanilla formulas break.
- **In-game GUI** with search and filters (YACL and Mod Menu are optional).
- **Book descriptions** under each enchantment on enchanted books.

## Server and client
**Required on the server** (or in singleplayer), **optional on clients**. The server enforces every rule. Clients with the mod see the exact anvil costs and table previews the server uses.

## Good to know
- `max_level` and `weight` apply after a world or server restart. Everything else applies right away or on reload.
- A broken config file never wipes your settings.
- Settings for enchantments from a removed mod are kept.
- Mods that grant enchantments with their own code aren't covered by the per-source switches.

Config file: `config/enchanmentconfig.json`. The full documentation is in the [README on GitHub](https://github.com/faganmirzayev/enchantment-config-mod#readme).

Requires Fabric API. Minecraft 26.4. MIT licensed.
```
