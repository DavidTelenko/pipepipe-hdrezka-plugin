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
import org.schabi.newpipe.extractor.StreamingService.ServiceInfo.MediaCapability;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.comments.CommentsInfo;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.AntiBotException;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.util.List;
import java.util.Locale;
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

        // 238 (default) and 56 (camrip); translator 1 answers failure and is skipped.
        final List<AudioStream> a = e.getAudioStreams();
        assertEquals(2, a.size());
        assertEquals("238", a.get(0).getAudioTrackId());
        assertEquals("Дубляж (default)", a.get(0).getAudioTrackName());
        assertEquals("56", a.get(1).getAudioTrackId());
        assertEquals("TS", a.get(1).getAudioTrackName());

        // With max_quality="720p", all qualities stay listed per translator, preferred first with clean resolution labels.
        final List<VideoStream> v = e.getVideoStreams();
        assertEquals(6, v.size());
        assertEquals("Дубляж (default)", v.get(0).getAudioTrackName());
        assertEquals(List.of("720p", "360p", "1080p"),
                v.subList(0, 3).stream().map(VideoStream::getResolution).toList());
        assertEquals("TS", v.get(3).getAudioTrackName());
        assertEquals(List.of("720p", "360p", "1080p"),
                v.subList(3, 6).stream().map(VideoStream::getResolution).toList());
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
        site.prefs.put("delivery", "hls");
        final List<VideoStream> v = stream("https://rezka.ag/" + MOVIE).getVideoStreams();
        // two translators requested only: 238 and 1 (failed) => all 3 qualities of 238 kept, preferred first
        assertEquals(List.of("1080p", "720p", "360p"), v.stream().map(VideoStream::getResolution).toList());
        final VideoStream first360 = v.stream()
                .filter(s -> s.getResolution().equals("360p")).findFirst().orElseThrow();
        assertEquals(DeliveryMethod.HLS, first360.getDeliveryMethod());
    }

    @Test
    void preferredQualityKeepsAllQualitiesAndPreselectsPreferredSameResolutionVariant() throws Exception {
        final var base = site.handler;
        final String variants = "[360p]https://c.example/360.mp4,[720p]https://c.example/720.mp4,"
                + "[1080p]https://c.example/1080.mp4,[1080p Ultra]https://c.example/1080u.mp4,"
                + "[2K]https://c.example/2k.mp4";
        final String json = "{\"success\":true,\"url\":\"" + CdnStreamsTest.obfuscate(variants) + "\",\"subtitle\":false}";
        site.handler = r -> r.httpMethod().equals("POST") && r.url().contains("/ajax/get_cdn_series/")
                ? FakeSite.ok(r.url(), json)
                : base.apply(r);
        site.prefs.put("max_translators", "1");

        // Prefer Ultra: all 5 qualities remain exposed, and PipePipe's same-height tie-breaker
        // (lower bitrate wins in VideoStreamSelector.compareVideoStreamResolution) picks 1080p Ultra.
        site.prefs.put("max_quality", "ultra, 1080");
        final List<VideoStream> ultraPref = stream("https://rezka.ag/" + MOVIE).getVideoStreams();
        assertEquals(List.of("1080p Ultra", "1080p", "720p", "360p", "1440p"),
                ultraPref.stream().map(VideoStream::getResolution).toList());
        final VideoStream ultra1 = ultraPref.get(0);
        final VideoStream plain1 = ultraPref.get(1);
        assertTrue(ultra1.getBitrate() < plain1.getBitrate());

        // Prefer plain 1080p: all 5 qualities remain exposed, and plain 1080p beats 1080p Ultra.
        site.prefs.put("max_quality", "1080p");
        final List<VideoStream> plainPref = stream("https://rezka.ag/" + MOVIE).getVideoStreams();
        assertEquals(List.of("1080p", "1080p Ultra", "720p", "360p", "1440p"),
                plainPref.stream().map(VideoStream::getResolution).toList());
        assertTrue(plainPref.get(0).getBitrate() < plainPref.get(1).getBitrate());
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
    void relatedItemsContainsOnlyImmediateNextEpisodeForDeterministicAutoEnqueue() throws Exception {
        // PipePipe shuffles getRelatedItems() for non-YouTube services, so returning more than one
        // episode causes random jumps (e.g. S1E1 -> S5E7).
        final StreamExtractor e = stream("https://rezka.ag/" + SERIES + "#s=1&e=2");
        assertTrue(e.isSupportRelatedItems());
        assertEquals(List.of("https://rezka.ag/" + SERIES + "#s=1&e=3"),
                ((org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector) e.getRelatedItems()).getItems()
                        .stream().map(StreamInfoItem::getUrl).toList());
        assertFalse(stream("https://rezka.ag/" + MOVIE).isSupportRelatedItems());
    }

    @Test
    void autoEnqueueContinuesWithSameSeasonThenNextSeasonAndStopsAtTheEnd() throws Exception {
        final String base = "https://rezka.ag/" + SERIES;
        assertEquals(List.of(base + "#s=1&e=2"), relatedUrls(base + "#s=1&e=1"));
        assertEquals(List.of(base + "#s=2&e=1"), relatedUrls(base + "#s=1&e=3"));
        assertEquals(List.of(), relatedUrls(base + "#s=2&e=2"));
    }

    @Test
    void autoEnqueueSeesSeasonsOnlyOfferedByVoiceOverEpisodeLists() throws Exception {
        final var base = site.handler;
        // Simulate Fargo: page HTML only lists Season 5, while get_episodes supplies Season 1..5.
        site.handler = r -> {
            if (r.url().equals(FakeSite.MIRROR + "/" + SERIES)) {
                return FakeSite.ok(r.url(), FakeSite.page("series-page.html").replace(
                        "<li class=\"b-simple_episode__item\" data-season_id=\"1\" data-episode_id=\"1\">Серия 1</li>"
                                + "<li class=\"b-simple_episode__item\" data-season_id=\"1\" data-episode_id=\"2\">Серия 2</li>"
                                + "<li class=\"b-simple_episode__item\" data-season_id=\"1\" data-episode_id=\"3\">Серия 3</li>"
                                + "<li class=\"b-simple_episode__item\" data-season_id=\"2\" data-episode_id=\"1\">Серия 1</li>"
                                + "<li class=\"b-simple_episode__item\" data-season_id=\"2\" data-episode_id=\"2\">Серия 2</li>",
                        "<li class=\"b-simple_episode__item\" data-season_id=\"5\" data-episode_id=\"7\">Серия 7</li>"));
            }
            if (r.httpMethod().equals("POST") && "get_episodes".equals(FakeSite.field(r, "action"))) {
                return FakeSite.ok(r.url(), FakeSite.field(r, "translator_id").equals("238")
                        ? "{\"success\":true,\"episodes\":\"<ul>"
                        + "<li class=\\\"b-simple_episode__item\\\" data-season_id=\\\"1\\\" data-episode_id=\\\"1\\\">1</li>"
                        + "<li class=\\\"b-simple_episode__item\\\" data-season_id=\\\"1\\\" data-episode_id=\\\"2\\\">2</li>"
                        + "<li class=\\\"b-simple_episode__item\\\" data-season_id=\\\"5\\\" data-episode_id=\\\"7\\\">7</li></ul>\"}"
                        : "{\"success\":false}");
            }
            return base.apply(r);
        };
        final String url = "https://rezka.ag/" + SERIES;
        assertEquals(List.of(url + "#s=1&e=2"), relatedUrls(url + "#s=1&e=1"));
        assertEquals(List.of(url + "#s=5&e=7"), relatedUrls(url + "#s=1&e=2"));
    }

    private List<String> relatedUrls(final String url) throws Exception {
        return ((org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector)
                stream(url).getRelatedItems()).getItems().stream().map(StreamInfoItem::getUrl).toList();
    }

    @Test
    void commentsAreAdvertisedParsedAndPagedThroughCommentsInfo() throws Exception {
        assertTrue(service.getServiceInfo().getMediaCapabilities().contains(MediaCapability.COMMENTS));
        final var base = site.handler;
        site.handler = r -> {
            if (!r.url().contains("/ajax/get_comments/")) {
                return base.apply(r);
            }
            assertTrue(r.url().contains("news_id=77"));
            assertTrue(r.url().contains("cstart="));
            assertEquals("XMLHttpRequest", r.headers().get("X-Requested-With").get(0));
            assertEquals(FakeSite.MIRROR + "/" + SERIES, r.headers().get("Referer").get(0));
            return FakeSite.ok(r.url(), r.url().contains("cstart=1")
                    ? "{\"comments\":\"<ol class=\\\"comments-tree-list\\\"><li id=\\\"comments-tree-item-501\\\" class=\\\"comments-tree-item\\\" data-id=\\\"501\\\" data-indent=\\\"0\\\">"
                    + "<div id='comment-id-501'><div class=\\\"b-comment clearfix\\\"><div class=\\\"ava\\\"><img src=\\\"https://a.example/1.png\\\"></div>"
                    + "<div class=\\\"message\\\"><div class=\\\"info\\\"><span class=\\\"name\\\">Ann</span>, <span class=\\\"date\\\">вчера</span></div>"
                    + "<div class=\\\"text\\\"><div id='comm-id-501'>Great!</div></div>"
                    + "<div class=\\\"actions\\\"><span class=\\\"b-comment__likes_count\\\">(<i class=\\\"positive\\\">7</i>)</span></div></div></div></div>"
                    + "<ol class=\\\"comments-tree-list\\\"><li id=\\\"comments-tree-item-502\\\" class=\\\"comments-tree-item\\\" data-id=\\\"502\\\" data-indent=\\\"1\\\">"
                    + "<div id='comment-id-502'><div class=\\\"b-comment clearfix\\\"><div class=\\\"ava\\\"><img src=\\\"/uploads/2.png\\\"></div>"
                    + "<div class=\\\"message\\\"><div class=\\\"info\\\"><span class=\\\"name\\\">Bob</span>, <span class=\\\"date\\\">сегодня</span></div>"
                    + "<div class=\\\"text\\\"><div id='comm-id-502'>Agreed!</div></div>"
                    + "<div class=\\\"actions\\\"><span class=\\\"b-comment__likes_count\\\">(<i>0</i>)</span></div></div></div></div></li></ol></li></ol>\","
                    + "\"navigation\":\"<div class=\\\"b-navigation\\\"><span>1</span><a href=\\\"javascript:void(0)\\\"><span class=\\\"b-navigation__next i-sprt\\\">&nbsp;</span></a></div>\"}"
                    : "{\"comments\":\"<ol class=\\\"comments-tree-list\\\"><li id=\\\"comments-tree-item-503\\\" class=\\\"comments-tree-item\\\" data-id=\\\"503\\\" data-indent=\\\"0\\\">"
                    + "<div id='comment-id-503'><div class=\\\"b-comment clearfix\\\"><div class=\\\"message\\\"><div class=\\\"info\\\"><span class=\\\"name\\\">Cat</span>, <span class=\\\"date\\\">давно</span></div>"
                    + "<div class=\\\"text\\\"><div id='comm-id-503'>Last page</div></div></div></div></div></li></ol>\","
                    + "\"navigation\":\"<div class=\\\"b-navigation\\\"><span>2</span><span class=\\\"no-page\\\"><span class=\\\"b-navigation__next i-sprt\\\">&nbsp;</span></span></div>\"}");
        };
        final String episodeUrl = "https://rezka.ag/" + SERIES + "#s=1&e=2";
        assertTrue(stream(episodeUrl).isSupportComments());

        // Exercise PipePipe's real entry points: CommentsInfo.getInfo + CommentsInfo.getMoreItems
        // (getMoreItems constructs a fresh CommentsExtractor and calls getPage() without fetchPage()).
        final CommentsInfo info = CommentsInfo.getInfo(service, episodeUrl);
        assertEquals(2, info.getRelatedItems().size());
        final var first = info.getRelatedItems().get(0);
        assertEquals("501", first.getCommentId());
        assertEquals("Ann", first.getUploaderName());
        assertEquals("Great!", first.getCommentText().getContent());
        assertEquals("вчера", first.getTextualUploadDate());
        assertEquals(7, first.getLikeCount());
        assertEquals("https://a.example/1.png", first.getUploaderAvatarUrl());

        final var reply = info.getRelatedItems().get(1);
        assertEquals("502", reply.getCommentId());
        assertEquals("Bob", reply.getUploaderName());
        assertEquals("Agreed!", reply.getCommentText().getContent());
        assertEquals(FakeSite.MIRROR + "/uploads/2.png", reply.getUploaderAvatarUrl());
        assertEquals(0, reply.getLikeCount());

        assertTrue(info.hasNextPage());
        final var second = CommentsInfo.getMoreItems(service, info, info.getNextPage());
        assertEquals(1, second.getItems().size());
        assertEquals("503", second.getItems().get(0).getCommentId());
        assertEquals("Last page", second.getItems().get(0).getCommentText().getContent());
        assertFalse(second.hasNextPage());
    }

    @Test
    void preferredAudioTrackIsSelectedByHostEvenWhenOriginalExists() throws Exception {
        // Make all three translators (238 Дубляж, 1 Original + subs, 56 TS) succeed.
        final var base = site.handler;
        site.handler = r -> r.httpMethod().equals("POST")
                && r.url().startsWith(FakeSite.MIRROR + "/ajax/get_cdn_series/")
                ? FakeSite.ok(r.url(), cdnJson(FakeSite.field(r, "translator_id"), false))
                : base.apply(r);

        site.prefs.put("preferred_audio", "ts");
        final StreamExtractor tsExt = stream("https://rezka.ag/" + MOVIE);
        assertEquals("56", pipePipeDefaultTrackId(tsExt.getAudioStreams()));
        assertEquals("TS (default)", tsExt.getAudioStreams().get(0).getAudioTrackName());
        assertTrue(tsExt.getAudioStreams().stream().anyMatch(a -> a.getAudioTrackName().equals("Orig. + subs")));

        site.prefs.put("preferred_audio", "orig");
        final StreamExtractor origExt = stream("https://rezka.ag/" + MOVIE);
        assertEquals("1", pipePipeDefaultTrackId(origExt.getAudioStreams()));
        assertEquals("Original + subs", origExt.getAudioStreams().get(0).getAudioTrackName());
    }

    /** Mirrors PipePipe's {@code StreamFilters.filterAudioStreamsByLanguage(..., "original")}. */
    private static String pipePipeDefaultTrackId(final List<AudioStream> streams) {
        for (final String marker : List.of("original", "default")) {
            final List<AudioStream> marked = streams.stream()
                    .filter(s -> s.getAudioTrackName().toLowerCase(Locale.ROOT).contains(marker))
                    .toList();
            if (!marked.isEmpty()) {
                assertEquals(1, marked.size(), "Host marker '" + marker + "' must match uniquely");
                return marked.get(0).getAudioTrackId();
            }
        }
        return streams.get(0).getAudioTrackId();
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
