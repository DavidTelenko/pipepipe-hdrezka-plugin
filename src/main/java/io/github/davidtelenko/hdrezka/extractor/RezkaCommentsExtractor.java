package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;
import io.github.davidtelenko.hdrezka.parse.Comments;

import com.grack.nanojson.JsonParserException;

import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.comments.CommentsExtractor;
import org.schabi.newpipe.extractor.comments.CommentsInfoItem;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.stream.Description;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The comments of a movie / series page, paged through the site's {@code get_comments} AJAX call. */
public final class RezkaCommentsExtractor extends CommentsExtractor {
    private RezkaRef ref;

    public RezkaCommentsExtractor(final StreamingService service, final ListLinkHandler handler) {
        super(service, handler);
    }

    @Override
    public void onFetchPage(final Downloader downloader) {
        ref();
    }

    private RezkaRef ref() {
        if (ref == null) {
            ref = RezkaRef.require(getLinkHandler().getId());
        }
        return ref;
    }

    @Override
    public InfoItemsPage<CommentsInfoItem> getInitialPage() throws IOException, ExtractionException {
        return page(1);
    }

    @Override
    public InfoItemsPage<CommentsInfoItem> getPage(final Page page) throws IOException, ExtractionException {
        return page(Integer.parseInt(page.getUrl()));
    }

    private InfoItemsPage<CommentsInfoItem> page(final int number) throws IOException, ExtractionException {
        final RezkaRef r = ref();
        final var runtime = Pages.rezka(getService()).runtime();
        final String answer = runtime.http().getAjax(runtime.config().get(RezkaConfig.EP_COMMENTS) + "?t="
                + System.currentTimeMillis() + "&news_id=" + r.postId() + "&cstart=" + number
                + "&type=0&comment_id=0&skin=hdrezka", "/" + r.path());
        final Comments comments;
        try {
            comments = Comments.parse(answer, runtime.config());
        } catch (final JsonParserException e) {
            throw new ExtractionException("Unexpected comments answer", e);
        }
        final List<CommentsInfoItem> items = new ArrayList<>();
        final String mirror = runtime.http().mirror();
        for (final Comments.Comment c : comments.items) {
            final CommentsInfoItem item = new CommentsInfoItem(getServiceId(), r.withoutFragment().canonicalUrl(), "");
            item.setCommentId(c.id());
            item.setCommentText(new Description(c.text(), Description.PLAIN_TEXT));
            item.setUploaderName(c.author());
            item.setUploaderAvatarUrl(c.avatar().startsWith("/") ? mirror + c.avatar() : c.avatar());
            item.setTextualUploadDate(c.date());
            item.setLikeCount(c.likes());
            items.add(item);
        }
        return new InfoItemsPage<>(items, comments.hasNext ? new Page(String.valueOf(number + 1)) : null,
                new ArrayList<>());
    }
}
