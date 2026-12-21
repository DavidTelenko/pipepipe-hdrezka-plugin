package io.github.davidtelenko.hdrezka.extractor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.davidtelenko.hdrezka.RezkaService;
import io.github.davidtelenko.hdrezka.parse.CdnStreamsTest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.AntiBotException;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.util.List;
import java.util.Map;

class ExtractorsTest {
    private static final String MOVIE = "films/fiction/981-matrica-1999-latest.html";
    private static final String SERIES = "series/drama/77-x-2020.html";

    private FakeSite site;
    private RezkaService service;

    private static String cdnJson(final String translator, final boolean subs) {
        final String list = "[360p]https://c.example/" + translator + "/360.mp4:hls:manifest.m3u8 or https://c.example/" + translator
                + "/360.mp4,[720p]https://c.example/" + translator + "/720.mp4,[1080p]https://c.example/" + translator + "/1080.mp4";
        return "{\"success\":true,\"url\":\"" + CdnStreamsTest.obfuscate(list) + "\","
                + (subs ? "\"subtitle\":\"[English]https://s.example/en.vtt\",\"subtitle_lns\":{\"English\":\"en\"}}"
                        : "\"subtitle\":false}");
    }

    @BeforeEach
    void setUp() {
        site = new FakeSite();
        service = site.install();
        site.handler = r -> {
            final String url = r.url();
            if (r.httpMethod().equals("POST") && url.startsWith(FakeSite.MIRROR + "/ajax/get_cdn_series/")) {
                final String t = FakeSite.field(r, "translator_id");
                return t.equals("1") ? FakeSite.ok(url, "{\"success\":false}") : FakeSite.ok(url, cdnJson(t, t.equals("238")));
            }
            if (url.equals(FakeSite.MIRROR + "/" + MOVIE)) {
                return FakeSite.ok(url, FakeSite.page("movie-page.html"));
            }
            if (url.equals(FakeSite.MIRROR + "/" + SERIES)) {
                return FakeSite.ok(url, FakeSite.page("series-page.html"));
            }
            if (url.startsWith(FakeSite.MIRROR + "/search/")) {
                return FakeSite.ok(url, FakeSite.page(url.contains("q=the") ? "search-the.html" : "search-matrix.html"));
            }
            if (url.startsWith(FakeSite.MIRROR + "/person/") || url.equals(FakeSite.MIRROR + "/new/")) {
                return FakeSite.ok(url, FakeSite.page("search-matrix.html"));
            }
            return new Response(404, "nf", Map.of(), "", null, url);
        };
    }

    private StreamExtractor stream(final String idOrUrl) throws Exception {
        final StreamExtractor e = service.getStreamExtractor(service.getStreamLHFactory().fromUrl(idOrUrl));
        e.fetchPage();
        return e;
    }

    @Test
    void movieStreams() throws Exception {
        final StreamExtractor e = stream("https://hdrezka.me/" + MOVIE);
        assertEquals("Тест", e.getName());
        assertEquals("https://rezka.ag/" + MOVIE, e.getUrl());
        assertEquals("https://rezka.ag/person/5-lana", e.getUploaderUrl());
        assertEquals("Лана", e.getUploaderName());
        assertEquals(45 * 60, e.getLength());
        assertTrue(e.getAudioStreams().isEmpty());

        final List<VideoStream> v = e.getVideoStreams();
        // 238 (default, 3 qualities), 56 (camrip, last); translator 1 answers failure and is skipped.
        assertEquals(6, v.size());
        assertEquals("Дубляж", v.get(0).getAudioTrackName());
        assertEquals("Дубляж · 720p", v.get(0).getResolution()); // within the 720p cap first
        assertEquals(List.of("Дубляж · 720p", "Дубляж · 360p", "Дубляж · 1080p"), v.subList(0, 3).stream().map(VideoStream::getResolution).toList());
        assertEquals("TS", v.get(3).getAudioTrackName());
        assertEquals("https://c.example/238/720.mp4", v.get(0).getContent());
        assertEquals(DeliveryMethod.PROGRESSIVE_HTTP, v.get(0).getDeliveryMethod());
        assertEquals(FakeSite.MIRROR + "/", v.get(0).getRequestHeaders().get("Referer"));
        assertTrue(v.get(0).getRequestHeaders().containsKey("User-Agent"));

        assertEquals(1, e.getSubtitlesDefault().size());
        assertEquals("en", e.getSubtitlesDefault().get(0).getLanguageTag());
        assertEquals(1, e.getSubtitles(MediaFormat.VTT).size());
        assertTrue(e.getSubtitles(MediaFormat.SRT).isEmpty());

        final Request post = site.requests.stream().filter(r -> r.httpMethod().equals("POST")).findFirst().orElseThrow();
        assertEquals("981", FakeSite.field(post, "id"));
        assertEquals("get_movie", FakeSite.field(post, "action"));
        assertEquals("XMLHttpRequest", post.headers().get("X-Requested-With").get(0));
    }

