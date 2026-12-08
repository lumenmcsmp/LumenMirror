package dev.lumenmc.mirror.save;

import java.util.Locale;

/** Outcome of saving a place. Mirrors the SlayCraft write API result, so only the adapter knows the other mod's types. */
public enum SaveResult {
    OK, CREATED, NOT_ADMIN, ADMIN_REQUIRED, NAME_TAKEN, LIMIT, RATE_LIMITED, INVALID, NOT_FOUND, UNAVAILABLE, DISABLED;

    public boolean success() {
        return this == OK || this == CREATED;
    }

    /** Lang key of the message for this result. */
    public String langKey() {
        return "lumenmirror.save.result." + name().toLowerCase(Locale.ROOT);
    }
}
