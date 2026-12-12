# LumenMirror

A magic mirror for Fabric (Minecraft 26.3). Install it on the server; the client mod is optional (nobody is forced to have it). Right-click it and travel to your respawn point, or, with the panel connection on, pick one of your server's saved places. The server decides every trip.

**Report issues to:** https://github.com/lumenmcsmp/LumenMirror/issues

![LumenMirror](docs/thumbnail.png)

## Panel connection (off by default)
`panelConnection` in `config/lumenmirror.json`. Configs written before 0.4.0 do not have it, so they start **off**.

- **Off**: using the mirror takes you **straight to your respawn point**, with no menu or list. It is vanilla's own respawn logic: your bed or respawn anchor in its dimension (an anchor charge is **not** used); if you have none, or it is missing, blocked or empty, you go to the world spawn and the chat says so. Your saved respawn point is never changed. Cooldown, cost, cross-dimension, combat, vehicle and broken rules apply as usual; `safeSearchRadius` does not (the landing is vanilla's). The panel's places and the local places file are not used, and "Save this place" and the Place Marker are disabled with a message (the marker item is not consumed).
- **On**: the saved places list described below.

Change it by editing the file and running `/lumen mirror reload`, or with `/lumen mirror panel on|off` (`/lumen mirror panel` shows the state). Both need permission level 2. A config file that cannot be read is never overwritten.

## How it works (panel connection on)
- Craft the **Magic Mirror** (4 diamonds, 4 ender pearls, 1 glass pane; the recipe is a normal datapack recipe, change it freely).
- Hold it and right-click. A list opens with the places the server marked for the mirror: search, sort (favorites, name, category, dimension, reachable), filter by category, dimension and favorites, star your favorite places, see the cost and the cooldown, press **Teleport**.
- No key: the screen opens by using the item. The mod is needed on the server only; with the mod on the client you get the screen, without it a clickable chat list (see below).

## What the server checks (every time, at the moment of the trip)
- A valid mirror is in a hand. The place id exists and is marked for the mirror. The client only sends the id: coordinates, dimension and cost always come from the server.
- Not dead, not riding a vehicle, not in recent combat (10 s by default), cooldown over (30 s by default, saved in the world so a restart does not reset it).
- The cost can be paid. Payment and move happen together: if the move fails or throws, the cost is given back and the cooldown does not start.
- While waiting, the mirror shows the vanilla item cooldown bar (ordinary compasses are not affected). A trip plays the ender pearl teleport sound with portal particles at both ends.
- A safe landing is found around the saved spot (solid floor, free feet and head, no lava, fire, cactus, magma...). Otherwise the trip is refused and nothing is charged.
- Requests are rate limited and replayed ones are dropped.

## Cost
`costMode` in `config/lumenmirror.json`:
- `durability` (default): the mirror has 250 durability points (like an iron pickaxe; Unbreaking III and Mending can go on it; sneak + right click on a damaged mirror with Mending repairs it with XP through LumenMending instead of opening it), a trip uses 1 (3 across dimensions). At the end it becomes **broken** (it is not destroyed) and an anvil repairs it with ender pearls. The repair ingredient is the item tag `lumenmirror:repair_materials`, so a datapack can change it.
- `xp`: a trip costs player levels (3, plus 3 across dimensions).
- `none`: free.

## Config (`config/lumenmirror.json`)
| option | default | meaning |
|---|---|---|
| enabled | true | master switch |
| panelConnection | false | saved places, list and saving (see above); off = go to the respawn point |
| costMode | durability | durability / xp / none |
| durabilityPerTeleport | 1 | points per trip |
| crossDimensionExtraDurability | 2 | extra points to another dimension |
| xpLevelsPerTeleport | 3 | levels per trip in xp mode |
| crossDimensionExtraXpLevels | 3 | extra levels to another dimension |
| allowCrossDimension | true | allow trips between dimensions |
| cooldownSeconds | 30 | wait between trips (0 = none) |
| combatSeconds | 10 | refuse this long after a fight (0 = never) |
| safeSearchRadius | 3 | blocks searched for safe ground |
| savingOpsOnly | false | only operators may save places and handle markers |
| saveButtonEnabled | true | show "Save this place" in the list |
| placeMarkerEnabled | true | the Place Marker item can be used |

## Places
The mirror lists places from a **place provider**:
- Fallback, built in: `config/lumenmirror-places.json`, a list of
  `{"id": "base1", "name": "Home", "category": "base", "dimension": "minecraft:overworld", "x": 10, "y": 64, "z": -20, "mirror": true}`.
  Categories: `base`, `granja`, `proyecto`, `otro` (anything else counts as `otro`). Only `mirror: true` places are ever listed or used. The file is re-read when it changes.
- External: another mod (the LumenMC Server mod does) registers a `PlaceProvider`; when one is registered the file is not used.

### PlaceProvider contract (for mod authors)
```java
public interface PlaceProvider {
    List<Place> list();              // every known place, with its mirror flag
    Optional<Place> get(String id);  // one place by stable id
}
public record Place(String id, String name, String category, String dimension, double x, double y, double z, boolean mirror) {}
```
- Called on the server thread, often: answer from memory, never block on HTTP or disk.
- `get` answers for ids in `list()` and no others; ids are 1-64 chars of `A-Za-z0-9_.:-`.
- Return immutable data, never null.
- Register with the `lumenmirror-places` entrypoint in `fabric.mod.json` (`"lumenmirror-places": ["your.pkg.YourProvider"]`, public no-arg constructor) or `PlaceProviders.register(provider)` at init.
- The **LumenMC Server** mod ships that adapter: with it installed, the list shows the panel's places.

