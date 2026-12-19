package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.RezkaService;
import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;
import io.github.davidtelenko.hdrezka.parse.Cards;
import io.github.davidtelenko.hdrezka.parse.MediaPage;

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
import java.util.List;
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
