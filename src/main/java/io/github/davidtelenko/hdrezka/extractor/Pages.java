package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.RezkaService;
import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;
import io.github.davidtelenko.hdrezka.parse.Cards;
import io.github.davidtelenko.hdrezka.parse.MediaPage;

import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** Helpers shared by the extractors: fetching documents and turning cards into info items. */
final class Pages {
    private Pages() {
    }

    static RezkaService rezka(final StreamingService service) {
        return (RezkaService) service;
    }

    static Document fetch(final StreamingService service, final String path)
            throws IOException, ExtractionException {
        final var http = rezka(service).runtime().http();
        return Jsoup.parse(http.get(path), http.mirror() + "/");
    }

    static MediaPage fetchMedia(final StreamingService service, final RezkaRef ref)
            throws IOException, ExtractionException {
        final RezkaConfig cfg = rezka(service).runtime().config();
        return MediaPage.parse(fetch(service, "/" + ref.path()), cfg);
    }

    /**
     * Like {@link #fetchMedia} but also asks for the episode list of every voice-over (up to the
     * configured count): the page only lists the seasons of its default one, so e.g. Fargo showed
     * a single season.
     */
    static MediaPage fetchSeries(final StreamingService service, final RezkaRef ref)
            throws IOException, ExtractionException {
        final MediaPage page = fetchMedia(service, ref);
        if (page.isSeries()) {
            loadEpisodes(service, ref, page, null);
        }
        return page;
    }

    /**
     * Merges episode lists from voice-overs (in preferred order) into {@code page}, stopping early
     * once {@code stopWhen} holds (or loading all configured voice-overs when {@code null}).
     */
    static void loadEpisodes(final StreamingService service, final RezkaRef ref, final MediaPage page,
                             final BooleanSupplier stopWhen) throws IOException, ExtractionException {
        if (stopWhen != null && stopWhen.getAsBoolean()) {
            return;
        }
        final var runtime = rezka(service).runtime();
        final int max = RezkaStreamExtractor.parseInt(runtime.setting("max_translators"), 32);
        final List<MediaPage.Translator> translators =
                RezkaStreamExtractor.preferredFirst(page.translators, runtime.setting("preferred_audio"));
        for (final MediaPage.Translator t : translators.subList(0, Math.min(max, translators.size()))) {
            final Map<String, String> form = new LinkedHashMap<>();
            form.put("id", ref.postId());
            form.put("translator_id", t.id());
            form.put("action", "get_episodes");
            try {
                final String answer = runtime.http().postForm(
                        runtime.config().get(RezkaConfig.EP_CDN) + "?t=" + System.currentTimeMillis(),
                        form, "/" + ref.path());
                if (JsonParser.object().from(answer).get("episodes") instanceof String html) {
                    page.addEpisodes(html, runtime.config());
                    if (stopWhen != null && stopWhen.getAsBoolean()) {
                        return;
                    }
                }
            } catch (final JsonParserException e) {
                // this voice-over has nothing more to add
            }
        }
    }

    /** One episode of {@code page} as a list item; season 0 stands for a movie mistaken for a series. */
    static StreamInfoItem episodeItem(final int serviceId, final RezkaRef ref, final MediaPage page,
                                      final MediaPage.Episode e) {
        final boolean movie = e.season() == 0;
        final StreamInfoItem item = stream(serviceId,
                (movie ? ref.withoutFragment() : ref.episode(e.season(), e.episode())).canonicalUrl(),
                movie ? page.title : page.title + " S" + e.season() + "E" + e.episode());
        item.setThumbnailUrl(page.cover);
        item.setDuration(page.durationSeconds);
        item.setUploaderName(page.primaryDirector().map(MediaPage.Person::name).orElse(""));
        item.setUploaderUrl(page.primaryDirector().map(p -> p.ref().canonicalUrl()).orElse(""));
        return item;
    }

    static StreamInfoItem stream(final int serviceId, final String url, final String name) {
        return new StreamInfoItem(serviceId, url, name, StreamType.VIDEO_STREAM);
    }

    /** Series become season-spanning playlists unless {@code allAsStreams} (channel feeds). */
    static InfoItem item(final int serviceId, final Cards.Card card, final boolean allAsStreams) {
        if (card.series() && !allAsStreams) {
            final PlaylistInfoItem p = new PlaylistInfoItem(serviceId, card.ref().asList().canonicalUrl(), card.title());
            p.setThumbnailUrl(card.thumbnail());
            p.setStreamCount(ListExtractor.ITEM_COUNT_UNKNOWN);
            return p;
        }
        return streamItem(serviceId, card);
    }

    static StreamInfoItem streamItem(final int serviceId, final Cards.Card card) {
        final StreamInfoItem s = stream(serviceId, card.ref().canonicalUrl(), card.title());
        s.setThumbnailUrl(card.thumbnail());
        s.setShortDescription(card.info());
        s.setDuration(-1);
        s.setViewCount(-1);
        return s;
    }

    /** Fetches one listing page and parses it. */
    static <T extends InfoItem> InfoItemsPage<T> listing(final StreamingService service, final String path,
            final Function<Cards.Card, T> mapper) throws IOException, ExtractionException {
        return listing(fetch(service, path), rezka(service).runtime().config(), mapper);
    }

    /** Parses one listing page into items plus the link to the next one. */
    static <T extends InfoItem> InfoItemsPage<T> listing(final Document doc, final RezkaConfig cfg,
            final Function<Cards.Card, T> mapper) {
        final List<T> items = new ArrayList<>();
        for (final Cards.Card card : Cards.parse(doc, cfg)) {
            items.add(mapper.apply(card));
        }
        final String next = Cards.nextPagePath(doc, cfg);
        return new InfoItemsPage<>(items, next == null ? null : new Page(next), new ArrayList<>());
    }
}
