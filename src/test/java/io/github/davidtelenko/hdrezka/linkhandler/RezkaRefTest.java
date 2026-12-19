package io.github.davidtelenko.hdrezka.linkhandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.schabi.newpipe.extractor.exceptions.ParsingException;

class RezkaRefTest {
    private static final String MOVIE = "films/fiction/981-matrica-1999-latest.html";

    @Test
    void idIsMirrorIndependent() {
        final String a = RezkaRef.require("https://rezka.ag/" + MOVIE).id();
        final String b = RezkaRef.require("https://hdrezka.me/" + MOVIE).id();
        assertEquals(MOVIE, a);
        assertEquals(a, b);
        assertEquals("https://rezka.ag/" + MOVIE, RezkaRef.require(b).canonicalUrl());
    }

    @Test
    void fragmentsRoundTrip() {
        for (final String id : new String[] {MOVIE, MOVIE + "#list", MOVIE + "#s=2", MOVIE + "#s=2&e=5"}) {
            assertEquals(id, RezkaRef.require(id).id());
            assertEquals(id, RezkaRef.require("https://x.example/" + id).id());
        }
        assertEquals("981", RezkaRef.require(MOVIE).postId());
    }

    @Test
    void personsAndGarbage() {
        final RezkaRef p = RezkaRef.require("https://rezka.ag/person/123-lana-wachowski/?x=1");
        assertTrue(p.isPerson());
        assertEquals("person/123-lana-wachowski", p.id());
        assertTrue(RezkaRef.parse("https://rezka.ag/").isEmpty());
        assertTrue(RezkaRef.parse("https://youtube.com/watch?v=1").isEmpty());
        assertTrue(RezkaRef.parse(MOVIE + "#bogus").isEmpty());
        assertTrue(RezkaRef.parse(null).isEmpty());
    }

    @Test
    void factoriesPartitionTheUrlSpace() throws ParsingException {
        final var stream = RezkaLinkHandlerFactory.stream();
        final var playlist = RezkaLinkHandlerFactory.playlist();
        final var channel = RezkaLinkHandlerFactory.channel();
        assertTrue(stream.acceptUrl("https://rezka.ag/" + MOVIE));
        assertTrue(stream.acceptUrl("https://rezka.ag/" + MOVIE + "#s=1&e=2"));
        assertFalse(stream.acceptUrl("https://rezka.ag/" + MOVIE + "#s=1"));
        assertFalse(stream.acceptUrl("https://rezka.ag/" + MOVIE + "#list"));
        assertTrue(playlist.acceptUrl("https://rezka.ag/" + MOVIE + "#s=1"));
        assertTrue(playlist.acceptUrl("https://rezka.ag/" + MOVIE + "#list"));
        assertFalse(playlist.acceptUrl("https://rezka.ag/" + MOVIE));
        assertTrue(channel.acceptUrl("https://rezka.ag/person/1-a/"));
        assertFalse(channel.acceptUrl("https://rezka.ag/" + MOVIE));
        assertEquals("https://rezka.ag/" + MOVIE, stream.getUrl(stream.getId("https://hdrezka.me/" + MOVIE)));
        assertThrows(ParsingException.class, () -> stream.getId("https://example.com/"));
    }

    @Test
    void searchUrlRoundTrip() {
        final var f = new RezkaSearchQueryHandlerFactory();
        final String url = f.getUrl("тёмный рыцарь & co", java.util.List.of(), java.util.List.of());
        assertEquals("тёмный рыцарь & co", f.getSearchString(url));
    }
}
