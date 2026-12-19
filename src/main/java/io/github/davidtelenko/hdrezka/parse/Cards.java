package io.github.davidtelenko.hdrezka.parse;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Listing cards as shown in search results and on person pages. */
public final class Cards {
    private Cards() {
    }

    public record Card(RezkaRef ref, String title, String info, String thumbnail, boolean series) {
    }

    public static List<Card> parse(final Document doc, final RezkaConfig cfg) {
        final List<Card> cards = new ArrayList<>();
        for (final Element el : doc.select(cfg.get(RezkaConfig.SEL_CARD))) {
            final Element link = el.selectFirst(cfg.get(RezkaConfig.SEL_CARD_LINK));
            if (link == null) {
                continue;
            }
            final Optional<RezkaRef> ref = RezkaRef.parse(link.attr("href"));
            if (ref.isEmpty() || ref.get().isPerson()) {
                continue;
            }
            final Element info = el.selectFirst(cfg.get(RezkaConfig.SEL_CARD_INFO));
            final Element cover = el.selectFirst(cfg.get(RezkaConfig.SEL_CARD_COVER));
            final Element kind = el.selectFirst(cfg.get(RezkaConfig.SEL_CARD_KIND));
            cards.add(new Card(ref.get().withoutFragment(), link.text().trim(),
                    info == null ? "" : info.text().trim(),
                    cover == null ? "" : cover.absUrl("src").isEmpty() ? cover.attr("src") : cover.absUrl("src"),
                    isSeries(ref.get(), kind, cfg)));
        }
        return cards;
    }

    /** Path of the next listing page, or {@code null} on the last page. */
    public static String nextPagePath(final Document doc, final RezkaConfig cfg) {
        final Element next = doc.selectFirst(cfg.get(RezkaConfig.SEL_NEXT_PAGE));
        if (next == null) {
            return null;
        }
        final String href = next.attr("href");
        if (href.isEmpty()) {
            return null;
        }
        return href.replaceFirst("^https?://[^/]+", "");
    }

    /**
     * Only {@code films/} pages are movies. Cartoons, anime and shows are routinely series that
     * the listing does not flag, and a movie shown as a one-item playlist is harmless whereas a
     * series shown as a movie is unwatchable, so when unsure we choose the playlist.
     */
    private static boolean isSeries(final RezkaRef ref, final Element kind, final RezkaConfig cfg) {
        if (!ref.path().startsWith("films/")) {
            return true;
        }
        return kind != null && kind.text().toLowerCase(Locale.ROOT)
                .contains(cfg.get(RezkaConfig.CONST_SERIES_MARKER));
    }
}
