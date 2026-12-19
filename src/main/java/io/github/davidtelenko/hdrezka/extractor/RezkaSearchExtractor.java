package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.search.SearchExtractor;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Search: series come back as playlists, everything else as streams. */
public final class RezkaSearchExtractor extends SearchExtractor {
    public RezkaSearchExtractor(final StreamingService service, final SearchQueryHandler handler) {
        super(service, handler);
    }

    @Override
    public void onFetchPage(final Downloader downloader) {
        // Nothing to prefetch: the first page is requested lazily.
    }

    @Override
    protected InfoItemsPage<InfoItem> getInitialPageInternal() throws IOException, ExtractionException {
        final String endpoint = Pages.rezka(getService()).runtime().config().get(RezkaConfig.EP_SEARCH);
        return page(String.format(endpoint,
                URLEncoder.encode(getSearchString(), StandardCharsets.UTF_8), 1));
    }

    @Override
    protected InfoItemsPage<InfoItem> getPageInternal(final Page page) throws IOException, ExtractionException {
        return page(page.getUrl());
    }

    private InfoItemsPage<InfoItem> page(final String path) throws IOException, ExtractionException {
        return Pages.listing(getService(), path, card -> Pages.item(getServiceId(), card, false));
    }
}
