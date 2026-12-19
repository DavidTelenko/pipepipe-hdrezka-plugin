package io.github.davidtelenko.hdrezka.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class RezkaConfigTest {
    private final RezkaConfig base = RezkaConfig.defaults();

    @Test
    void overlayReplacesKnownKeysAndMirrors() {
        final RezkaConfig c = base.overlay("{\"mirrors\":[\"https://a.example\",\"junk\"],"
                + "\"values\":{\"sel.card\":\".card\",\"ep.cdn\":\"/x/\",\"unknown\":\"1\"}}");
        assertEquals(".card", c.get(RezkaConfig.SEL_CARD));
        assertEquals("/x/", c.get(RezkaConfig.EP_CDN));
        assertEquals(java.util.List.of("https://a.example"), c.mirrors());
        assertEquals(base.get(RezkaConfig.SEL_TITLE), c.get(RezkaConfig.SEL_TITLE));
    }

    @Test
    void badPayloadsNeverWorsenTheDefaults() {
        assertSame(base, base.overlay("not json"));
        assertSame(base, base.overlay(""));
        final RezkaConfig c = base.overlay("{\"mirrors\":\"x\",\"values\":{\"sel.card\":\"div[[[\","
                + "\"sel.title\":5,\"const.trash\":\"\"}}");
        assertEquals(base.get(RezkaConfig.SEL_CARD), c.get(RezkaConfig.SEL_CARD));
        assertEquals(base.get(RezkaConfig.SEL_TITLE), c.get(RezkaConfig.SEL_TITLE));
        assertEquals(base.get(RezkaConfig.CONST_TRASH), c.get(RezkaConfig.CONST_TRASH));
        assertEquals(base.mirrors(), c.mirrors());
    }

    @Test
    void bundledSelectorsAreValid() {
        for (final String key : new String[] {RezkaConfig.SEL_CARD, RezkaConfig.SEL_NEXT_PAGE,
            RezkaConfig.SEL_TITLE, RezkaConfig.SEL_EPISODES, RezkaConfig.SEL_PERSON_LINK}) {
            assertEquals(true, RezkaConfig.isValidSelector(base.get(key)), key);
        }
    }
}
