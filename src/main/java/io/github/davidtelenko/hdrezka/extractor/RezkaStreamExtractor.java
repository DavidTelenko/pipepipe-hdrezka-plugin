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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A movie or one episode. Every voice-over is requested separately and exposed as its own set of
 * (muxed) video streams tagged with the voice-over's name as audio track.
 */
public final class RezkaStreamExtractor extends StreamExtractor {
    private RezkaRef ref;
    private MediaPage page;
    private MediaPage.Episode episode;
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
        ExtractionException failure = null;

        for (final MediaPage.Translator t : preferredFirst(page.translators, runtime.setting("preferred_audio"))
                .subList(0, Math.min(max, page.translators.size()))) {
            try {
                final CdnStreams cdn = CdnStreams.parse(
                        http.postForm(cfg.get(RezkaConfig.EP_CDN) + "?t=" + System.currentTimeMillis(),
                                form(t), "/" + ref.path()), cfg);
                if (cdn == null) {
                    continue;
                }
                for (final QualitySelector.Pick p : QualitySelector.rank(cdn.variants, quality, delivery)) {
                    videos.add(video(t, p, http));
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

    private VideoStream video(final MediaPage.Translator t, final QualitySelector.Pick p, final RezkaHttp http) {
        return new VideoStream.Builder()
                .setId(t.id() + "-" + p.quality() + (p.hls() ? "-hls" : ""))
                .setContent(p.url(), true)
                .setMediaFormat(MediaFormat.MPEG_4)
                .setDeliveryMethod(p.hls() ? DeliveryMethod.HLS : DeliveryMethod.PROGRESSIVE_HTTP)
                .setIsVideoOnly(false)
                .setResolution(t.name() + " · " + p.quality())
                .setHeight(p.height())
                .setAudioTrackId(t.id())
                .setAudioTrackName(t.name())
                .setRequestHeaders(http.streamHeaders())
                .build();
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
        sorted.sort(java.util.Comparator.comparingInt(t -> pref.rank(t.name())));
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

    /** The following episodes, which is what the host's auto-enqueue plays next. */
    @Override
    public StreamInfoItemsCollector getRelatedItems() throws IOException, ExtractionException {
        final StreamInfoItemsCollector collector = new StreamInfoItemsCollector(getServiceId());
        if (episode != null) {
            // The stream page lists only its default season; the full tree is needed to cross seasons.
            final MediaPage full = Pages.fetchSeries(getService(), ref);
            collector.addAll(full.episodesAfter(episode).stream()
                    .map(e -> Pages.episodeItem(getServiceId(), ref, full, e)).toList());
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
        return List.of();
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
