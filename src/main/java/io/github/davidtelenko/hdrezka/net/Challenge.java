package io.github.davidtelenko.hdrezka.net;

import io.github.davidtelenko.hdrezka.config.RezkaConfig;

/** Detects JS / proof-of-work anti-bot interstitials (Anubis, Cloudflare, DDoS-Guard). */
public final class Challenge {
    private Challenge() {
    }

    public static boolean isChallenge(final RezkaConfig config, final String body) {
        if (body == null) {
            return false;
        }
        for (final String marker : config.get(RezkaConfig.CONST_CHALLENGE_MARKERS).split("\\|")) {
            if (!marker.isEmpty() && body.contains(marker)) {
                return true;
            }
        }
        return false;
    }
}
