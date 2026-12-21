package io.github.davidtelenko.hdrezka.net;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** All network access. Item URLs are canonical; the live mirror is substituted here. */
public final class RezkaHttp {
    private static final int ATTEMPTS = 2;

    private final Supplier<Downloader> downloader;
    private final Supplier<RezkaConfig> config;
    private final Supplier<String> cookies;
    private final MirrorResolver mirrors;

    public RezkaHttp(final Supplier<Downloader> downloader, final Supplier<RezkaConfig> config,
                     final Supplier<String> cookies, final MirrorResolver mirrors) {
        this.downloader = downloader;
        this.config = config;
        this.cookies = cookies;
        this.mirrors = mirrors;
    }

    public String mirror() {
        return mirrors.current();
    }

    /** Headers that make the CDN accept a stream request (also attached to every stream). */
    public Map<String, String> streamHeaders() {
        final Map<String, String> h = new LinkedHashMap<>();
        h.put("Referer", mirrors.current() + "/");
        h.put("User-Agent", config.get().get(RezkaConfig.CONST_USER_AGENT));
        return h;
    }

    public String get(final String path) throws IOException, ExtractionException {
        return send(path, null, null);
    }

    public String getAjax(final String path, final String refererPath) throws IOException, ExtractionException {
        return send(path, null, refererPath);
    }

    public String postForm(final String path, final Map<String, String> form, final String refererPath)
            throws IOException, ExtractionException {
        final StringBuilder body = new StringBuilder();
        for (final Map.Entry<String, String> e : form.entrySet()) {
            if (body.length() > 0) {
                body.append('&');
            }
            body.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)).append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        return send(path, body.toString().getBytes(StandardCharsets.UTF_8), refererPath);
    }

    private String send(final String path, final byte[] body, final String refererPath)
            throws IOException, ExtractionException {
        IOException last = null;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            final String mirror = mirrors.current();
            final String url = path.startsWith("http") ? path : mirror + path;
            try {
                final Response r = body == null
                        ? downloader.get().get(url, headers(mirror, refererPath, false))
                        : downloader.get().post(url, headers(mirror, refererPath, true), body);
                final String text = r.responseBody();
                if (Challenge.isChallenge(config.get(), text)) {
                    throw new ReCaptchaException("HDRezka asks to pass an anti-bot check", mirror + "/");
                }
                if (r.responseCode() >= 500) {
                    mirrors.reportFailure(mirror);
                    last = new IOException("HTTP " + r.responseCode() + " from " + mirror);
                    continue;
                }
                if (r.responseCode() == 403) {
                    mirrors.reportFailure(mirror);
                    last = new IOException("HTTP 403 from " + mirror);
                    continue;
                }
                return text;
            } catch (final IOException e) {
                mirrors.reportFailure(mirror);
                last = e;
            }
        }
        throw last;
    }

    private Map<String, List<String>> headers(final String mirror, final String refererPath, final boolean formBody) {
        final Map<String, List<String>> h = new LinkedHashMap<>();
        h.put("User-Agent", List.of(config.get().get(RezkaConfig.CONST_USER_AGENT)));
        h.put("Accept-Language", List.of("ru,en;q=0.8"));
        h.put("Referer", List.of(mirror + (refererPath == null ? "/" : refererPath)));
        final String cookie = cookies.get();
        if (cookie != null && !cookie.isBlank()) {
            h.put("Cookie", List.of(cookie));
        }
        if (refererPath != null) {
            h.put("X-Requested-With", List.of("XMLHttpRequest"));
            if (formBody) {
                h.put("Content-Type", new ArrayList<>(List.of("application/x-www-form-urlencoded; charset=UTF-8")));
            }
        }
        return h;
    }
}
