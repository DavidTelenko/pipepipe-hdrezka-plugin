package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;
import io.github.davidtelenko.hdrezka.linkhandler.RezkaRef;
import io.github.davidtelenko.hdrezka.net.RezkaHttp;
import io.github.davidtelenko.hdrezka.parse.CdnStreams;
import io.github.davidtelenko.hdrezka.parse.MediaPage;
import io.github.davidtelenko.hdrezka.parse.Preference;
import io.github.davidtelenko.hdrezka.parse.QualitySelector;

import com.grack.nanojson.JsonParserException;

import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.AntiBotException;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.LinkHandler;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.Description;
import org.schabi.newpipe.extractor.stream.StreamExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.extractor.stream.SubtitlesStream;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A movie or one episode. Each voice-over is exposed as an {@link AudioStream} (so PipePipe's
 * audio-track selector and default-track logic work) paired with muxed {@link VideoStream}s tagged
 * with the same {@code audioTrackId}.
 */
public final class RezkaStreamExtractor extends StreamExtractor {
    private static final Pattern HOST_ORIGINAL_MARKER = Pattern.compile("(?i)original");
    private static final Pattern HOST_DEFAULT_MARKER = Pattern.compile("(?i)default");

    private RezkaRef ref;
    private MediaPage page;
    private MediaPage.Episode episode;
    private final List<AudioStream> audios = new ArrayList<>();
    private final List<VideoStream> videos = new ArrayList<>();
    private final List<SubtitlesStream> subtitles = new ArrayList<>();

    public RezkaStreamExtractor(final StreamingService service, final LinkHandler handler) {
        super(service, handler);
    }

    @Override
    public void onFetchPage(final Downloader downloader) throws IOException, ExtractionException {
        final var runtime = Pages.rezka(getService()).runtime();
        final RezkaConfig cfg = runtime.config();
        ref = RezkaRef.require(getLinkHandler().getId());
        page = Pages.fetchMedia(getService(), ref);
        if (page.isSeries()) {
            episode = ref.isEpisode() ? new MediaPage.Episode(ref.season(), ref.episode()) : page.firstEpisode();
        }
        final int max = parseInt(runtime.setting("max_translators"), 32);
        final String quality = runtime.setting("max_quality");
        final String delivery = runtime.setting("delivery");
        final RezkaHttp http = runtime.http();
        final Map<String, SubtitlesStream> subs = new LinkedHashMap<>();
        final List<MediaPage.Translator> translators = preferredFirst(page.translators,
                runtime.setting("preferred_audio"));
        final List<MediaPage.Translator> candidates = translators.subList(0, Math.min(max, translators.size()));
        final boolean multipleTracks = candidates.size() > 1;
        ExtractionException failure = null;

        for (final MediaPage.Translator t : candidates) {
            try {
                final CdnStreams cdn = CdnStreams.parse(
                        http.postForm(cfg.get(RezkaConfig.EP_CDN) + "?t=" + System.currentTimeMillis(),
                                form(t), "/" + ref.path()), cfg);
                if (cdn == null) {
                    continue;
                }
                final List<QualitySelector.Pick> ranked = QualitySelector.rank(cdn.variants, quality, delivery);
                if (ranked.isEmpty()) {
                    continue;
                }
                final boolean isDefault = audios.isEmpty();
                final String trackName = audioTrackDisplayName(t.name(), isDefault, multipleTracks);
                final QualitySelector.Pick audioPick = ranked.stream()
                        .min(Comparator.comparingInt(QualitySelector.Pick::height)).orElse(ranked.get(0));
                audios.add(audio(t, trackName, audioPick, http));
                for (int i = 0; i < ranked.size(); i++) {
                    videos.add(video(t, trackName, ranked.get(i), i + 1, http));
                }
                for (final CdnStreams.Subtitle s : cdn.subtitles) {
                    subs.putIfAbsent(s.url(), subtitle(s, http));
                }
            } catch (final AntiBotException e) {
                throw e;
            } catch (final JsonParserException e) {
                failure = new ExtractionException("Unexpected answer for voice-over " + t.name(), e);
            }
        }
        subtitles.addAll(subs.values());
        if (videos.isEmpty()) {
            throw failure != null ? failure : new ContentNotAvailableException("No playable streams");
        }
    }

    private Map<String, String> form(final MediaPage.Translator t) {
        final Map<String, String> f = new LinkedHashMap<>();
        f.put("id", ref.postId());
        f.put("translator_id", t.id());
        if (episode != null) {
            f.put("season", String.valueOf(episode.season()));
            f.put("episode", String.valueOf(episode.episode()));
            f.put("action", "get_stream");
        } else {
            f.put("is_camrip", t.camrip() ? "1" : "0");
            f.put("is_ads", t.ads() ? "1" : "0");
            f.put("is_director", t.director() ? "1" : "0");
            f.put("action", "get_movie");
        }
        return f;
    }

    private AudioStream audio(final MediaPage.Translator t, final String trackName,
                              final QualitySelector.Pick p, final RezkaHttp http) {
        return new AudioStream.Builder()
                .setId(t.id() + "-audio")
                .setContent(p.url(), true)
                .setMediaFormat(MediaFormat.M4A)
                .setDeliveryMethod(p.hls() ? DeliveryMethod.HLS : DeliveryMethod.PROGRESSIVE_HTTP)
                .setAverageBitrate(128)
                .setAudioTrackId(t.id())
                .setAudioTrackName(trackName)
                .setRequestHeaders(http.streamHeaders())
                .build();
    }

