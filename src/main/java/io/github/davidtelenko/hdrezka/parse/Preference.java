package io.github.davidtelenko.hdrezka.parse;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * A user preference such as {@code "Original, eng"} or {@code "Ultra, 1080"}: comma-separated
 * fragments in priority order, matched case-insensitively as substrings.
 */
public final class Preference {
    private final List<String> needles;

    public Preference(final String setting) {
        needles = setting == null ? List.of() : Arrays.stream(setting.split(","))
                .map(s -> s.trim().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty()).toList();
    }

    public boolean isEmpty() {
        return needles.isEmpty();
    }

    public List<String> needles() {
        return needles;
    }

    /** Index of the first fragment contained in {@code name}; {@link Integer#MAX_VALUE} when none matches. */
    public int rank(final String name) {
        final String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < needles.size(); i++) {
            if (n.contains(needles.get(i))) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }
}
