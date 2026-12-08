# Changelog

## 0.1.0
- Magic Mirror item with durability, a broken state repairable in an anvil (item tag `lumenmirror:repair_materials`) and an expensive recipe.
- Server-side rules: mirror in hand, place id valid and marked for the mirror, persistent cooldown, recent combat, vehicle, dead, safe landing search, rate limit and nonce replay protection.
- Cost modes: durability (default), XP levels, none; extra cost across dimensions; atomic charge with rollback.
- LumenUI screen: search, category filter (base, granja, proyecto, otro), cost and cooldown, Teleport button.
- Place providers: local `config/lumenmirror-places.json` fallback and the `PlaceProvider` interface for other mods.
- English and Argentine Spanish.
