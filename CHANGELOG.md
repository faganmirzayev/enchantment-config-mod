# Changelog

## 1.0.0 (Minecraft 26.4, Fabric)

The first release.

### Enchantments
- Enable or disable any enchantment, vanilla or modded. Disabled enchantments are removed from the enchanting table, loot, villager trades and mob equipment.
- Max level (up to 255) and weight for each enchantment.
- Add or remove supported items, and add or remove conflicts. A global `no_conflicts` switch lets every enchantment combine.
- Per-source switches (villager trades, loot, mob equipment) and a villager trade level cap for each enchantment.

### Global rules
- Anvil: "Too Expensive!" cap or no cap, prior-work penalty, book and item cost multipliers, same-level upgrade.
- Grindstone: XP refund multiplier and "transfer to book".
- Enchanting table: lapis and level cost for each slot, bookshelf multiplier and cap, minimum and maximum enchantments per roll, and an option to show every enchantment a slot will give.
- Enchantability for each material or item.
- Villager book prices, loot enchant chance and level multiplier by category, and mob equipment chances and power.
- An existing-items policy (leave, clamp or strip) for items made before a change.

### Tools
- `/enchconfig` commands for every setting, with read access for everyone and edits for operators.
- Built-in presets (Vanilla, Balanced, Overpowered, Hardcore) and user presets.
- Share strings and exported files.
- Balance warnings, including levels where vanilla formulas break (Quick Charge 5+, Lure 6+).
- An in-game GUI (YetAnotherConfigLib for the detailed screens, Mod Menu for a button; both optional).
- Descriptions under the enchantments of enchanted books.

### Robustness
- A bad config value is logged and clamped or ignored. If the file is broken, the last good settings are kept and the file is not overwritten.
- Older config formats are migrated automatically, and a backup is kept.
- Settings for enchantments from removed mods are kept in the file.
- Deleting the config and reloading regenerates it with the defaults.
- The config sent to clients is compressed. A config still too large to send (over 8 MiB compressed) is applied on the server and logged, and clients fall back to vanilla predictions instead of being disconnected.
- Enchanting power far above vanilla's range (big bookshelf or mob power settings) rolls enchantments at their max level instead of nothing.
- Lowering an enchantment's `trade_max_level` also lowers trades villagers already offer, the next time a player trades with them.