    @Test
    void settingsDriveQualityDeliveryAndTranslatorCount() throws Exception {
        site.prefs.put("max_quality", "1080p");
        site.prefs.put("max_translators", "2");
        final List<VideoStream> v = stream("https://rezka.ag/" + MOVIE).getVideoStreams();
        assertEquals("Дубляж · 1080p", v.get(0).getResolution());
        // two translators requested only: 238 and 1 (failed) => 3 streams
        assertEquals(3, v.size());
        site.prefs.put("delivery", "hls");
        final VideoStream first360 = stream("https://rezka.ag/" + MOVIE).getVideoStreams().stream()
                .filter(s -> s.getResolution().endsWith("360p")).findFirst().orElseThrow();
        assertEquals(DeliveryMethod.HLS, first360.getDeliveryMethod());
    }

    @Test
    void episodeUsesSeriesForm() throws Exception {
        final StreamExtractor e = stream("https://rezka.ag/" + SERIES + "#s=2&e=2");
        assertEquals("Тест — S2E2", e.getName());
        final Request post = site.requests.stream().filter(r -> r.httpMethod().equals("POST")).findFirst().orElseThrow();
        assertEquals("get_stream", FakeSite.field(post, "action"));
        assertEquals("2", FakeSite.field(post, "season"));
        assertEquals("2", FakeSite.field(post, "episode"));
    }

    @Test
    void seriesWithoutFragmentOpensOnPageDefault() throws Exception {
        assertEquals("Тест — S2E1", stream("https://rezka.ag/" + SERIES).getName());
    }

    @Test
    void noStreamsIsContentNotAvailable() {
        final var old = site.handler;
        site.handler = r -> r.httpMethod().equals("POST") ? FakeSite.ok(r.url(), "{\"success\":false}") : old.apply(r);
        assertThrows(ContentNotAvailableException.class, () -> stream("https://rezka.ag/" + MOVIE));
    }

    @Test
    void challengeSurfacesAsAntiBot() {
        site.handler = r -> FakeSite.ok(r.url(), "<title>Проверяем, что вы не бот!</title><link href=\"/.within.website/x\">");
        assertThrows(AntiBotException.class, () -> stream("https://rezka.ag/" + MOVIE));
    }

    @Test
    void sessionCookieIsSentWhenLoggedIn() throws Exception {
        service.setTokens("techaro.lol-anubis-auth=abc");
        stream("https://rezka.ag/" + MOVIE);
        assertTrue(site.requests.stream().allMatch(r -> r.headers().get("Cookie").contains("techaro.lol-anubis-auth=abc")));
    }

    @Test
    void seasonAndSeriesPlaylists() throws Exception {
        final PlaylistExtractor season = service.getPlaylistExtractor(
                service.getPlaylistLHFactory().fromUrl("https://rezka.ag/" + SERIES + "#s=1"));
        season.fetchPage();
        assertEquals("Тест — S1", season.getName());
        assertEquals(3, season.getInitialPage().getItems().size());
        assertEquals("https://rezka.ag/" + SERIES + "#s=1&e=3", season.getInitialPage().getItems().get(2).getUrl());

        final PlaylistExtractor all = service.getPlaylistExtractor(
                service.getPlaylistLHFactory().fromUrl("https://rezka.ag/" + SERIES + "#list"));
        all.fetchPage();
        assertEquals(5, all.getStreamCount());
        assertEquals("Лана", all.getUploaderName());
    }

