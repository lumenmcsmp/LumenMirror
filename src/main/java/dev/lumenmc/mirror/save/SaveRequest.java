package dev.lumenmc.mirror.save;

import java.util.UUID;

/**
 * Everything the backend needs to save one place. Built by the server from validated input; position and dimension come from the
 * player (or the marker block), never from the client.
 *
 * @param category "base" or "otro"
 * @param note may be null
 * @param dimension "minecraft:overworld" or "minecraft:the_nether"
 * @param source "game" or "block"
 * @param sourceRef stable reference of the origin, may be null
 */
public record SaveRequest(UUID playerUuid, String playerName, String name, String category, String note, String dimension,
                          int x, int y, int z, String source, String sourceRef) {
}
