package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.kiosk.KioskExtractor;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.search.filter.FilterItem;

import java.io.IOException;
import java.util.List;

/**
 * The "New" listing. The host app opens its main screen on the service's default kiosk and
 * crashes when a service has none, so we expose this single one.
 */
public final class RezkaKioskExtractor extends KioskExtractor<InfoItem> {
    public static final String ID = "new";
    private static final String PATH = "/new/";

    public RezkaKioskExtractor(final StreamingService service, final ListLinkHandler handler, final String id) {
        super(service, handler, id);
    }

    public static ListLinkHandlerFactory linkHandlerFactory() {
        return new ListLinkHandlerFactory() {
            @Override
            public String getId(final String url) {
                return ID;
            }

            @Override
            public String getUrl(final String id) {
                return RezkaConfig.CANONICAL_HOST + PATH;
            }

            @Override
            public String getUrl(final String id, final List<FilterItem> contentFilter,
                                 final List<FilterItem> sortFilter) {
                return getUrl(id);
            }

            @Override
            public boolean onAcceptUrl(final String url) {
                return url.contains(PATH);
            }
        };
    }

    @Override
    public void onFetchPage(final Downloader downloader) {
        // The first page is requested lazily.
    }

    @Override
    public String getName() {
        return "New";
    }

    @Override
    public InfoItemsPage<InfoItem> getInitialPage() throws IOException, ExtractionException {
        return page(PATH);
    }

    @Override
    public InfoItemsPage<InfoItem> getPage(final Page page) throws IOException, ExtractionException {
        return page(page.getUrl());
    }

    private InfoItemsPage<InfoItem> page(final String path) throws IOException, ExtractionException {
        return Pages.listing(getService(), path, card -> Pages.item(getServiceId(), card, false));
    }
}
