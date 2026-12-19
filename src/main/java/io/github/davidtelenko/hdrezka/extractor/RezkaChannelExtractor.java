package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.IOException;

/** A director as a virtual channel; their filmography is the video list. */
public final class RezkaChannelExtractor extends ChannelExtractor {
    private Document doc;
    private RezkaConfig cfg;

    public RezkaChannelExtractor(final StreamingService service, final ListLinkHandler handler) {
        super(service, handler);
    }

    private String path() {
        return "/" + RezkaRef.require(getLinkHandler().getId()).path() + "/";
    }

    @Override
    public void onFetchPage(final Downloader downloader) throws IOException, ExtractionException {
        cfg = Pages.rezka(getService()).runtime().config();
        doc = Pages.fetch(getService(), path());
    }

    private String text(final String key) {
        final Element el = doc.selectFirst(cfg.get(key));
        return el == null ? "" : el.text().trim();
    }

    @Override
    public String getName() {
        return text(RezkaConfig.SEL_PERSON_NAME);
    }

    @Override
    public String getAvatarUrl() {
        final Element el = doc.selectFirst(cfg.get(RezkaConfig.SEL_PERSON_AVATAR));
        return el == null ? "" : el.attr("src");
    }

    @Override
    public long getSubscriberCount() {
        return UNKNOWN_SUBSCRIBER_COUNT;
    }

    @Override
    public String getDescription() {
        return text(RezkaConfig.SEL_PERSON_INFO);
    }

    @Override
    public InfoItemsPage<StreamInfoItem> getInitialPage() throws IOException, ExtractionException {
        return list(doc);
    }

    @Override
    public InfoItemsPage<StreamInfoItem> getPage(final Page page) throws IOException, ExtractionException {
        return list(Pages.fetch(getService(), page.getUrl()));
    }

    private InfoItemsPage<StreamInfoItem> list(final Document document) {
        return Pages.listing(document, cfg, card -> Pages.streamItem(getServiceId(), card));
    }
}
