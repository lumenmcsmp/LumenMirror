# Changelog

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
