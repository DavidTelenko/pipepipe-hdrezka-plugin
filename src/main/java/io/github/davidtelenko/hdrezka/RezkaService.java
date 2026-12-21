package io.github.davidtelenko.hdrezka;

import static org.schabi.newpipe.extractor.StreamingService.ServiceInfo.MediaCapability.COMMENTS;
import static org.schabi.newpipe.extractor.StreamingService.ServiceInfo.MediaCapability.VIDEO;

import java.util.List;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.extractor.RezkaChannelExtractor;
import io.github.davidtelenko.hdrezka.extractor.RezkaCommentsExtractor;
import io.github.davidtelenko.hdrezka.extractor.RezkaKioskExtractor;
import io.github.davidtelenko.hdrezka.extractor.RezkaPlaylistExtractor;
import io.github.davidtelenko.hdrezka.extractor.RezkaSearchExtractor;
import io.github.davidtelenko.hdrezka.extractor.RezkaStreamExtractor;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaLinkHandlerFactory;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaSearchQueryHandlerFactory;
import io.github.davidtelenko.hdrezka.net.RezkaRuntime;

import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.channel.ChannelTabExtractor;
import org.schabi.newpipe.extractor.comments.CommentsExtractor;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.kiosk.KioskList;
import org.schabi.newpipe.extractor.linkhandler.LinkHandler;
import org.schabi.newpipe.extractor.linkhandler.LinkHandlerFactory;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.StreamExtractor;
import org.schabi.newpipe.extractor.subscription.SubscriptionExtractor;
import org.schabi.newpipe.extractor.suggestion.SuggestionExtractor;

public final class RezkaService extends StreamingService {
    private final RezkaRuntime runtime;

    public RezkaService(final int id, final PluginPreferences preferences) {
        super(id, "HDRezka", List.of(VIDEO, COMMENTS));
        this.runtime = new RezkaRuntime(preferences, this::getTokens);
    }

    public RezkaRuntime runtime() {
        return runtime;
    }

    /** Stable on purpose: persisted URLs never depend on the live mirror. */
    @Override
    public String getBaseUrl() {
        return RezkaConfig.CANONICAL_HOST;
    }

    @Override
    public LinkHandlerFactory getStreamLHFactory() {
        return RezkaLinkHandlerFactory.stream();
    }

    @Override
    public ListLinkHandlerFactory getChannelLHFactory() {
        return RezkaLinkHandlerFactory.channel();
    }

    @Override
    public ListLinkHandlerFactory getChannelTabLHFactory() {
        return null;
    }

    @Override
    public ListLinkHandlerFactory getPlaylistLHFactory() {
        return RezkaLinkHandlerFactory.playlist();
    }

    @Override
    public SearchQueryHandlerFactory getSearchQHFactory() {
        return new RezkaSearchQueryHandlerFactory();
    }

    @Override
    public ListLinkHandlerFactory getCommentsLHFactory() {
        return RezkaLinkHandlerFactory.stream();
    }

    @Override
    public SearchExtractor getSearchExtractor(final SearchQueryHandler queryHandler) {
        return new RezkaSearchExtractor(this, queryHandler);
    }

    @Override
    public SuggestionExtractor getSuggestionExtractor() {
        return null;
    }

    @Override
    public SubscriptionExtractor getSubscriptionExtractor() {
        return null;
    }

    @Override
    public KioskList getKioskList() throws ExtractionException {
        final KioskList list = new KioskList(this);
        final ListLinkHandlerFactory factory = RezkaKioskExtractor.linkHandlerFactory();
        try {
            list.addKioskEntry((service, url, id) ->
                    new RezkaKioskExtractor(service, factory.fromUrl(url), id), factory, RezkaKioskExtractor.ID);
        } catch (final Exception e) {
            throw new ExtractionException("Cannot register kiosk", e);
        }
        list.setDefaultKiosk(RezkaKioskExtractor.ID);
        return list;
    }

    @Override
    public ChannelExtractor getChannelExtractor(final ListLinkHandler linkHandler) {
        return new RezkaChannelExtractor(this, linkHandler);
    }

    @Override
    public ChannelTabExtractor getChannelTabExtractor(final ListLinkHandler linkHandler)
            throws ExtractionException {
        throw new ExtractionException("Channel tabs are not supported");
    }

    @Override
    public PlaylistExtractor getPlaylistExtractor(final ListLinkHandler linkHandler) {
        return new RezkaPlaylistExtractor(this, linkHandler);
    }

    @Override
    public StreamExtractor getStreamExtractor(final LinkHandler linkHandler) {
        return new RezkaStreamExtractor(this, linkHandler);
    }

    @Override
    public CommentsExtractor getCommentsExtractor(final ListLinkHandler linkHandler)
            throws ExtractionException {
        return new RezkaCommentsExtractor(this, linkHandler);
    }
}
