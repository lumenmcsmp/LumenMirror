# Changelog

## 0.8.0
- Commands: everything the mod offers now hangs from the single `/lumen` root (see the table in LumenMC `docs/COMANDOS.md`). The old `/lumen*` roots are gone, with no aliases.

## 0.7.0
- Mirror list: six orders (favorites first, A-Z, Z-A, category, dimension, reachable first), filters by category, dimension and favorites, and a star on every row to mark favorites (saved on the client in `config/lumenmirror-favorites.json`).

## 0.6.2
- Fix: sneaking on a lodestone with a damaged Mending mirror let the vanilla compass link itself to it; on a lodestone the mirror opens again (mending still works in the air and on other blocks).

## 0.6.1
- Sneak + right click on a damaged mirror that has Mending now leaves the click to LumenMending (repair with XP) instead of opening the mirror. Undamaged, without Mending, or not sneaking: it opens as before. Same on a lodestone.

## 0.6.0
- The mirror now has the durability of an iron pickaxe (250, was 64) and takes **Unbreaking** and **Mending** (anvil with books, and the enchanting table). Unbreaking really saves points: each point a trip costs is rolled like a tool. Other enchantments still refuse it; a plain compass is untouched.
- Mirrors made before 0.6.0 are raised to 250 the first time their owner uses one (damage already taken is kept).
- The anvil repair rule now lets enchanted books through; a full repair from broken takes 5 ender pearls (each gives a quarter of the durability).

## 0.5.0
- After a trip the mirror shows the cooldown bar of vanilla items (own group `lumenmirror:magic_mirror`, ordinary compasses are not affected), also after relogging or respawning. Existing mirrors get it.
- Ender pearl teleport sound and portal particles where you leave and where you arrive.

## 0.4.1
- Fixed: place names of 61 to 64 characters were accepted by the mirror and then refused by the panel. The limit is now 60, in the dialog and on the server.

## 0.4.0
- New `panelConnection` option, **off by default** (also for existing configs). Off: using the mirror goes straight to the respawn point (vanilla logic, no anchor charge used, world spawn with a warning when the bed or anchor is missing), with the usual cooldown, cost and combat rules; saved places, the local file, saving and the Place Marker are disabled.
- Any player can create places from the game (button and Place Marker); changing an existing one stays operator only. New `savingOpsOnly` option (off) restores the old restriction.
- Whoever placed a marker can remove it. A non-operator reusing a marker spot with other data gets a clear message.
- The marker respects adventure mode and spawn protection; removing a marker while its save is still in flight no longer returns the item twice, and a refund for a player who left or died is dropped at the spot.
- New operator commands `/lumenmirror reload` and `/lumenmirror panel [on|off]`.
- Fixed: a `lumenmirror.json` that could not be read was overwritten with the defaults.
- The panel mod was renamed: now `lumenmc-server` 1.12.0 or newer (API `dev.lumenmc.server.api.LumenMCPlacesApi`).
- The mirror's tooltip is now "Right-click to travel".

## 0.3.2
- Fixed: the Magic Mirror and the Place Marker were consumed as vanilla compass / echo shard (map, recovery compass, grid repair of two mirrors), by hand or in a crafter. No recipe matches while one of them is in the grid (server mixin `RecipeManagerMixin`). The mirror's own recipe and the anvil repair are unchanged.
- Fixed: a cartographer could take the mirror as the compass of a trade. Trade costs that do not ask for components no longer accept the mirror or the marker (`ItemCostMixin`).
- Tests: crafting table, 2x2 grid, crafter block and trade regressions in the headless server test.

