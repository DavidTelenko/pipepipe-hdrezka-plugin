package io.github.davidtelenko.hdrezka.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class PagesParsingTest {
    private static final RezkaConfig CFG = RezkaConfig.defaults();

    public static String resource(final String name) throws IOException {
        try (var in = PagesParsingTest.class.getResourceAsStream("/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Document doc(final String name) throws IOException {
        return Jsoup.parse(resource(name), "https://rezka.ag/");
    }

    /** Real search response captured from the site. */
    @Test
    void realSearchCards() throws IOException {
        final List<Cards.Card> cards = Cards.parse(doc("search-matrix.html"), CFG);
        assertEquals(9, cards.size());
        final Cards.Card first = cards.get(0);
        assertEquals("films/fiction/981-matrica-1999-latest.html", first.ref().path());
        assertEquals("Матрица", first.title());
        assertTrue(first.info().startsWith("1999"));
        assertTrue(first.thumbnail().startsWith("https://"));
        assertFalse(first.series());
        assertNull(Cards.nextPagePath(doc("search-matrix.html"), CFG));
    }

    @Test
    void realSearchSeriesAndPaging() throws IOException {
        final Document d = doc("search-the.html");
        final List<Cards.Card> cards = Cards.parse(d, CFG);
        assertTrue(cards.stream().anyMatch(Cards.Card::series));
        assertTrue(cards.stream().anyMatch(c -> !c.series()));
        assertTrue(cards.stream().filter(Cards.Card::series).allMatch(c -> c.title().length() > 0));
        assertEquals("/search/?do=search&subaction=search&q=the&page=2", Cards.nextPagePath(d, CFG));
    }

    @Test
    void moviePage() throws IOException {
        final MediaPage p = MediaPage.parse(doc("movie-page.html"), CFG);
        assertEquals("Тест", p.title);
        assertEquals("Test", p.originalTitle);
        assertEquals("1999", p.year);
        assertEquals(45 * 60, p.durationSeconds);
        assertEquals("Описание фильма.", p.description);
        assertFalse(p.isSeries());
        assertEquals(2, p.directors.size());
        assertEquals("person/5-lana", p.primaryDirector().orElseThrow().ref().id());
        assertEquals("person/6-lilly", p.directors.get(1).ref().id()); // other mirror host normalised
        assertEquals("238", p.defaultTranslatorId);
        // default first, camrip last
        assertEquals(List.of("238", "1", "56"), p.translators.stream().map(MediaPage.Translator::id).toList());
        assertTrue(p.translators.get(2).camrip());
        assertNotNull(p.cover);
    }

    @Test
    void seriesPage() throws IOException {
        final MediaPage p = MediaPage.parse(doc("series-page.html"), CFG);
        assertTrue(p.isSeries());
        assertEquals(List.of(1, 2), List.copyOf(p.seasons.keySet()));
        assertEquals(List.of(1, 2, 3), p.seasons.get(1));
        assertEquals(new MediaPage.Episode(2, 1), p.firstEpisode());
    }

    @Test
    void emptyPageDegradesGracefully() {
        final MediaPage p = MediaPage.parse(Jsoup.parse("<html></html>"), CFG);
        assertEquals("", p.title);
        assertTrue(p.translators.isEmpty());
        assertTrue(p.directors.isEmpty());
        assertFalse(p.isSeries());
    }

    @Test
    void nonFilmListingsAreSeriesWhenUnsure() throws IOException {
        final List<Cards.Card> cards = Cards.parse(doc("search-the.html"), CFG);
        final Cards.Card cartoon = cards.stream()
                .filter(c -> c.ref().path().startsWith("cartoons/")).findFirst().orElseThrow();
        assertTrue(cartoon.series());
    }

    @Test
    void seriesPlayerWithoutEpisodeListStillCountsAsSeries() {
        final MediaPage p = MediaPage.parse(Jsoup.parse(
                "<html><script>initCDNSeriesEvents(77, 238, 3, 4, false, {});</script></html>"), CFG);
        assertTrue(p.isSeries());
        assertEquals(new MediaPage.Episode(3, 4), p.firstEpisode());
    }

    @Test
    void originalTrackRanksRightAfterDefaultAndIsAlwaysPresent() {
        final MediaPage p = MediaPage.parse(Jsoup.parse("<html><body><ul id=\"translators-list\">"
                + "<li class=\"b-translator__item\" data-translator_id=\"5\" title=\"Other\">Other</li>"
                + "<li class=\"b-translator__item\" data-translator_id=\"6\" data-camrip=\"1\" title=\"TS\">TS</li>"
                + "<li class=\"b-translator__item\" data-translator_id=\"7\" title=\"Оригинал\">Оригинал</li>"
                + "</ul><script>initCDNMoviesEvents(1, 99, false, {});</script></body></html>"), CFG);
        // unlisted default (99) is added, original next, camrip last
        assertEquals(List.of("99", "7", "5", "6"), p.translators.stream().map(MediaPage.Translator::id).toList());
    }
}
