package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;
import io.github.davidtelenko.hdrezka.parse.MediaPage;

import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A season (or, with {@code #list}, a whole series) as a playlist of episodes. */
public final class RezkaPlaylistExtractor extends PlaylistExtractor {
    private RezkaRef ref;
    private MediaPage page;

    public RezkaPlaylistExtractor(final StreamingService service, final ListLinkHandler handler) {
        super(service, handler);
    }

    @Override
    public void onFetchPage(final Downloader downloader) throws IOException, ExtractionException {
        ref = RezkaRef.require(getLinkHandler().getId());
        page = Pages.fetchSeries(getService(), ref);
    }

    @Override
    public String getName() {
        return ref.isSeason() ? page.title + " — S" + ref.season() : page.title;
    }

    @Override
    public String getThumbnailUrl() {
        return page.cover;
    }

    @Override
    public String getUploaderUrl() {
        return page.primaryDirector().map(p -> p.ref().canonicalUrl()).orElse("");
    }

    @Override
    public String getUploaderName() {
        return page.primaryDirector().map(MediaPage.Person::name).orElse("");
    }

    @Override
    public String getUploaderAvatarUrl() {
        return "";
    }

    @Override
    public boolean isUploaderVerified() {
        return false;
    }

    @Override
    public long getStreamCount() {
        return episodes().size();
    }

    @Override
    public InfoItemsPage<StreamInfoItem> getInitialPage() {
        final List<StreamInfoItem> items = new ArrayList<>();
        for (final MediaPage.Episode e : episodes()) {
            final boolean movie = e.season() == 0;
            final StreamInfoItem item = Pages.stream(getServiceId(),
                    (movie ? ref.withoutFragment() : ref.episode(e.season(), e.episode())).canonicalUrl(),
                    movie ? page.title : page.title + " S" + e.season() + "E" + e.episode());
            item.setThumbnailUrl(page.cover);
            item.setDuration(page.durationSeconds);
            item.setUploaderName(getUploaderName());
            item.setUploaderUrl(getUploaderUrl());
            items.add(item);
        }
        return new InfoItemsPage<>(items, null, new ArrayList<>());
    }

    @Override
    public InfoItemsPage<StreamInfoItem> getPage(final Page nextPage) {
        return InfoItemsPage.emptyPage();
    }

    private List<MediaPage.Episode> episodes() {
        final List<MediaPage.Episode> list = new ArrayList<>();
        for (final Map.Entry<Integer, List<Integer>> season : page.seasons.entrySet()) {
            if (ref.isSeason() && season.getKey() != ref.season()) {
                continue;
            }
            season.getValue().forEach(e -> list.add(new MediaPage.Episode(season.getKey(), e)));
        }
        if (list.isEmpty()) {
            // A movie that a listing mistook for a series: expose it as a one-item playlist.
            list.add(new MediaPage.Episode(0, 0));
        }
        return list;
    }
}
