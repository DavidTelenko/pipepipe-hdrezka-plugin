package io.github.davidtelenko.hdrezka.net;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.util.function.Supplier;

/** Per-service wiring: settings, remote-configurable {@link RezkaConfig}, mirrors and HTTP. */
public final class RezkaRuntime {
    static final long CONFIG_TTL_MS = 6 * 3_600_000L;
    private static final long CONFIG_TIMEOUT_MS = 3_000;
    private static final long PROBE_TIMEOUT_MS = 4_000;

    private final PluginPreferences prefs;
    private final Supplier<Downloader> downloader;
    private final RezkaHttp http;
    private RezkaConfig config = RezkaConfig.defaults();
    private long configLoadedAt = Long.MIN_VALUE;

    public RezkaRuntime(final PluginPreferences prefs, final Supplier<String> cookies) {
        this(prefs, cookies, NewPipe::getDownloader);
    }

    RezkaRuntime(final PluginPreferences prefs, final Supplier<String> cookies,
                 final Supplier<Downloader> downloader) {
        this.prefs = prefs;
        this.downloader = downloader;
        final MirrorResolver mirrors = new MirrorResolver(
                () -> prefs.getString("base_url"),
                () -> config().mirrors(),
                this::probe,
                System::currentTimeMillis);
        this.http = new RezkaHttp(downloader, this::config, cookies, mirrors);
    }

    public RezkaHttp http() {
        return http;
    }

    public String setting(final String key) {
        final String v = prefs.getString(key);
        return v == null ? "" : v;
    }

    /** Bundled defaults, overlaid with the remote payload (refreshed every few hours). */
    public synchronized RezkaConfig config() {
        final long now = System.currentTimeMillis();
        if (now - configLoadedAt < CONFIG_TTL_MS) {
            return config;
        }
        configLoadedAt = now;
        final String url = setting("config_url").trim();
        if (url.startsWith("https://")) {
            final String json = Timeouts.callOrNull(
                    () -> downloader.get().get(url).responseBody(), CONFIG_TIMEOUT_MS);
            if (json != null) {
                config = RezkaConfig.defaults().overlay(json);
            }
        }
        return config;
    }

    private boolean probe(final String mirror) {
        final Boolean ok = Timeouts.callOrNull(() -> {
            final var r = downloader.get().get(mirror + "/");
            final int code = r.responseCode();
            return code > 0 && code < 500
                    && (code != 403 || Challenge.isChallenge(config(), r.responseBody()));
        }, PROBE_TIMEOUT_MS);
        return Boolean.TRUE.equals(ok);
    }
}