    @Test
    void seasonsOfOtherVoiceOversAreMerged() throws Exception {
        final var base = site.handler;
        site.handler = r -> {
            if (r.httpMethod().equals("POST") && "get_episodes".equals(FakeSite.field(r, "action"))) {
                return FakeSite.ok(r.url(), FakeSite.field(r, "translator_id").equals("238")
                        ? "{\"success\":true,\"episodes\":\"<ul><li class=\\\"b-simple_episode__item\\\" data-season_id=\\\"3\\\" data-episode_id=\\\"1\\\">1</li></ul>\"}"
                        : "{\"success\":false}");
            }
            return base.apply(r);
        };
        final PlaylistExtractor all = service.getPlaylistExtractor(
                service.getPlaylistLHFactory().fromUrl("https://rezka.ag/" + SERIES + "#list"));
        all.fetchPage();
        assertEquals(6, all.getStreamCount());
        assertEquals("https://rezka.ag/" + SERIES + "#s=3&e=1",
                all.getInitialPage().getItems().get(5).getUrl());
    }

    @Test
    void followingEpisodesAreRelatedItemsForAutoEnqueue() throws Exception {
        final StreamExtractor e = stream("https://rezka.ag/" + SERIES + "#s=1&e=2");
        assertTrue(e.isSupportRelatedItems());
        assertEquals(List.of("https://rezka.ag/" + SERIES + "#s=1&e=3", "https://rezka.ag/" + SERIES + "#s=2&e=1",
                        "https://rezka.ag/" + SERIES + "#s=2&e=2"),
                ((org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector) e.getRelatedItems()).getItems()
                        .stream().map(StreamInfoItem::getUrl).toList());
        assertFalse(stream("https://rezka.ag/" + MOVIE).isSupportRelatedItems());
    }

    @Test
    void autoEnqueueContinuesWithSameSeasonThenNextSeasonAndStopsAtTheEnd() throws Exception {
        final String base = "https://rezka.ag/" + SERIES;
        assertEquals(base + "#s=1&e=2", firstRelated(base + "#s=1&e=1"));
        assertEquals(base + "#s=2&e=1", firstRelated(base + "#s=1&e=3"));
        assertEquals(null, firstRelated(base + "#s=2&e=2"));
    }

    @Test
    void autoEnqueueSeesSeasonsOnlyOfferedByVoiceOverEpisodeLists() throws Exception {
        final var base = site.handler;
        site.handler = r -> {
            if (r.httpMethod().equals("POST") && "get_episodes".equals(FakeSite.field(r, "action"))) {
                return FakeSite.ok(r.url(), FakeSite.field(r, "translator_id").equals("238")
                        ? "{\"success\":true,\"episodes\":\"<ul><li class=\\\"b-simple_episode__item\\\" data-season_id=\\\"5\\\" data-episode_id=\\\"7\\\">7</li></ul>\"}"
                        : "{\"success\":false}");
            }
            return base.apply(r);
        };
        final String url = "https://rezka.ag/" + SERIES;
        assertEquals(url + "#s=1&e=2", firstRelated(url + "#s=1&e=1"));
        assertEquals(url + "#s=5&e=7", firstRelated(url + "#s=2&e=2"));
    }

    private String firstRelated(final String url) throws Exception {
        final var items = ((org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector)
                stream(url).getRelatedItems()).getItems();
        return items.isEmpty() ? null : items.get(0).getUrl();
    }

    @Test
    void commentsArePagedAsYoutubeStyleComments() throws Exception {
        final var base = site.handler;
        site.handler = r -> {
            if (!r.url().contains("/ajax/get_comments/")) {
                return base.apply(r);
            }
            assertTrue(r.url().contains("news_id=77"));
            return FakeSite.ok(r.url(), r.url().contains("cpage=1")
                    ? "{\"success\":true,\"comments\":\"<ul><li class=\\\"comments-tree-item\\\" id=\\\"comment-id-501\\\">"
                    + "<div class=\\\"avatar\\\"><img src=\\\"https://a.example/1.png\\\"></div><span class=\\\"name\\\">Ann</span>"
                    + "<span class=\\\"date\\\">вчера</span><div class=\\\"text\\\">Great!</div><span class=\\\"b-comment__likes_count\\\">+7</span></li></ul>\","
                    + "\"navigation\":\"<div class=\\\"b-navigation\\\"><span class=\\\"b-navigation__next\\\"></span></div>\"}"
                    : "{\"success\":true,\"comments\":\"\",\"navigation\":\"\"}");
        };
        assertTrue(stream("https://rezka.ag/" + SERIES).isSupportComments());
        final var comments = service.getCommentsExtractor(
                service.getCommentsLHFactory().fromUrl("https://rezka.ag/" + SERIES));
        comments.fetchPage();
        final var first = comments.getInitialPage();
        final var c = first.getItems().get(0);
        assertEquals("501", c.getCommentId());
        assertEquals("Ann", c.getUploaderName());
        assertEquals("Great!", c.getCommentText().getContent());
        assertEquals("вчера", c.getTextualUploadDate());
        assertEquals(7, c.getLikeCount());
        assertEquals("https://a.example/1.png", c.getUploaderAvatarUrl());
        assertTrue(comments.getPage(first.getNextPage()).getItems().isEmpty());
        assertFalse(comments.getPage(first.getNextPage()).hasNextPage());
    }

