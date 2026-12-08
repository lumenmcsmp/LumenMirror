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
- There is no SlayCraft adapter yet: it is written once the SlayCraft places API exists.

## Network
Versioned channels: `lumenmirror:open_v2` (S2C), `lumenmirror:teleport_v2` (C2S: place id + nonce), `lumenmirror:result_v2` (S2C). Old clients simply cannot talk to a newer server.

## Build
```
./gradlew build test runServerTest
```
Java 25. The LumenUI release jar (`lumenui-0.3.0+26.3.jar`) goes in `libs/` (not committed). The screen needs LumenUI on the client; the server does not.

## License
MIT
