package io.github.davidtelenko.hdrezka.linkhandler;

import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.search.filter.FilterItem;

import java.util.List;
import java.util.function.Predicate;

/** One factory class for streams, playlists and channels; they differ only in what they accept. */
public final class RezkaLinkHandlerFactory extends ListLinkHandlerFactory {
    private static final Predicate<RezkaRef> STREAM =
            r -> !r.isPerson() && !r.list() && !r.isSeason();
    private static final Predicate<RezkaRef> PLAYLIST =
            r -> !r.isPerson() && (r.list() || r.isSeason());
    private static final Predicate<RezkaRef> CHANNEL = RezkaRef::isPerson;

    private final Predicate<RezkaRef> accepts;

    private RezkaLinkHandlerFactory(final Predicate<RezkaRef> accepts) {
        this.accepts = accepts;
    }

    public static RezkaLinkHandlerFactory stream() {
        return new RezkaLinkHandlerFactory(STREAM);
    }

    public static RezkaLinkHandlerFactory playlist() {
        return new RezkaLinkHandlerFactory(PLAYLIST);
    }

    public static RezkaLinkHandlerFactory channel() {
        return new RezkaLinkHandlerFactory(CHANNEL);
    }

    @Override
    public String getId(final String url) throws ParsingException {
        return RezkaRef.parse(url).filter(accepts).map(RezkaRef::id)
                .orElseThrow(() -> new ParsingException("Not an HDRezka URL: " + url));
    }

    @Override
    public String getUrl(final String id) throws ParsingException {
        return RezkaRef.parse(id).filter(accepts).map(RezkaRef::canonicalUrl)
                .orElseThrow(() -> new ParsingException("Not an HDRezka id: " + id));
    }

    @Override
    public String getUrl(final String id, final List<FilterItem> contentFilter,
                         final List<FilterItem> sortFilter) throws ParsingException {
        return getUrl(id);
    }

    @Override
    public boolean onAcceptUrl(final String url) {
        return RezkaRef.parse(url).filter(accepts).isPresent();
    }
}