## Saving places
Needs the panel connection on and the **LumenMC Server** mod (`lumenmc-server`, 1.12.0 or newer) with its panel writes configured (`config/lumenmc-server/panel.json`). Without them the button is hidden and the marker refuses. LumenMirror never talks to the panel itself, only to that mod's Java API, through one isolated adapter class (`LumenMcBackend`) behind the `SavePlaceBackend` interface.

**Any player can create places.** Changing an existing one from the game is still operator only. Set `savingOpsOnly` to `true` to restrict saving and markers to operators (permission level 2).

- **Save this place** button in the mirror screen. It opens a dialog (name, category base/otro, note). The server checks that you may save and hold a mirror, validates the text (name 1-60, note up to 300), takes **your own** dimension and block position (Overworld or Nether only) and asks the panel to save it with source `game`. The answer (saved, name taken, panel full, rate limited, panel unreachable, not configured...) shows in your language, and the list refreshes. Limit: 10 saves per hour per player (LumenMC's own limit).
- **Place Marker** item (an echo shard with custom data; it has no recipe, operators hand it out with `/lumen mirror give marker`; it needs the mod on the client for its dialog). Right-click a block with it, a dialog asks for name and category, and the server places a marker (not in adventure mode or under spawn protection) and saves a place with source `block`. The place is saved standing on top of the marker and its reference is the block position, so placing a marker at the same spot again refers to the same place: with different data only an operator can change it, anyone else is told so and keeps the item.
- Breaking a marker: operators, and whoever placed it. The lodestone and the local marker are removed and the item is given back, but the **place stays in the panel** (the game has no way to delete places): delete it there. If a marker's block is destroyed some other way (explosion, piston), the marker is forgotten within a few seconds, and the place also stays.

### Why the marker is a vanilla lodestone
The marker is a normal item that places a vanilla **lodestone**; the world's marker list (`world/lumenmirror/markers.json`) is what makes that lodestone a marker. No custom block is registered, so the placed block looks and loads like any lodestone for every client and nothing breaks in a world. Trade-offs: lodestones placed by hand are never markers, and a marker looks like a lodestone (a compass can be linked to it, by design of the vanilla block). Waystones were not used, as decided.

## Compatibility: clients without the mod (Compatibilidad: clientes sin mod)
LumenMirror registers **nothing**: no items, blocks, entities, menus or data components. So Fabric's registry sync has nothing to compare and vanilla and Fabric clients without the mod join normally.

- **Magic Mirror** = a vanilla `minecraft:compass` with `custom_data {lumenmirror:"magic_mirror"}`, a custom name, lore, `max_stack_size 1`, `max_damage 250`, `enchantable 14`, `damage`, `repairable` (tag `lumenmirror:repair_materials`) and `custom_model_data` string `lumenmirror:magic_mirror`.
- **Place Marker** = a vanilla `minecraft:echo_shard` with `custom_data {lumenmirror:"place_marker"}`, stack size 16.
- The server recognises them by `custom_data` only; a plain compass or echo shard does nothing. The recipe (data pack, `data/lumenmirror/recipe/magic_mirror.json`) builds the same stack through `result.components`; a test checks it equals the one the mod creates.
- Look: clients **with** the mod get a custom model (the resource pack overrides `minecraft:item/compass` and `echo_shard` and switches on `custom_model_data`, keeping the vanilla compass as fallback and a different texture when the mirror is broken). Clients **without** it see a normal compass / echo shard named "Magic Mirror" / "Place Marker" (English text; the name carries its own fallback).
- Using the mirror: with the mod on the client (channel `open_v2` declared) the screen opens. Without it, the server prints a **numbered chat list** of the reachable places; each is a click (`run_command`) on an internal command, `/lumen mirror go <id>`. That command is not advertised, needs permission level 0, and goes through exactly the same checks as the screen (mirror in hand, place marked for the mirror, cooldown, cost, combat, vehicle, safe landing, rate limit). Blocked places are listed in grey with the reason. At most 40 places are shown. Chat messages are in English or Spanish by the player's language.
- The Place Marker's name/category dialog needs the mod on the player's client (players without it get a message).
- The vanilla compass no longer links to a lodestone when it is the mirror: right-clicking a lodestone with the mirror opens the mirror.
- Operators: `/lumen mirror give mirror|marker [player]`.
- Neither item is ever used up as the vanilla one: no recipe gives a result while one is in the grid (crafting table, 2x2 grid, crafter), and villagers do not take them as a compass or echo shard in a trade.
- Known limits: two mirrors cannot be combined in the crafting grid (use the anvil); a plain compass does not repair a mirror in an anvil (ender pearls or another mirror do); a creative-mode player can forge the custom data, as with any item; the mirror's "broken" lore line is gone (use the durability bar; using it says it is broken). The mod overrides `assets/minecraft/items/compass.json` and `echo_shard.json`, so another resource pack that replaces the same files may win.

## Network
Versioned channels: `lumenmirror:open_v2` (S2C), `lumenmirror:teleport_v2` (C2S: place id + nonce), `lumenmirror:result_v2` (S2C). Saving adds `lumenmirror:can_edit_v1` (S2C flag sent before the list), `save_place_v1` (C2S: kind, name, category, note, nonce), `save_result_v1` (S2C) and `open_marker_v1` (S2C). The list channel is unchanged, so a 0.1.0 client still opens the mirror (without the save button); old clients simply cannot use the new features.

## Build
```
./gradlew build test runServerTest
```
Java 25. The LumenUI release jar (`lumenui-0.3.0+26.3.jar`) and the LumenMC Server jar (`lumenmc-server-1.12.0+26.3.jar`, compile and tests only) go in `libs/` (not committed). The screen needs LumenUI on the client; the server does not.

## License
MIT
