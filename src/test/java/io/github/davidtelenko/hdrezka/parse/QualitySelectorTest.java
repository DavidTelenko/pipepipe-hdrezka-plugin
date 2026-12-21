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
            v("2K", 1440, "https://x/d.mp4:hls:manifest.m3u8"));

    @Test
    void withinCapDescendingThenAboveCapAscending() {
        final var r = QualitySelector.rank(all, "720", "auto");
        assertEquals(List.of(720, 360, 1080, 1440), r.stream().map(QualitySelector.Pick::height).toList());
    }

    @Test
    void preferredQualityMatchesByPartOfNameFirst() {
        assertEquals(1440, QualitySelector.rank(all, "2k", "auto").get(0).height());
        assertEquals(List.of(1080, 720, 360, 1440),
                QualitySelector.rank(all, "1080p", "auto").stream().map(QualitySelector.Pick::height).toList());
        assertEquals(List.of(1440, 1080, 720, 360),
                QualitySelector.rank(all, "", "auto").stream().map(QualitySelector.Pick::height).toList());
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
        assertTrue(r.stream().allMatch(QualitySelector.Pick::hls) == false);
        assertTrue(r.stream().filter(p -> p.height() == 720).findFirst().orElseThrow().hls());
        assertFalse(r.stream().filter(p -> p.height() == 1080).findFirst().orElseThrow().hls());
    }

    @Test
    void emptyInEmptyOut() {
        assertTrue(QualitySelector.rank(List.of(), "720", "auto").isEmpty());
    }
}