## 0.3.1
Bug pass.
- Anvil: a plain compass no longer repairs a Magic Mirror (about 7 points for the price of a compass). A small server mixin (`AnvilMenuMixin`) leaves the anvil without a result when a mirror is on the left and the right item is neither a repair material (tag `lumenmirror:repair_materials`) nor another mirror. The mod stays optional on clients; the mixin only runs logic on the server's anvil menus.
- Fixed a server crash: a `markers.json` with an invalid dimension id (hand edit) threw inside the 10-second marker cleanup, in the server tick. Bad entries are now skipped.
- `cooldowns.json` and `markers.json` that cannot be read are kept aside as `*.corrupt-<time>` instead of being overwritten by the next save.
- A cooldown can never lock a player longer than one full cooldown, even if the game clock went backwards (restored backup, copied file).
- A place whose dimension id is longer than 64 characters is ignored; it used to break the open-mirror packet for everyone who opened the list.
- Saving places: a backend that never answers now fails after 30 s instead of leaving the player "busy" until restart; a SlayCraft Server version without the places API (a linkage error) counts as "unavailable" instead of crashing the use event.
- Tests: regression tests for all of the above (unit and the headless server test). `-PtestPort=N` sets the server test port.

## 0.3.0
- No client is required any more: LumenMirror registers nothing (no items, blocks, entities, menus, data components). The Magic Mirror is a vanilla compass and the Place Marker a vanilla echo shard, identified by `custom_data` and carrying name, lore, durability (`max_damage`), `repairable` and `custom_model_data` components. Clients without the mod (vanilla or Fabric) join normally. `lumenmirror:magic_mirror` / `lumenmirror:place_marker` no longer exist as item ids (not installed anywhere yet, so no migration).
- Recipe now produces the compass with those components (`result.components`). Anvil repair, durability costs, cooldown, broken state and the rest of the rules are unchanged.
- Resource pack: `assets/minecraft/items/compass.json` and `echo_shard.json` switch on `custom_model_data` for clients with the mod (own model, broken texture); the vanilla models stay as fallback.
- Chat fallback for clients without the mod: using the mirror prints a clickable numbered list of reachable places that runs the internal `/lumenmirror go <id>`, with the same server checks as the screen.
- Use handled with Fabric use events instead of Item subclasses; a mirror used on a lodestone no longer links the compass.
- New operator command `/lumenmirror give mirror|marker [player]` (the items are no longer in the creative tab).
- Lore "broken" line removed (tooltips are static components now).
- Tests: no `lumenmirror` entry in any built-in registry, identification by `custom_data`, recipe equals the Java stack, use events, chat list and command, anvil repair.

## 0.2.0
- "Save this place" button in the mirror screen, shown only to operators (permission level 2). The server decides (it sends a separate `can_edit_v1` flag, so 0.1.0 clients still open the list) and checks again on every save: operator, a mirror in hand, name 1-64 characters, note up to 300, category base or otro. Dimension and position are the player's own (Overworld or Nether only), never the client's. Results (created, name taken, panel full, rate limited, not admin, panel unreachable, not configured...) come back translated.
- Place Marker item (`lumenmirror:place_marker`): operators place it, a dialog asks for name and category, and a place is saved with source `block` and the block position as stable reference (placing again at the same spot updates the same place). The block is a vanilla lodestone, so no custom block is registered; the world's marker list is `world/lumenmirror/markers.json`. Breaking a marker (operators only) removes the lodestone and the local marker, gives the item back and leaves the place in the panel.
- Saving goes through the `SavePlaceBackend` interface; the SlayCraft Server mod (1.10.0+, optional) is touched by one isolated adapter class.
- New config options `saveButtonEnabled` and `placeMarkerEnabled` (both true).
- New channels `can_edit_v1`, `save_place_v1`, `save_result_v1`, `open_marker_v1`; the 0.1.0 channels are unchanged.
- English and Argentine Spanish for the new screens and messages; unit tests and a headless server test for saving, validation, refusals and markers.

## 0.1.0
- Magic Mirror item with durability, a broken state repairable in an anvil (item tag `lumenmirror:repair_materials`) and an expensive recipe.
- Server-side rules: mirror in hand, place id valid and marked for the mirror, persistent cooldown, recent combat, vehicle, dead, safe landing search, rate limit and nonce replay protection.
- Cost modes: durability (default), XP levels, none; extra cost across dimensions; atomic charge with rollback.
- LumenUI screen: search, category filter (base, granja, proyecto, otro), cost and cooldown, Teleport button.
- Place providers: local `config/lumenmirror-places.json` fallback and the `PlaceProvider` interface for other mods.
- English and Argentine Spanish.