    /**
     * Builds a video stream with {@code preferenceRank} (1 = most preferred) encoded in
     * {@code bitrate}. PipePipe's {@code VideoStreamSelector.compareVideoStreamResolution} breaks
     * same-resolution ties (e.g. {@code 1080p Ultra} vs {@code 1080p}) by preferring lower bitrate
     * values, so this deterministically preselects the preferred variant while keeping every
     * quality in the menu.
     */
    private VideoStream video(final MediaPage.Translator t, final String trackName,
                              final QualitySelector.Pick p, final int preferenceRank, final RezkaHttp http) {
        return new VideoStream.Builder()
                .setId(t.id() + "-" + p.quality() + (p.hls() ? "-hls" : ""))
                .setContent(p.url(), true)
                .setMediaFormat(MediaFormat.MPEG_4)
                .setDeliveryMethod(p.hls() ? DeliveryMethod.HLS : DeliveryMethod.PROGRESSIVE_HTTP)
                .setIsVideoOnly(false)
                .setResolution(resolutionLabel(p))
                .setHeight(p.height())
                .setBitrate(preferenceRank)
                .setAudioTrackId(t.id())
                .setAudioTrackName(trackName)
                .setRequestHeaders(http.streamHeaders())
                .build();
    }

    /**
     * Shapes the track name so PipePipe's {@code StreamFilters.filterAudioStreamsByLanguage}
     * (which selects the first track containing {@code "original"}, else {@code "default"})
     * deterministically chooses our preferred track while leaving all other voice-overs selectable.
     */
    static String audioTrackDisplayName(final String name, final boolean isDefault, final boolean multipleTracks) {
        if (!multipleTracks) {
            return name;
        }
        if (isDefault) {
            final String lower = name.toLowerCase(Locale.ROOT);
            return lower.contains("original") || lower.contains("default") ? name : name + " (default)";
        }
        final String withoutOriginal = HOST_ORIGINAL_MARKER.matcher(name).replaceAll("Orig.");
        return HOST_DEFAULT_MARKER.matcher(withoutOriginal).replaceAll("Def.");
    }

    /** Formats a quality label so PipePipe's {@code VideoStreamSelector} parses its height cleanly. */
    static String resolutionLabel(final QualitySelector.Pick p) {
        final String q = p.quality().trim();
        if (q.equalsIgnoreCase("2K")) {
            return "1440p";
        }
        if (q.equalsIgnoreCase("4K")) {
            return "2160p";
        }
        return q;
    }

    private SubtitlesStream subtitle(final CdnStreams.Subtitle s, final RezkaHttp http) {
        return new SubtitlesStream.Builder()
                .setId(s.code() + "-" + s.language())
                .setContent(s.url(), true)
                .setMediaFormat(s.url().endsWith(".srt") ? MediaFormat.SRT : MediaFormat.VTT)
                .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
                .setLanguageCode(s.code())
                .setAutoGenerated(false)
                .setRequestHeaders(http.streamHeaders())
                .build();
    }

    /** Voice-overs matching the preference first (in its priority order), the site order otherwise kept. */
    static List<MediaPage.Translator> preferredFirst(final List<MediaPage.Translator> all, final String preferred) {
        final Preference pref = new Preference(preferred);
        if (pref.isEmpty()) {
            return all;
        }
        final List<MediaPage.Translator> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparingInt(t -> pref.rank(t.name())));
        return sorted;
    }

    static int parseInt(final String s, final int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (final NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public boolean isSupportComments() {
        return true;
    }

    @Override
    public boolean isSupportRelatedItems() {
        return episode != null;
    }

    /**
     * The single immediate next episode for PipePipe's auto-enqueue. PipePipe shuffles all items
     * in {@code getRelatedItems()} for non-YouTube services, so returning more than one episode
     * would enqueue a random later episode.
     */
    @Override
    public StreamInfoItemsCollector getRelatedItems() throws IOException, ExtractionException {
        final StreamInfoItemsCollector collector = new StreamInfoItemsCollector(getServiceId());
        if (episode != null) {
            Pages.loadEpisodes(getService(), ref, page,
                    () -> page.hasEpisode(episode.season(), episode.episode() + 1));
            page.episodesAfter(episode).stream().findFirst()
                    .ifPresent(next -> collector.addAll(List.of(Pages.episodeItem(getServiceId(), ref, page, next))));
        }
        return collector;
    }

    @Override
    public String getName() {
        return episode == null ? page.title : page.title + " — S" + episode.season() + "E" + episode.episode();
    }

    @Override
    public String getThumbnailUrl() {
        return page.cover;
    }

    @Override
    public Description getDescription() {
        return new Description(page.description, Description.PLAIN_TEXT);
    }

    @Override
    public long getLength() {
        return page.durationSeconds;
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
    public List<AudioStream> getAudioStreams() {
        return audios;
    }

    @Override
    public List<VideoStream> getVideoStreams() {
        return videos;
    }

    @Override
    public List<VideoStream> getVideoOnlyStreams() {
        return List.of();
    }

    @Override
    public List<SubtitlesStream> getSubtitlesDefault() {
        return subtitles;
    }

    @Override
    public List<SubtitlesStream> getSubtitles(final MediaFormat format) {
        return subtitles.stream().filter(s -> s.getFormat() == format).toList();
    }

    @Override
    public StreamType getStreamType() {
        return StreamType.VIDEO_STREAM;
    }
}
