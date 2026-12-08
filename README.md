# LumenMirror

A magic mirror for Fabric (Minecraft 26.3, client and server). Right-click it, pick one of your server's saved places, and travel there. The server decides every trip.

**Report issues to:** https://github.com/lumenmcsmp/LumenMirror/issues

![LumenMirror](docs/thumbnail.png)

## How it works
- Craft the **Magic Mirror** (4 diamonds, 4 ender pearls, 1 glass pane; the recipe is a normal datapack recipe, change it freely).
- Hold it and right-click. A list opens with the places the server marked for the mirror: search, filter by category (base, granja, proyecto, otro), see the cost and the cooldown, press **Teleport**.
- No key and no command: the screen only opens by using the item. The mod must be on the client and on the server.

## What the server checks (every time, at the moment of the trip)
- A valid mirror is in a hand. The place id exists and is marked for the mirror. The client only sends the id: coordinates, dimension and cost always come from the server.
- Not dead, not riding a vehicle, not in recent combat (10 s by default), cooldown over (30 s by default, saved in the world so a restart does not reset it).
- The cost can be paid. Payment and move happen together: if the move fails or throws, the cost is given back and the cooldown does not start.
- A safe landing is found around the saved spot (solid floor, free feet and head, no lava, fire, cactus, magma...). Otherwise the trip is refused and nothing is charged.
- Requests are rate limited and replayed ones are dropped.

## Cost
`costMode` in `config/lumenmirror.json`:
- `durability` (default): the mirror has 64 durability points, a trip uses 1 (3 across dimensions). At the end it becomes **broken** (it is not destroyed) and an anvil repairs it with ender pearls. The repair ingredient is the item tag `lumenmirror:repair_materials`, so a datapack can change it.
- `xp`: a trip costs player levels (3, plus 3 across dimensions).
- `none`: free.

## Config (`config/lumenmirror.json`)
| option | default | meaning |
|---|---|---|
| enabled | true | master switch |
| costMode | durability | durability / xp / none |
| durabilityPerTeleport | 1 | points per trip |
| crossDimensionExtraDurability | 2 | extra points to another dimension |
| xpLevelsPerTeleport | 3 | levels per trip in xp mode |
| crossDimensionExtraXpLevels | 3 | extra levels to another dimension |
| allowCrossDimension | true | allow trips between dimensions |
| cooldownSeconds | 30 | wait between trips (0 = none) |
| combatSeconds | 10 | refuse this long after a fight (0 = never) |
| safeSearchRadius | 3 | blocks searched for safe ground |
| saveButtonEnabled | true | show "Save this place" to operators |
| placeMarkerEnabled | true | operators can use the Place Marker item |

## Places
The mirror lists places from a **place provider**:
- Fallback, built in: `config/lumenmirror-places.json`, a list of
  `{"id": "base1", "name": "Home", "category": "base", "dimension": "minecraft:overworld", "x": 10, "y": 64, "z": -20, "mirror": true}`.
  Categories: `base`, `granja`, `proyecto`, `otro` (anything else counts as `otro`). Only `mirror: true` places are ever listed or used. The file is re-read when it changes.
- External: another mod (the SlayCraft mod, planned) registers a `PlaceProvider`; when one is registered the file is not used.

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
- There is no SlayCraft read adapter yet: the list still comes from the fallback file until one is written (saving places already works, see below).

## Saving places (operators)
Needs the **SlayCraft Server** mod (1.10.0 or newer) with its panel writes configured (`config/slaycraft-server/panel.json`). Without it the button and the marker are hidden or refuse. LumenMirror never talks to the panel itself, only to that mod's Java API, through one isolated adapter class (`SlayCraftBackend`) behind the `SavePlaceBackend` interface.

- **Save this place** button in the mirror screen, visible only to operators (permission level 2). It opens a dialog (name, category base/otro, note). The server checks again that you are an operator, holding a mirror, validates the text (name 1-64, note up to 300), takes **your own** dimension and block position (Overworld or Nether only) and asks the panel to save it with source `game`. The answer (saved, name taken, panel full, rate limited, panel unreachable, not configured...) shows in your language, and the list refreshes. Limit: 10 saves per hour per player (SlayCraft's own limit).
- **Place Marker** item (`lumenmirror:place_marker`, give it with `/give`; it is also in the Tools tab). An operator right-clicks a block with it, a dialog asks for name and category, and the server places a marker and saves a place with source `block`. The place is saved standing on top of the marker and its reference is the block position, so placing a marker at the same spot again updates the same place instead of creating a duplicate.
- Breaking a marker: only operators can. The lodestone and the local marker are removed and the item is given back, but the **place stays in the panel** (the game has no way to delete places): delete it there. If a marker's block is destroyed some other way (explosion, piston), the marker is forgotten within a few seconds, and the place also stays.

### Why the marker is a vanilla lodestone
The marker is a normal item that places a vanilla **lodestone**; the world's marker list (`world/lumenmirror/markers.json`) is what makes that lodestone a marker. No custom block is registered, so the placed block looks and loads like any lodestone for every client and nothing breaks in a world. The item itself still needs the mod on the client (the mirror already does). Trade-offs: lodestones placed by hand are never markers, and a marker looks like a lodestone (a compass can be linked to it, by design of the vanilla block). Waystones were not used, as decided.

## Network
Versioned channels: `lumenmirror:open_v2` (S2C), `lumenmirror:teleport_v2` (C2S: place id + nonce), `lumenmirror:result_v2` (S2C). Saving adds `lumenmirror:can_edit_v1` (S2C flag sent before the list), `save_place_v1` (C2S: kind, name, category, note, nonce), `save_result_v1` (S2C) and `open_marker_v1` (S2C). The list channel is unchanged, so a 0.1.0 client still opens the mirror (without the save button); old clients simply cannot use the new features.

## Build
```
./gradlew build test runServerTest
```
Java 25. The LumenUI release jar (`lumenui-0.3.0+26.3.jar`) and the SlayCraft Server jar (`slaycraft-server-1.10.0+26.3.jar`, compile only) go in `libs/` (not committed). The screen needs LumenUI on the client; the server does not.

## License
MIT
