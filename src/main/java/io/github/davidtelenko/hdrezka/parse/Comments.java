package io.github.davidtelenko.hdrezka.parse;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One page of the {@code get_comments} AJAX answer: an HTML fragment of the comment tree. */
public final class Comments {
    private static final Pattern DIGITS = Pattern.compile("-?\\d+");

    public record Comment(String id, String author, String text, String date, String avatar, int likes) {
    }

    public final List<Comment> items;
    public final boolean hasNext;

    private Comments(final List<Comment> items, final boolean hasNext) {
        this.items = items;
        this.hasNext = hasNext;
    }

    /** @return the parsed page; empty when the server reports failure. */
    public static Comments parse(final String json, final RezkaConfig cfg) throws JsonParserException {
        final JsonObject o = JsonParser.object().from(json);
        final List<Comment> items = new ArrayList<>();
        if (!o.getBoolean("success", true)) {
            return new Comments(items, false);
        }
        for (final Element el : Jsoup.parseBodyFragment(o.getString("comments", "")).select(cfg.get(RezkaConfig.SEL_COMMENT))) {
            final Element scope = ownScope(el);
            final String text = text(scope, cfg.get(RezkaConfig.SEL_COMMENT_TEXT));
            if (text.isEmpty()) {
                continue;
            }
            final Element avatar = scope.selectFirst(cfg.get(RezkaConfig.SEL_COMMENT_AVATAR));
            final Matcher likes = DIGITS.matcher(text(scope, cfg.get(RezkaConfig.SEL_COMMENT_LIKES)));
            final String id = el.id().replaceAll("\\D", "");
            items.add(new Comment(id.isEmpty() ? el.attr("data-id") : id,
                    text(scope, cfg.get(RezkaConfig.SEL_COMMENT_AUTHOR)),
                    text, text(scope, cfg.get(RezkaConfig.SEL_COMMENT_DATE)),
                    avatar == null ? "" : avatar.attr("src"), likes.find() ? Integer.parseInt(likes.group()) : 0));
        }
        final boolean next = !items.isEmpty()
                && !Jsoup.parseBodyFragment(o.getString("navigation", "")).select(cfg.get(RezkaConfig.SEL_COMMENTS_NEXT)).isEmpty();
        return new Comments(items, next);
    }

    private static Element ownScope(final Element el) {
        final Element own = el.selectFirst("> div > .b-comment, > .b-comment");
        return own != null ? own : el;
    }

    private static String text(final Element root, final String selector) {
        final Element el = root.selectFirst(selector);
        return el == null ? "" : el.text().trim();
    }
}
