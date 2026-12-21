package io.github.davidtelenko.hdrezka.config;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;

import org.jsoup.select.Selector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The single place that knows about HDRezka's markup, endpoints and magic constants.
 *
 * <p>Immutable. {@link #defaults()} is compiled in; {@link #overlay(String)} applies a remote
 * JSON payload on top of it. Anything malformed in the payload is ignored key by key, so a bad
 * remote config can never be worse than the bundled one.
 */
public final class RezkaConfig {
    /** Mirror-independent host that is persisted in every item URL. */
    public static final String CANONICAL_HOST = "https://rezka.ag";

    // Selectors
    public static final String SEL_CARD = "sel.card";
    public static final String SEL_CARD_LINK = "sel.card.link";
    public static final String SEL_CARD_INFO = "sel.card.info";
    public static final String SEL_CARD_COVER = "sel.card.cover";
    public static final String SEL_CARD_KIND = "sel.card.kind";
    public static final String SEL_NEXT_PAGE = "sel.next_page";
    public static final String SEL_TITLE = "sel.title";
    public static final String SEL_ORIG_TITLE = "sel.orig_title";
    public static final String SEL_COVER = "sel.cover";
    public static final String SEL_DESCRIPTION = "sel.description";
    public static final String SEL_INFO_ROW = "sel.info_row";
    public static final String SEL_INFO_LABEL = "sel.info_label";
    public static final String SEL_PERSON_LINK = "sel.person_link";
    public static final String SEL_TRANSLATORS = "sel.translators";
    public static final String SEL_EPISODES = "sel.episodes";
    public static final String SEL_PERSON_NAME = "sel.person_name";
    public static final String SEL_PERSON_AVATAR = "sel.person_avatar";
    public static final String SEL_PERSON_INFO = "sel.person_info";
    public static final String SEL_COMMENT = "sel.comment";
    public static final String SEL_COMMENT_AUTHOR = "sel.comment_author";
    public static final String SEL_COMMENT_TEXT = "sel.comment_text";
    public static final String SEL_COMMENT_DATE = "sel.comment_date";
    public static final String SEL_COMMENT_AVATAR = "sel.comment_avatar";
    public static final String SEL_COMMENT_LIKES = "sel.comment_likes";
    public static final String SEL_COMMENTS_NEXT = "sel.comments_next";
    // Endpoints (paths relative to the active mirror)
    public static final String EP_SEARCH = "ep.search";
    public static final String EP_CDN = "ep.cdn";
    public static final String EP_COMMENTS = "ep.comments";
    // Constants
    public static final String CONST_TRASH = "const.trash";
    public static final String CONST_USER_AGENT = "const.user_agent";
    public static final String CONST_MEDIA_DIRS = "const.media_dirs";
    public static final String CONST_SERIES_MARKER = "const.series_marker";
    public static final String CONST_LABEL_DIRECTOR = "const.label.director";
    public static final String CONST_LABEL_DURATION = "const.label.duration";
    public static final String CONST_LABEL_YEAR = "const.label.year";
    public static final String CONST_CHALLENGE_MARKERS = "const.challenge_markers";

    private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
    private static final List<String> DEFAULT_MIRRORS = List.of(
            "https://rezka.ag", "https://rezka-ua.org", "https://hdrezka.me", "https://kinopub.me");

    static {
        DEFAULTS.put(SEL_CARD, ".b-content__inline_item");
        DEFAULTS.put(SEL_CARD_LINK, ".b-content__inline_item-link a");
        DEFAULTS.put(SEL_CARD_INFO, ".b-content__inline_item-link div");
        DEFAULTS.put(SEL_CARD_COVER, ".b-content__inline_item-cover img");
        DEFAULTS.put(SEL_CARD_KIND, ".b-content__inline_item-cover .cat");
        DEFAULTS.put(SEL_NEXT_PAGE, ".b-navigation a:has(.b-navigation__next)");
        DEFAULTS.put(SEL_TITLE, ".b-post__title h1, h1");
        DEFAULTS.put(SEL_ORIG_TITLE, ".b-post__origtitle");
        DEFAULTS.put(SEL_COVER, ".b-sidecover img");
        DEFAULTS.put(SEL_DESCRIPTION, ".b-post__description_text");
        DEFAULTS.put(SEL_INFO_ROW, ".b-post__info tr");
        DEFAULTS.put(SEL_INFO_LABEL, "td.l");
        DEFAULTS.put(SEL_PERSON_LINK, "a[href*=/person/]");
        DEFAULTS.put(SEL_TRANSLATORS, "#translators-list .b-translator__item");
        DEFAULTS.put(SEL_EPISODES, ".b-simple_episode__item[data-season_id][data-episode_id]");
        DEFAULTS.put(SEL_PERSON_NAME, ".b-post__title h1, h1");
        DEFAULTS.put(SEL_PERSON_AVATAR, ".b-sidecover img, .b-person__photo img");
        DEFAULTS.put(SEL_PERSON_INFO, ".b-person__career, .b-post__description_text");
        DEFAULTS.put(SEL_COMMENT, ".comments-tree-item");
        DEFAULTS.put(SEL_COMMENT_AUTHOR, ".name");
        DEFAULTS.put(SEL_COMMENT_TEXT, ".text");
        DEFAULTS.put(SEL_COMMENT_DATE, ".date");
        DEFAULTS.put(SEL_COMMENT_AVATAR, ".ava img, .avatar img");
        DEFAULTS.put(SEL_COMMENT_LIKES, ".b-comment__likes_count, .likes_count");
        DEFAULTS.put(SEL_COMMENTS_NEXT, ".b-navigation a:has(.b-navigation__next)");
        DEFAULTS.put(EP_COMMENTS, "/ajax/get_comments/");
        DEFAULTS.put(EP_SEARCH, "/search/?do=search&subaction=search&q=%s&page=%d");
        DEFAULTS.put(EP_CDN, "/ajax/get_cdn_series/");
        DEFAULTS.put(CONST_TRASH, "@#!^$");
        DEFAULTS.put(CONST_USER_AGENT, "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36");
        DEFAULTS.put(CONST_MEDIA_DIRS, "films|series|cartoons|animation|show");
        DEFAULTS.put(CONST_SERIES_MARKER, "сериал");
        DEFAULTS.put(CONST_LABEL_DIRECTOR, "Режиссер");
        DEFAULTS.put(CONST_LABEL_DURATION, "Время");
        DEFAULTS.put(CONST_LABEL_YEAR, "Дата выхода");
        DEFAULTS.put(CONST_CHALLENGE_MARKERS,
                "/.within.website/|Just a moment|cf-chl|Проверяем, что вы не бот|ddos-guard");
    }

    private final Map<String, String> values;
    private final List<String> mirrors;

    private RezkaConfig(final Map<String, String> values, final List<String> mirrors) {
        this.values = Collections.unmodifiableMap(values);
        this.mirrors = Collections.unmodifiableList(mirrors);
    }

    public static RezkaConfig defaults() {
        return new RezkaConfig(new LinkedHashMap<>(DEFAULTS), new ArrayList<>(DEFAULT_MIRRORS));
    }

    public String get(final String key) {
        return values.get(key);
    }

    public List<String> mirrors() {
        return mirrors;
    }

    /**
     * Applies {@code {"mirrors": [...], "values": {"sel.card": "..."}}}. Unknown keys, non-string
     * values, selectors that do not parse and non-http mirrors are skipped.
     */
    public RezkaConfig overlay(final String json) {
        final JsonObject root;
        try {
            root = JsonParser.object().from(json);
        } catch (final JsonParserException | RuntimeException e) {
            return this;
        }
        final Map<String, String> merged = new LinkedHashMap<>(values);
        final JsonObject remoteValues = root.getObject("values");
        for (final String key : remoteValues.keySet()) {
            final Object value = remoteValues.get(key);
            if (DEFAULTS.containsKey(key) && value instanceof String s && !s.isBlank()
                    && (!key.startsWith("sel.") || isValidSelector(s))) {
                merged.put(key, s);
            }
        }
        final List<String> newMirrors = new ArrayList<>();
        final JsonArray array = root.getArray("mirrors");
        for (final Object o : array) {
            if (o instanceof String s && s.matches("https?://[^/\\s]+")) {
                newMirrors.add(s);
            }
        }
        return new RezkaConfig(merged, newMirrors.isEmpty() ? mirrors : newMirrors);
    }

    static boolean isValidSelector(final String selector) {
        try {
            Selector.select(selector, new org.jsoup.nodes.Document(""));
            return true;
        } catch (final RuntimeException e) {
            return false;
        }
    }
}
