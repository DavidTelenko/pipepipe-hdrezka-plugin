package io.github.davidtelenko.hdrezka.net;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Picks the mirror used for requests: manual override, else the first candidate that answers.
 * The choice is cached; a failed mirror is skipped for a while.
 */
public final class MirrorResolver {
    static final long TTL_MS = 10 * 60_000L;
    static final long BAD_MS = 5 * 60_000L;

    private final Supplier<String> override;
    private final Supplier<List<String>> candidates;
    private final Predicate<String> alive;
    private final java.util.function.LongSupplier clock;
    private final Map<String, Long> badUntil = new HashMap<>();
    private String cached;
    private long cachedAt;

    public MirrorResolver(final Supplier<String> override, final Supplier<List<String>> candidates,
                          final Predicate<String> alive, final java.util.function.LongSupplier clock) {
        this.override = override;
        this.candidates = candidates;
        this.alive = alive;
        this.clock = clock;
    }

    public static String normalize(final String url) {
        if (url == null) {
            return "";
        }
        final String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    public synchronized String current() {
        final String manual = normalize(override.get());
        if (!manual.isEmpty()) {
            return manual;
        }
        final long now = clock.getAsLong();
        if (cached != null && now - cachedAt < TTL_MS) {
            return cached;
        }
        final List<String> list = candidates.get();
        for (final String candidate : list) {
            if (badUntil.getOrDefault(candidate, 0L) > now) {
                continue;
            }
            if (alive.test(candidate)) {
                cached = candidate;
                cachedAt = now;
                return candidate;
            }
            badUntil.put(candidate, now + BAD_MS);
        }
        // Nothing answered: return the first candidate so the caller reports a real network error.
        return list.get(0);
    }

    public synchronized void reportFailure(final String mirror) {
        badUntil.put(mirror, clock.getAsLong() + BAD_MS);
        if (mirror.equals(cached)) {
            cached = null;
        }
    }
}
