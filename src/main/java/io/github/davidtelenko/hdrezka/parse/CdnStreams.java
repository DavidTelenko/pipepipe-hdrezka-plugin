package io.github.davidtelenko.hdrezka.parse;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Decodes the {@code get_cdn_series} AJAX answer: obfuscated stream list plus subtitles. */
public final class CdnStreams {
    private static final Pattern QUALITY_ENTRY =
            Pattern.compile("\\[([^\\]]+)\\](https?://.+?)(?=,\\[|$)");

    /** One quality with its alternative URLs (typically an HLS manifest and a progressive MP4). */
    public record Variant(String quality, int height, List<String> urls) {
    }

    public record Subtitle(String language, String code, String url) {
    }

    public final List<Variant> variants;
    public final List<Subtitle> subtitles;

    private CdnStreams(final List<Variant> variants, final List<Subtitle> subtitles) {
        this.variants = variants;
        this.subtitles = subtitles;
    }

    /** @return the parsed answer, or {@code null} when the server reports failure. */
    public static CdnStreams parse(final String json, final RezkaConfig cfg) throws JsonParserException {
        final JsonObject o = JsonParser.object().from(json);
        if (!o.getBoolean("success", false) || !(o.get("url") instanceof String url) || url.isEmpty()) {
            return null;
        }
        final Map<String, String> codes = new LinkedHashMap<>();
        if (o.get("subtitle_lns") instanceof JsonObject lns) {
            for (final String key : lns.keySet()) {
                codes.put(key, lns.getString(key));
            }
        }
        return new CdnStreams(parseVariants(decode(url, cfg.get(RezkaConfig.CONST_TRASH))),
                parseSubtitles(o.get("subtitle") instanceof String s ? s : "", codes));
    }

    /**
     * Reverses the obfuscation: strips the {@code #h} marker and {@code //_//} separators, removes
     * the base64 of every 2..3 length combination of trash characters, then base64-decodes.
     */
    public static String decode(final String data, final String trashChars) {
        if (!data.startsWith("#h")) {
            return data;
        }
        String s = data.substring(2).replace("//_//", "");
        final List<String> trash = new ArrayList<>();
        collect(trashChars, "", 2, trash);
        collect(trashChars, "", 3, trash);
        for (final String t : trash) {
            s = s.replace(Base64.getEncoder().encodeToString(t.getBytes(StandardCharsets.UTF_8)), "");
        }
        final String padded = s + "=".repeat((4 - s.length() % 4) % 4);
        return new String(Base64.getDecoder().decode(padded), StandardCharsets.UTF_8);
    }

    private static void collect(final String chars, final String prefix, final int len, final List<String> out) {
        if (prefix.length() == len) {
            out.add(prefix);
            return;
        }
        for (final char c : chars.toCharArray()) {
            collect(chars, prefix + c, len, out);
        }
    }

    static List<Variant> parseVariants(final String list) {
        final List<Variant> variants = new ArrayList<>();
        final Matcher m = QUALITY_ENTRY.matcher(list);
        while (m.find()) {
            if (m.group(1).contains("prem-quality")) {
                continue; // premium tier (4K / 2K / Ultra): needs an account, out of scope for v0.1
            }
            final String label = org.jsoup.Jsoup.parse(m.group(1)).text().trim();
            final List<String> urls = new ArrayList<>();
            for (final String u : m.group(2).split("\\s+or\\s+")) {
                if (u.startsWith("http")) {
                    urls.add(u.trim());
                }
            }
            if (!urls.isEmpty()) {
                variants.add(new Variant(label, height(label), urls));
            }
        }
        return variants;
    }

    static int height(final String quality) {
        final String q = quality.toLowerCase(java.util.Locale.ROOT).trim();
        if (q.startsWith("4k")) {
            return 2160;
        }
        if (q.startsWith("2k")) {
            return 1440;
        }
        final Matcher m = Pattern.compile("^(\\d+)").matcher(q);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    static List<Subtitle> parseSubtitles(final String raw, final Map<String, String> codes) {
        final List<Subtitle> list = new ArrayList<>();
        final Matcher m = Pattern.compile("\\[([^\\]]+)\\](https?://[^,\\s]+)").matcher(raw);
        while (m.find()) {
            final String lang = m.group(1);
            list.add(new Subtitle(lang, codes.getOrDefault(lang, "und"), m.group(2)));
        }
        return list;
    }
}
