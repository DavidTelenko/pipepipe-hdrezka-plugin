package io.github.davidtelenko.hdrezka.parse;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A movie / series page: metadata, voice-overs and the episode tree. */
public final class MediaPage {
    private static final Pattern INIT_MOVIE =
            Pattern.compile("initCDNMoviesEvents\\(\\s*(\\d+)\\s*,\\s*(\\d+)");
    private static final Pattern INIT_SERIES =
            Pattern.compile("initCDNSeriesEvents\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)");
    private static final Pattern ORIGINAL =
            Pattern.compile("original|оригинал", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern MINUTES = Pattern.compile("(\\d+)\\s*(?:мин|min)");

    public record Person(RezkaRef ref, String name) {
    }

    public record Translator(String id, String name, boolean camrip, boolean ads, boolean director) {
    }

    public record Episode(int season, int episode) {
    }

    public final String title;
    public final String originalTitle;
    public final String cover;
    public final String description;
    public final String year;
    public final long durationSeconds;
    public final List<Person> directors;
    public final List<Translator> translators;
    /** season number to episode numbers, ascending. Empty for movies. */
    public final NavigableMap<Integer, List<Integer>> seasons;
    /** Voice-over / season / episode the page itself starts on (0 when unknown). */
    public final String defaultTranslatorId;
    public final int defaultSeason;
    public final int defaultEpisode;

    private MediaPage(final Document doc, final RezkaConfig cfg) {
        title = text(doc, cfg.get(RezkaConfig.SEL_TITLE));
        originalTitle = text(doc, cfg.get(RezkaConfig.SEL_ORIG_TITLE));
        final Element coverEl = doc.selectFirst(cfg.get(RezkaConfig.SEL_COVER));
        cover = coverEl == null ? "" : coverEl.attr("src");
        description = text(doc, cfg.get(RezkaConfig.SEL_DESCRIPTION));

        String yearValue = "";
        long seconds = 0;
        final List<Person> people = new ArrayList<>();
        for (final Element row : doc.select(cfg.get(RezkaConfig.SEL_INFO_ROW))) {
            final Element label = row.selectFirst(cfg.get(RezkaConfig.SEL_INFO_LABEL));
            if (label == null) {
                continue;
            }
            final String name = label.text();
            final String value = row.text().replace(name, "").trim();
            if (name.contains(cfg.get(RezkaConfig.CONST_LABEL_DURATION))) {
                final Matcher m = MINUTES.matcher(value);
                seconds = m.find() ? Long.parseLong(m.group(1)) * 60 : 0;
            } else if (name.contains(cfg.get(RezkaConfig.CONST_LABEL_YEAR))) {
                final Matcher m = Pattern.compile("\\d{4}").matcher(value);
                yearValue = m.find() ? m.group() : "";
            } else if (name.contains(cfg.get(RezkaConfig.CONST_LABEL_DIRECTOR))) {
                for (final Element a : row.select(cfg.get(RezkaConfig.SEL_PERSON_LINK))) {
                    RezkaRef.parse(a.attr("href")).ifPresent(r -> people.add(new Person(r, a.text().trim())));
                }
            }
        }
        year = yearValue;
        durationSeconds = seconds;
        directors = people;

        final String html = doc.outerHtml();
        final Matcher series = INIT_SERIES.matcher(html);
        final Matcher movie = INIT_MOVIE.matcher(html);
        String translator = "";
        int season = 0;
        int episode = 0;
        if (series.find()) {
            translator = series.group(2);
            season = Integer.parseInt(series.group(3));
            episode = Integer.parseInt(series.group(4));
        } else if (movie.find()) {
            translator = movie.group(2);
        }
        defaultTranslatorId = translator;
        defaultSeason = season;
        defaultEpisode = episode;

        translators = parseTranslators(doc, cfg, translator);
        seasons = new TreeMap<>();
        collectEpisodes(doc, cfg, seasons);
        if (seasons.isEmpty() && season > 0 && episode > 0) {
            // The page initialises a series player but the episode list is missing or renamed.
            seasons.put(season, new ArrayList<>(List.of(episode)));
        }
    }

    public static MediaPage parse(final Document doc, final RezkaConfig cfg) {
        return new MediaPage(doc, cfg);
    }

    public boolean isSeries() {
        return !seasons.isEmpty();
    }

    public Optional<Person> primaryDirector() {
        return directors.stream().findFirst();
    }

    /** The episode the page opens on, else the very first one. */
    public Episode firstEpisode() {
        if (defaultSeason > 0 && defaultEpisode > 0) {
            return new Episode(defaultSeason, defaultEpisode);
        }
        final Map.Entry<Integer, List<Integer>> first = seasons.firstEntry();
        return new Episode(first.getKey(), first.getValue().get(0));
    }

    /** Whether {@code (season, episode)} is already present in {@link #seasons}. */
    public boolean hasEpisode(final int season, final int episode) {
        final List<Integer> eps = seasons.get(season);
        return eps != null && eps.contains(episode);
    }

    /** Episodes after {@code current} in watching order (empty for movies and the last episode). */
    public List<Episode> episodesAfter(final Episode current) {
        final List<Episode> list = new ArrayList<>();
        for (final Map.Entry<Integer, List<Integer>> season : seasons.tailMap(current.season(), true).entrySet()) {
            for (final int e : season.getValue()) {
                if (season.getKey() > current.season() || e > current.episode()) {
                    list.add(new Episode(season.getKey(), e));
                }
            }
        }
        return list;
    }

    private static List<Translator> parseTranslators(final Document doc, final RezkaConfig cfg,
                                                     final String fallbackId) {
        final List<Translator> list = new ArrayList<>();
        for (final Element el : doc.select(cfg.get(RezkaConfig.SEL_TRANSLATORS))) {
            final String id = el.attr("data-translator_id");
            if (id.isEmpty()) {
                continue;
            }
            final String title = el.hasAttr("title") ? el.attr("title") : el.text();
            list.add(new Translator(id, title.trim().isEmpty() ? el.text().trim() : title.trim(),
                    "1".equals(el.attr("data-camrip")), "1".equals(el.attr("data-ads")),
                    "1".equals(el.attr("data-director"))));
        }
        if (!fallbackId.isEmpty() && list.stream().noneMatch(t -> t.id().equals(fallbackId))) {
            // The page's own track is not always listed (single-track pages never list any).
            list.add(new Translator(fallbackId, "Original", false, false, false));
        }
        // Default voice-over first, then the original track, then the rest; ads / camrip last.
        list.sort((a, b) -> Integer.compare(rank(a, fallbackId), rank(b, fallbackId)));
        return list;
    }

    private static int rank(final Translator t, final String defaultId) {
        if (t.camrip()) {
            return 4;
        }
        if (t.id().equals(defaultId)) {
            return 0;
        }
        if (ORIGINAL.matcher(t.name()).find()) {
            return 1;
        }
        return t.ads() ? 3 : 2;
    }

    /**
     * Merges the episodes of an HTML fragment (the {@code get_episodes} answer for one voice-over)
     * into {@link #seasons}: a voice-over may offer seasons the page's default one lacks.
     */
    public void addEpisodes(final String html, final RezkaConfig cfg) {
        collectEpisodes(Jsoup.parseBodyFragment(html), cfg, seasons);
    }

    private static void collectEpisodes(final Element root, final RezkaConfig cfg,
                                        final NavigableMap<Integer, List<Integer>> map) {
        for (final Element el : root.select(cfg.get(RezkaConfig.SEL_EPISODES))) {
            try {
                final int s = Integer.parseInt(el.attr("data-season_id"));
                final int e = Integer.parseInt(el.attr("data-episode_id"));
                final List<Integer> eps = map.computeIfAbsent(s, k -> new ArrayList<>());
                if (!eps.contains(e)) {
                    eps.add(e);
                }
            } catch (final NumberFormatException ignored) {
                // markup we do not understand: skip the element
            }
        }
        map.values().forEach(l -> l.sort(null));
    }

    private static String text(final Document doc, final String selector) {
        final Element el = doc.selectFirst(selector);
        return el == null ? "" : el.text().trim();
    }
}