    @Test
    void preferredAudioTrackIsLoadedFirst() throws Exception {
        site.prefs.put("preferred_audio", "ts");
        final var v = stream("https://rezka.ag/" + MOVIE).getVideoStreams();
        assertEquals("TS", v.get(0).getAudioTrackName());
    }

    @Test
    void moviePlaylistFallsBackToSingleItem() throws Exception {
        final PlaylistExtractor p = service.getPlaylistExtractor(
                service.getPlaylistLHFactory().fromUrl("https://rezka.ag/" + MOVIE + "#list"));
        p.fetchPage();
        assertEquals(List.of("https://rezka.ag/" + MOVIE),
                p.getInitialPage().getItems().stream().map(StreamInfoItem::getUrl).toList());
    }

    @Test
    void searchMapsSeriesToPlaylistsAndMoviesToStreams() throws Exception {
        final SearchExtractor s = service.getSearchExtractor(service.getSearchQHFactory().fromQuery("the"));
        s.fetchPage();
        final var page = s.getInitialPage();
        final List<InfoItem> items = page.getItems();
        assertTrue(items.stream().anyMatch(i -> i instanceof PlaylistInfoItem p && p.getUrl().endsWith("#list")));
        assertTrue(items.stream().anyMatch(i -> i instanceof StreamInfoItem));
        assertTrue(items.stream().allMatch(i -> i.getUrl().startsWith("https://rezka.ag/")));
        assertTrue(page.hasNextPage());
        assertTrue(page.getNextPage().getUrl().contains("page=2"));
        assertEquals(page.getNextPage().getUrl(), "/search/?do=search&subaction=search&q=the&page=2");
        s.getPage(page.getNextPage()); // follows the link through the same mirror
        assertTrue(site.requests.get(site.requests.size() - 1).url().startsWith(FakeSite.MIRROR + "/search/"));
    }

    @Test
    void searchQueryIsEncodedAndMatrixHasNoNextPage() throws Exception {
        final SearchExtractor s = service.getSearchExtractor(service.getSearchQHFactory().fromQuery("a b&c"));
        s.fetchPage();
        s.getInitialPage();
        assertTrue(site.requests.get(0).url().contains("q=a+b%26c"));
    }

    @Test
    void channelListsFilmography() throws Exception {
        final ChannelExtractor c = service.getChannelExtractor(
                service.getChannelLHFactory().fromUrl("https://hdrezka.me/person/5-lana/"));
        c.fetchPage();
        assertEquals(9, c.getInitialPage().getItems().size());
        assertInstanceOf(StreamInfoItem.class, c.getInitialPage().getItems().get(0));
        assertEquals("https://rezka.ag/person/5-lana", c.getUrl());
        assertEquals(ChannelExtractor.UNKNOWN_SUBSCRIBER_COUNT, c.getSubscriberCount());
    }

    @Test
    void deadMirrorFailsOverToNextOne() throws Exception {
        site.prefs.put("base_url", "");
        final var inner = site.handler;
        site.handler = r -> {
            if (r.url().startsWith("https://rezka.ag")) {
                return new Response(500, "boom", Map.of(), "", null, r.url());
            }
            if (r.url().startsWith("https://rezka-ua.org")) {
                return inner.apply(new Request(r.httpMethod(), r.url().replace("https://rezka-ua.org", FakeSite.MIRROR),
                        r.headers(), r.dataToSend(), r.localization(), r.followRedirects()));
            }
            return new Response(500, "boom", Map.of(), "", null, r.url());
        };
        assertEquals("Тест", stream("https://rezka.ag/" + MOVIE).getName());
    }
 
    @Test
    void serviceHasDefaultKioskSoHostAppDoesNotCrash() throws Exception {
        final var kiosks = service.getKioskList();
        assertEquals("new", kiosks.getDefaultKioskId());
        final var k = kiosks.getDefaultKioskExtractor();
        k.fetchPage();
        assertEquals("New", k.getName());
        assertEquals(9, k.getInitialPage().getItems().size());
    }
}
