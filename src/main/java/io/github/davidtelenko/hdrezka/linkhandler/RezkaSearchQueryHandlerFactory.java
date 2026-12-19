package io.github.davidtelenko.hdrezka.linkhandler;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.search.filter.FilterItem;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class RezkaSearchQueryHandlerFactory extends SearchQueryHandlerFactory {
    @Override
    public String getUrl(final String query, final List<FilterItem> contentFilter,
                         final List<FilterItem> sortFilter) {
        return RezkaConfig.CANONICAL_HOST + "/search/?do=search&subaction=search&q="
                + URLEncoder.encode(query, StandardCharsets.UTF_8);
    }

    @Override
    public String getSearchString(final String url) {
        final String q = URI.create(url).getRawQuery();
        if (q == null) {
            return "";
        }
        for (final String pair : q.split("&")) {
            if (pair.startsWith("q=")) {
                return URLDecoder.decode(pair.substring(2), StandardCharsets.UTF_8);
            }
        }
        return "";
    }
}
