# Enchantment Config

A Fabric mod for Minecraft 26.4 that lets server owners and modpack makers configure every enchantment, and every way to get one, from one config file, with commands or with an in-game screen.

It works with enchantments added by other mods and data packs, and every rule is enforced by the server. The mod is optional on clients: the server only sends its settings to clients that have it, and those clients show the same anvil costs and table previews the server uses.

## Features

**Per enchantment** (vanilla and modded)
- Enable or disable it. A disabled enchantment is no longer offered by the enchanting table, loot, villagers or mob gear. Items that already have it keep it unless you choose otherwise.
- Max level (1 to 255) and weight (how often it is rolled).
- Supported items: add or remove items that can take it.
- Conflicts: make two enchantments incompatible, or let incompatible ones combine. A global `no_conflicts` switch allows every combination.
- Sources: switch each enchantment off separately for villager trades, loot and mob equipment, and cap the level villagers sell it at.

**Global rules**
- **Anvil**: the "Too Expensive!" cap (or no cap), the prior-work penalty, cost multipliers for books and for items, and whether two equal levels combine into the next level.
- **Grindstone**: the XP refund, and "transfer to book", which moves an item's enchantments onto a plain book instead of destroying them.
- **Enchanting table**: lapis and level cost for each slot, bookshelf multiplier and cap, the minimum and maximum number of enchantments per roll, and an option to show every enchantment a slot will give.
- **Enchantability**: per material or per item; 0 makes an item unenchantable.
- **Villager trades**: price multiplier and min/max price for enchanted books.
- **Loot**: enchant chance and level multiplier for chests, fishing, mob drops and other loot.
- **Mob equipment**: weapon and armor enchant chance, power range, and whether difficulty scales it.
- **Existing items**: `leave` items alone, `clamp` levels above the new max, or `strip` them. Disabled enchantments are removed when the policy is `clamp` or `strip`.

