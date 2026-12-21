package io.github.davidtelenko.hdrezka.extractor;

import io.github.davidtelenko.hdrezka.RezkaService;
import io.github.davidtelenko.hdrezka.parse.PagesParsingTest;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.downloader.CancellableCall;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** In-memory HDRezka: a downloader answering from fixtures plus a map-backed preference store. */
final class FakeSite extends Downloader implements PluginPreferences {
    static final String MIRROR = "https://m.example";

    final List<Request> requests = new ArrayList<>();
    final Map<String, String> prefs = new HashMap<>();
    Function<Request, Response> handler = r -> new Response(404, "nf", Map.of(), "", null, r.url());

    FakeSite() {
        prefs.put("base_url", MIRROR);
        prefs.put("config_url", "");
        prefs.put("max_quality", "720p");
        prefs.put("delivery", "auto");
        prefs.put("max_translators", "8");
        prefs.put("preferred_audio", "");
    }

    RezkaService install() {
        NewPipe.init(this);
        return new RezkaService(1, this);
    }

    static Response ok(final String url, final String body) {
        return new Response(200, "OK", Map.of(), body, null, url);
    }

    static String page(final String fixture) {
        try {
            return PagesParsingTest.resource(fixture);
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Form field of a recorded POST body. */
    static String field(final Request r, final String name) {
        final String body = new String(r.dataToSend(), StandardCharsets.UTF_8);
        for (final String pair : body.split("&")) {
            if (pair.startsWith(name + "=")) {
                return URLDecoder.decode(pair.substring(name.length() + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    @Override
    public Response execute(final Request request) throws IOException {
        requests.add(request);
        return handler.apply(request);
    }

    @Override
    public CancellableCall executeAsync(final Request request, final AsyncCallback callback) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getString(final String key) {
        return prefs.getOrDefault(key, "");
    }

    @Override
    public boolean getBoolean(final String key) {
        return false;
    }

    @Override
    public Set<String> getStringSet(final String key) {
        return Set.of();
    }

    @Override
    public void putString(final String key, final String value) {
        prefs.put(key, value);
    }

    @Override
    public void putBoolean(final String key, final boolean value) {
    }

    @Override
    public void putStringSet(final String key, final Set<String> value) {
    }

    @Override
    public void addChangeListener(final ChangeListener listener) {
    }
}
