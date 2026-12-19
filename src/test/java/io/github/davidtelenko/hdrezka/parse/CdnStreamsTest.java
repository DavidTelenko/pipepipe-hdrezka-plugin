package io.github.davidtelenko.hdrezka.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

import com.grack.nanojson.JsonParserException;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

public class CdnStreamsTest {
    private static final RezkaConfig CFG = RezkaConfig.defaults();
    private static final String LIST = "[360p]https://c.example/a.mp4:hls:manifest.m3u8 or https://c.example/a.mp4,"
            + "[720p]https://c.example/b.mp4:hls:manifest.m3u8 or https://c.example/b.mp4,"
            + "[1080p Ultra]https://c.example/c.mp4";

    /** Same scheme the site uses: base64, trash chunks injected, "#h" prefix, "//_//" separators. */
    public static String obfuscate(final String plain) {
        final String b64 = Base64.getEncoder().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
        final String junk = Base64.getEncoder().encodeToString("@#".getBytes(StandardCharsets.UTF_8));
        final String junk3 = Base64.getEncoder().encodeToString("$!^".getBytes(StandardCharsets.UTF_8));
        final StringBuilder sb = new StringBuilder("#h");
        for (int i = 0; i < b64.length(); i += 8) {
            sb.append(b64, i, Math.min(b64.length(), i + 8)).append("//_//").append(i % 16 == 0 ? junk : junk3);
        }
        return sb.toString();
    }

    @Test
    void decodeRemovesTrashAndSeparators() {
        assertEquals(LIST, CdnStreams.decode(obfuscate(LIST), CFG.get(RezkaConfig.CONST_TRASH)));
    }

    @Test
    void plainValuesPassThrough() {
        assertEquals("[360p]https://a/b.mp4", CdnStreams.decode("[360p]https://a/b.mp4", "@#!^$"));
    }

    @Test
    void parsesVariantsWithAlternatives() {
        final var v = CdnStreams.parseVariants(LIST);
        assertEquals(3, v.size());
        assertEquals(360, v.get(0).height());
        assertEquals(2, v.get(0).urls().size());
        assertEquals(1080, v.get(2).height());
        assertEquals("1080p Ultra", v.get(2).quality());
        assertEquals(2160, CdnStreams.height("4K"));
        assertEquals(1440, CdnStreams.height("2K"));
    }

    @Test
    void premiumTiersAreDroppedAndLabelsAreCleanText() {
        final String raw = "[360p]https://c/a.mp4,[<span class=\"pjs-prem-quality\">4K<img src=\"https://st/x.svg\"></span>]"
                + "https://c/z.mp4,[1080p]https://c/b.mp4";
        final var v = CdnStreams.parseVariants(raw);
        assertEquals(List.of("360p", "1080p"), v.stream().map(CdnStreams.Variant::quality).toList());
    }

    @Test
    void parsesFullAnswer() throws JsonParserException {
        final String json = "{\"success\":true,\"url\":\"" + obfuscate(LIST) + "\","
                + "\"subtitle\":\"[Русский]https://s.example/ru.vtt,[English]https://s.example/en.vtt\","
                + "\"subtitle_lns\":{\"off\":\"\",\"Русский\":\"ru\",\"English\":\"en\"}}";
        final CdnStreams s = CdnStreams.parse(json, CFG);
        assertEquals(3, s.variants.size());
        assertEquals(2, s.subtitles.size());
        assertEquals("ru", s.subtitles.get(0).code());
        assertEquals("https://s.example/en.vtt", s.subtitles.get(1).url());
    }

    @Test
    void subtitleFalseAndFailureAnswers() throws JsonParserException {
        final String json = "{\"success\":true,\"url\":\"" + obfuscate(LIST) + "\",\"subtitle\":false}";
        assertEquals(0, CdnStreams.parse(json, CFG).subtitles.size());
        assertNull(CdnStreams.parse("{\"success\":false,\"message\":\"nope\"}", CFG));
        assertNull(CdnStreams.parse("{\"success\":true,\"url\":false}", CFG));
        assertThrows(JsonParserException.class, () -> CdnStreams.parse("<html>", CFG));
    }
}