**Tools**
- Built-in presets: Vanilla, Balanced, Overpowered and Hardcore. You can also save your own.
- Share strings (`EC1:...`) and exported files, so you can copy a setup between servers.
- Balance warnings, such as protection stacking, Mending plus Infinity, or levels where vanilla formulas break (Quick Charge 5+ loads instantly, Lure 6+ stops fish from biting).
- Short descriptions under the enchantments of enchanted books (a client option).

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer for Minecraft 26.4, on Java 25.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) and this mod in the `mods` folder of the server, and of the client for singleplayer.
3. Optional on the client: [YetAnotherConfigLib](https://modrinth.com/mod/yacl) for the detailed settings screens, and [Mod Menu](https://modrinth.com/mod/modmenu) for a config button in the mod list.

| Where | Needed? | What it adds |
| --- | --- | --- |
| Server (or singleplayer) | Required | Applies all rules |
| Client | Optional | Correct anvil cost and table previews, the GUI, book descriptions |

## Configuration

The file is `config/enchanmentconfig.json`. It is created the first time a world loads and lists every loaded enchantment with its data pack defaults. The `enchanmentconfig` spelling is intentional; it is the mod ID.

```json
{
  "config_version": 4,
  "no_conflicts": false,
  "anvil": { "too_expensive_enabled": true, "too_expensive_cap": 40, "prior_work_penalty_multiplier": 1.0, "book_cost_multiplier": 1.0, "item_cost_multiplier": 1.0, "same_level_upgrade": true },
  "grindstone": { "xp_refund_multiplier": 1.0, "transfer_to_book": false },
  "enchanting_table": { "lapis_cost_1": 1, "level_cost_1": 1, "bookshelf_multiplier": 1.0, "bookshelf_cap": 15, "min_enchantments": 1, "max_enchantments": 0, "show_all_enchantments": false },
  "existing_items": { "policy": "leave" },
  "enchantability": { "materials": {}, "items": {} },
  "villager_trades": { "book_price_multiplier": 1.0, "book_min_price": 1, "book_max_price": 64 },
  "loot": { "chests": { "enchant_chance": 1.0, "level_multiplier": 1.0 } },
  "mob_equipment": { "weapon_chance": 0.25, "armor_chance": 0.5, "scale_with_difficulty": true, "min_power": 5, "max_power": 22 },
  "enchantments": {
    "minecraft:sharpness": {
      "enabled": true,
      "max_level": 5,
      "weight": 10,
      "supported_items": { "add": [], "remove": [] },
      "conflicts": { "add": [], "remove": [] },
      "trade_max_level": null,
      "sources": { "villager_trades": true, "loot": true, "mob_equipment": true }
    }
  }
}
```

(Shortened. The generated file has every field and every enchantment.)

- A bad value is logged and clamped or ignored, and the rest of the file still loads. If the file isn't valid JSON at all, the previous settings stay active and the mod won't overwrite the file until you fix it.
- Older config formats are migrated automatically, and the old file is kept as `enchanmentconfig.json.v<N>.bak`.
- If you delete the file and run `/enchconfig reload` (or `/reload`), it is regenerated with the defaults.
- Entries for enchantments that aren't loaded, for example from a mod you removed, are kept, so they come back if you reinstall that mod.

### When changes apply

| Setting | Applies |
| --- | --- |
| `max_level`, `weight` | After a world or server restart (the enchantment registry is only built then) |
| `enabled`, enchantability | On the next data pack reload; the commands and GUI do this for you |
| `trade_max_level` | New trades immediately; existing trades the next time a player opens trading with that villager (prices stay as rolled) |
| Everything else | Immediately |

## Commands

Anyone can read the settings. Changing them requires operator permission (level 2).

```
/enchconfig list
/enchconfig get <enchantment> [setting]
/enchconfig set <enchantment> enabled|max_level|weight|trade_max_level <value>
/enchconfig set <enchantment> supported_items_add|supported_items_remove <item>
/enchconfig set <enchantment> conflicts_add|conflicts_remove <enchantment>
/enchconfig set <enchantment> sources.villager_trades|sources.loot|sources.mob_equipment <true|false>
/enchconfig set global no_conflicts <true|false>
/enchconfig get|set anvil|grindstone|enchanting_table|existing_items|villager_trades|loot|mob_equipment <option> [value]
/enchconfig set enchantability item <item> <0-255>
/enchconfig set enchantability material <repair tag> <0-255>
/enchconfig reset <enchantment>|all|enchantability
/enchconfig preset list|apply <name>|save <name>|delete <name>
/enchconfig export string|file <name>
/enchconfig import string <EC1:...>|file <name>
/enchconfig reload
```

Loot options are per category, for example `/enchconfig set loot fishing.level_multiplier 2`. Presets you save go to `config/enchanmentconfig/presets/`, and exports go to `config/enchanmentconfig/exports/`.

## In-game screen

Open it from Mod Menu, or bind the "Open Enchantment Config" key in Controls (unbound by default). The list can be searched and filtered by mod and by item type. With YACL installed you also get detailed editors for each enchantment and for the global sections. The screen sends commands to the server, so it works on dedicated servers for operators, and it's read-only for everyone else.

The client's own setting (book descriptions) is in `config/enchanmentconfig-client.json`.

## Compatibility

- Tested with Fabric API alone, and with Enchantments Encore, Enchants Plus and Elemental Enchantments installed together (188 extra enchantments).
- Modded enchantments are handled like vanilla ones. Mods that roll enchantments through vanilla's loot functions, enchantment providers and tags follow the source rules.
- A mod that hands out enchantments with its own code instead of vanilla's systems bypasses the source rules. The enable switch, levels and conflicts still apply.

## Building

```
./gradlew build                # mod jar in build/libs
./gradlew runClientGameTest    # in-game test suite (starts a real client and a dedicated server)
```

## License

MIT; see [LICENSE](LICENSE).
