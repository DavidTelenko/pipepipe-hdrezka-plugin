package io.github.davidtelenko.hdrezka.linkhandler;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mirror-independent identity of an HDRezka entity. The id is the site path plus an optional
 * fragment, so it survives mirror rotation:
 * <pre>
 *   films/fiction/981-matrica-1999-latest.html            movie (or series, default episode)
 *   series/drama/1-x.html#s=2&amp;e=5                          episode
 *   series/drama/1-x.html#s=2                              season playlist
 *   series/drama/1-x.html#list                             whole series playlist
 *   person/123-name                                        virtual channel (person)
 * </pre>
 * The canonical URL is {@link RezkaConfig#CANONICAL_HOST} + "/" + id; the active mirror is only
 * substituted when a request is made.
 */
public record RezkaRef(String path, int season, int episode, boolean list) {
    private static final Pattern MEDIA = Pattern.compile("^(?:https?://[^/]+)?/?((?:"
            + RezkaConfig.defaults().get(RezkaConfig.CONST_MEDIA_DIRS)
            + ")/[^?#]+?\\.html)(?:#(.*))?$");
    private static final Pattern PERSON =
            Pattern.compile("^(?:https?://[^/]+)?/?(person/\\d+-[^/?#]+)/?(?:[?#].*)?$");
    private static final Pattern FRAGMENT = Pattern.compile("^s=(\\d+)(?:&e=(\\d+))?$");

    public static Optional<RezkaRef> parse(final String urlOrId) {
        if (urlOrId == null) {
            return Optional.empty();
        }
        final Matcher person = PERSON.matcher(urlOrId);
        if (person.matches()) {
            return Optional.of(new RezkaRef(person.group(1), 0, 0, false));
        }
        final Matcher media = MEDIA.matcher(urlOrId);
        if (!media.matches()) {
            return Optional.empty();
        }
        final String fragment = media.group(2);
        if (fragment == null || fragment.isEmpty()) {
            return Optional.of(new RezkaRef(media.group(1), 0, 0, false));
        }
        if ("list".equals(fragment)) {
            return Optional.of(new RezkaRef(media.group(1), 0, 0, true));
        }
        final Matcher f = FRAGMENT.matcher(fragment);
        if (!f.matches()) {
            return Optional.empty();
        }
        return Optional.of(new RezkaRef(media.group(1), Integer.parseInt(f.group(1)),
                f.group(2) == null ? 0 : Integer.parseInt(f.group(2)), false));
    }

    public static RezkaRef require(final String urlOrId) {
        return parse(urlOrId).orElseThrow(() -> new IllegalArgumentException("Not an HDRezka id: " + urlOrId));
    }

    public boolean isPerson() {
        return path.startsWith("person/");
    }

    public boolean isEpisode() {
        return season > 0 && episode > 0;
    }

    public boolean isSeason() {
        return season > 0 && episode == 0;
    }

    /** Numeric DLE post id, the leading digits of the last path segment. */
    public String postId() {
        final String last = path.substring(path.lastIndexOf('/') + 1);
        final Matcher m = Pattern.compile("^(\\d+)").matcher(last);
        return m.find() ? m.group(1) : "";
    }

    public RezkaRef withoutFragment() {
        return new RezkaRef(path, 0, 0, false);
    }

    public RezkaRef episode(final int s, final int e) {
        return new RezkaRef(path, s, e, false);
    }

    public RezkaRef season(final int s) {
        return new RezkaRef(path, s, 0, false);
    }

    public RezkaRef asList() {
        return new RezkaRef(path, 0, 0, true);
    }

    public String id() {
        if (list) {
            return path + "#list";
        }
        if (isEpisode()) {
            return path + "#s=" + season + "&e=" + episode;
        }
        return season > 0 ? path + "#s=" + season : path;
    }

    public String canonicalUrl() {
        return RezkaConfig.CANONICAL_HOST + "/" + id();
    }
}
