package dev.lumenmc.mirror;

import java.util.List;
import java.util.Optional;

/**
 * Where the mirror gets its places. LumenMirror only teleports to what a provider returns, and only places with
 * {@link Place#mirror()} true.
 *
 * <p>Contract for implementers (the LumenMC Server mod, for example):
 * <ul>
 *   <li>Both methods are called on the server thread, often (every time a mirror screen opens or a teleport is asked).
 *       Return from memory; never block on HTTP or disk. Refresh your cache elsewhere.</li>
 *   <li>Return every place you know with its {@code mirror} flag; LumenMirror filters on the flag itself, so places with
 *       {@code mirror=false} may be returned and are never shown or used.</li>
 *   <li>{@link #get} must answer for any id in {@link #list()} and for no other. Ids are stable.</li>
 *   <li>Return immutable data. Do not return null; use an empty list or {@link Optional#empty()}.</li>
 * </ul>
 *
 * <p>Register one by declaring the entrypoint {@code lumenmirror-places} in your {@code fabric.mod.json} (a class
 * implementing this interface with a public no-arg constructor), or by calling {@link PlaceProviders#register} during
 * mod initialization. When any external provider is registered the local file is not used.
 */
public interface PlaceProvider {
    /** Every known place. */
    List<Place> list();

    /** One place by id. */
    Optional<Place> get(String id);

    /** Name for logs. */
    default String name() {
        return getClass().getSimpleName();
    }
}
