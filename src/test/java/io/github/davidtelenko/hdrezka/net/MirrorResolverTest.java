package io.github.davidtelenko.hdrezka.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

class MirrorResolverTest {
    private final List<String> probed = new ArrayList<>();
    private final AtomicLong now = new AtomicLong(1_000);
    private Set<String> alive = Set.of("b", "c");
    private String override = "";

    private final MirrorResolver resolver = new MirrorResolver(() -> override, () -> List.of("a", "b", "c"),
            m -> {
                probed.add(m);
                return alive.contains(m);
            }, now::get);

    @Test
    void picksFirstAliveAndCaches() {
        assertEquals("b", resolver.current());
        assertEquals("b", resolver.current());
        assertEquals(List.of("a", "b"), probed);
    }

    @Test
    void overrideWinsWithoutProbing() {
        override = " https://mine.example/ ";
        assertEquals("https://mine.example", resolver.current());
        assertEquals(List.of(), probed);
    }

    @Test
    void failureRotatesToNextAndBadMirrorsExpire() {
        assertEquals("b", resolver.current());
        resolver.reportFailure("b");
        assertEquals("c", resolver.current());
        now.addAndGet(MirrorResolver.TTL_MS + 1);
        alive = Set.of("a", "b", "c");
        assertEquals("a", resolver.current()); // a was only skipped for BAD_MS, now expired
    }

    @Test
    void nothingAliveReturnsFirstCandidate() {
        alive = Set.of();
        assertEquals("a", resolver.current());
    }
}
