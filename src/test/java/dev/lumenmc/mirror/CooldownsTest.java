package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CooldownsTest {
    @TempDir
    Path dir;

    @Test
    void survivesARestart() {
        Path f = dir.resolve("sub/cooldowns.json");
        UUID a = UUID.randomUUID();
        Cooldowns c = new Cooldowns(f);
        assertEquals(-1, c.last(a));
        c.set(a, 12345);
        Cooldowns again = new Cooldowns(f);
        assertEquals(12345, again.last(a));
        again.clear(a);
        assertEquals(-1, new Cooldowns(f).last(a));
    }

    @Test
    void badFileOrKeyDoesNotCrash() throws Exception {
        Path f = dir.resolve("c.json");
        Files.writeString(f, "{\"not-a-uuid\": 5}");
        assertDoesNotThrow(() -> new Cooldowns(f));
        Files.writeString(f, "garbage");
        assertEquals(-1, new Cooldowns(f).last(UUID.randomUUID()));
    }

    @Test
    void unreadableFileIsKeptAsideNotOverwritten() throws Exception {
        Path f = dir.resolve("c.json");
        Files.writeString(f, "garbage{{");
        Cooldowns c = new Cooldowns(f);
        UUID who = UUID.randomUUID();
        c.set(who, 5);
        try (var s = Files.list(dir)) {
            var corrupt = s.filter(p -> p.getFileName().toString().startsWith("c.json.corrupt-")).toList();
            assertEquals(1, corrupt.size());
            assertEquals("garbage{{", Files.readString(corrupt.get(0)));
        }
        assertEquals(5, new Cooldowns(f).last(who));
    }

    @Test
    void rateLimiterAllowsMaxPerWindow() {
        RateLimiter r = new RateLimiter(3, 100);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(r.allow(a, 0));
        assertTrue(r.allow(a, 1));
        assertTrue(r.allow(a, 2));
        assertFalse(r.allow(a, 3));
        assertTrue(r.allow(b, 3));
        assertFalse(r.allow(a, 99));
        assertTrue(r.allow(a, 100));
    }
}
