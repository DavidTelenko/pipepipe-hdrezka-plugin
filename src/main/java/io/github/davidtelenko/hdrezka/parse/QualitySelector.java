package io.github.davidtelenko.hdrezka.parse;

import io.github.davidtelenko.hdrezka.parse.CdnStreams.Variant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Chooses which URL to play per quality and orders qualities by the user's preference:
 * fragments matching the label or height first (in preference order, exact label before substring),
 * then anything within the preferred height descending, then anything above it ascending.
 */
public final class QualitySelector {
    private QualitySelector() {
    }

    public record Pick(String quality, int height, String url, boolean hls) {
    }

    /** @param delivery {@code auto} (MP4 first, HLS fallback), {@code mp4} or {@code hls} (each with fallback). */
    public static List<Pick> rank(final List<Variant> variants, final String preferred, final String delivery) {
        final Preference pref = new Preference(preferred);
        final int capHeight = capHeight(pref);
        final List<Pick> picks = new ArrayList<>();
        for (final Variant v : variants) {
            final String mp4 = firstMatching(v, false);
            final String hls = firstMatching(v, true);
            final boolean wantHls = "hls".equals(delivery);
            final String url = wantHls ? (hls != null ? hls : mp4) : (mp4 != null ? mp4 : hls);
            if (url != null) {
                picks.add(new Pick(v.quality(), v.height(), url, isHls(url)));
            }
        }
        picks.sort(Comparator
                .comparingInt((Pick p) -> qualityRank(pref, p))
                .thenComparing((Pick p) -> !isExactMatch(pref, p))
                .thenComparing((Pick p) -> p.height() > capHeight)
                .thenComparingInt(p -> p.height() > capHeight ? p.height() : -p.height())
                .thenComparing((Pick p) -> !p.quality().toLowerCase(Locale.ROOT).contains("ultra")));
        return picks;
    }

    private static int qualityRank(final Preference pref, final Pick p) {
        final String q = p.quality().toLowerCase(Locale.ROOT).trim();
        final List<String> needles = pref.needles();
        for (int i = 0; i < needles.size(); i++) {
            final String needle = needles.get(i);
            if (q.contains(needle)) {
                return i;
            }
            final int h = CdnStreams.height(needle);
            if (h > 0 && p.height() == h) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static boolean isExactMatch(final Preference pref, final Pick p) {
        final int rank = qualityRank(pref, p);
        return rank < pref.needles().size()
                && p.quality().toLowerCase(Locale.ROOT).trim().equals(pref.needles().get(rank));
    }

    private static int capHeight(final Preference pref) {
        for (final String needle : pref.needles()) {
            final int h = CdnStreams.height(needle);
            if (h > 0) {
                return h;
            }
        }
        return Integer.MAX_VALUE;
    }

    static boolean isHls(final String url) {
        return url.contains(".m3u8") || url.contains(":hls:");
    }

    private static String firstMatching(final Variant v, final boolean hls) {
        for (final String u : v.urls()) {
            if (isHls(u) == hls) {
                return u;
            }
        }
        return null;
    }
}
