package io.github.davidtelenko.hdrezka.parse;

import io.github.davidtelenko.hdrezka.parse.CdnStreams.Variant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Chooses which URL to play per quality and orders qualities so the best quality-to-speed
 * trade-off comes first: the variants whose label matches the preference (a fragment such as 1080 or Ultra), then everything within the user's cap, highest first (more pixels, still
 * affordable), then anything above the cap, lowest first (least extra bandwidth).
 */
public final class QualitySelector {
    private QualitySelector() {
    }

    public record Pick(String quality, int height, String url, boolean hls) {
    }

    /** @param delivery {@code auto} (MP4 first, HLS fallback), {@code mp4} or {@code hls} (each with fallback). */
    public static List<Pick> rank(final List<Variant> variants, final String preferred, final String delivery) {
        final Preference pref = new Preference(preferred);
        final int capHeight = pref.firstNumber() > 0 ? pref.firstNumber() : Integer.MAX_VALUE;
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
                .comparingInt((Pick p) -> pref.firstNumber() > 0 && p.height() == pref.firstNumber() ? -1 : pref.rank(p.quality()))
                .thenComparing((Pick p) -> p.height() > capHeight)
                .thenComparing(p -> p.height() > capHeight ? p.height() : -p.height()));
        return picks;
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
