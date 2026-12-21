package io.github.davidtelenko.hdrezka.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.davidtelenko.hdrezka.parse.CdnStreams.Variant;

import org.junit.jupiter.api.Test;

import java.util.List;

class QualitySelectorTest {
    private static Variant v(final String q, final int h, final String... urls) {
        return new Variant(q, h, List.of(urls));
    }

    private final List<Variant> all = List.of(
            v("360p", 360, "https://x/a.mp4:hls:manifest.m3u8", "https://x/a.mp4"),
            v("720p", 720, "https://x/b.mp4:hls:manifest.m3u8", "https://x/b.mp4"),
            v("1080p", 1080, "https://x/c.mp4"),
            v("1080p Ultra", 1080, "https://x/cu.mp4"),
            v("2K", 1440, "https://x/d.mp4:hls:manifest.m3u8"));

    @Test
    void withinCapDescendingThenAboveCapAscending() {
        final var r = QualitySelector.rank(all, "720", "auto");
        assertEquals(List.of("720p", "360p", "1080p Ultra", "1080p", "2K"),
                r.stream().map(QualitySelector.Pick::quality).toList());
    }

    @Test
    void preferredQualityMatchesByPartOfNameAndPriority() {
        assertEquals("2K", QualitySelector.rank(all, "2k", "auto").get(0).quality());
        assertEquals("2K", QualitySelector.rank(all, "1440", "auto").get(0).quality());
        assertEquals("1080p Ultra", QualitySelector.rank(all, "ultra", "auto").get(0).quality());
        assertEquals("1080p Ultra", QualitySelector.rank(all, "ultra, 1080", "auto").get(0).quality());
        assertEquals("1080p", QualitySelector.rank(all, "1080p", "auto").get(0).quality());
        assertEquals("1080p Ultra", QualitySelector.rank(all, "1080", "auto").get(0).quality());
        assertEquals(List.of("2K", "1080p Ultra", "1080p", "720p", "360p"),
                QualitySelector.rank(all, "", "auto").stream().map(QualitySelector.Pick::quality).toList());
    }

    @Test
    void missing2kOr4kFallsBackToHighestLowerQuality() {
        final List<Variant> hdOnly = List.of(
                v("360p", 360, "https://x/a.mp4"),
                v("720p", 720, "https://x/b.mp4"),
                v("1080p", 1080, "https://x/c.mp4"));
        assertEquals("1080p", QualitySelector.rank(hdOnly, "2k", "auto").get(0).quality());
        assertEquals("1080p", QualitySelector.rank(hdOnly, "4k", "auto").get(0).quality());
        assertEquals("720p", QualitySelector.rank(hdOnly, "ultra, 720", "auto").get(0).quality());
    }

    @Test
    void autoPrefersMp4AndFallsBackToHls() {
        final var r = QualitySelector.rank(all, "1440", "auto");
        assertFalse(r.get(1).hls());
        assertTrue(r.get(0).hls()); // 2K only has HLS
    }

    @Test
    void hlsModePrefersHlsWithMp4Fallback() {
        final var r = QualitySelector.rank(all, "1440", "hls");
        assertFalse(r.stream().allMatch(QualitySelector.Pick::hls));
        assertTrue(r.stream().filter(p -> p.height() == 720).findFirst().orElseThrow().hls());
        assertFalse(r.stream().filter(p -> p.height() == 1080).findFirst().orElseThrow().hls());
    }

    @Test
    void emptyInEmptyOut() {
        assertTrue(QualitySelector.rank(List.of(), "720", "auto").isEmpty());
    }
}
