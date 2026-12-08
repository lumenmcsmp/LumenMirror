package dev.lumenmc.mirror;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** At most {@code max} events per {@code windowTicks} for each player. Pure, tick based. */
public final class RateLimiter {
    private final int max;
    private final long windowTicks;
    private final Map<UUID, ArrayDeque<Long>> events = new HashMap<>();

    public RateLimiter(int max, long windowTicks) {
        this.max = max;
        this.windowTicks = windowTicks;
    }

    /** Records an event and says whether it is allowed. Refused events are not recorded. */
    public synchronized boolean allow(UUID player, long nowTick) {
        ArrayDeque<Long> q = events.computeIfAbsent(player, k -> new ArrayDeque<>());
        while (!q.isEmpty() && nowTick - q.peekFirst() >= windowTicks) q.pollFirst();
        if (q.size() >= max) return false;
        q.addLast(nowTick);
        return true;
    }

    public synchronized void forget(UUID player) {
        events.remove(player);
    }
}
