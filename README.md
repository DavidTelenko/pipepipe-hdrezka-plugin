# HDRezka plugin for PipePipe

A [PipePipe](https://github.com/InfinityLoop1308/PipePipe) service plugin (`.ppp`, plugin API 1.3) for
HDRezka. Design: [docs/spec.md](docs/spec.md). **v0.1: anonymous playback only.**

| HDRezka | PipePipe | Notes |
| --- | --- | --- |
| Movie / episode | stream | Each voice-over is a set of muxed MP4/HLS streams, tagged with the voice-over name (audio track). Subtitles (VTT/SRT) attached. |
| Series | playlist (`#list`) | Search returns series as playlists of all episodes; a season is `#s=N`. |
| Director | channel | `/person/...` pages, filmography as video list. |
| Comments | comments | Site comments, paged (flat; replies are not nested). Selectors live in the remote config. |
| Search | search | Movies as streams, series as playlists, paged. |

Item URLs always use the canonical host `https://rezka.ag` plus the site path (and `#s=2&e=5` for
episodes), so history, bookmarks and subscriptions survive mirror rotation. The live mirror is
chosen per request: manual override → remote-config list → bundled list (first one that answers,
re-checked every 10 minutes, rotated on failure).

## Settings

Mirror override, preferred maximum quality (streams within the cap first, highest first; the rest
after, lowest first), delivery (`auto` = MP4 else HLS / `mp4` / `hls`), number of voice-overs loaded
(one request each), preferred audio track (part of a voice-over name, listed first) and the remote config URL.

## Anti-bot

HDRezka currently serves an Anubis proof-of-work page on content pages. The plugin never solves it.
When detected, PipePipe's challenge screen opens the site in a WebView; once it passes, the
`techaro.lol-anubis-auth` cookie is stored by the host and sent with every request. (Account
settings → *HDRezka* → log in is the same flow, done by hand.)

## Remote config

Selectors, endpoints and constants live only in
[`RezkaConfig`](src/main/java/io/github/davidtelenko/hdrezka/config/RezkaConfig.java). The plugin
overlays [`config/remote-config.json`](config/remote-config.json) from this repo (3 s timeout,
cached 6 h, bad keys ignored). To hot-fix a selector, add it under `"values"` and push to `main`.
`scripts/discover-mirrors.sh` refreshes the mirror list.

## Build

```
export ANDROID_HOME=~/Android/Sdk          # build-tools;37.0.0 + platforms;android-36
./gradlew test                             # 39 offline tests
./gradlew :tools:genKey                    # once; keep signing.key secret and backed up
./gradlew :tools:index                     # build/repo/hdrezka-1.ppp + index.json
scripts/release.sh                         # publish a GitHub release
```

## Try it in PipePipe

1. PipePipe ≥ 5.6.0 → plugin settings (menu names may differ) → add repository
   `https://github.com/DavidTelenko/pipepipe-hdrezka-plugin/releases/latest/download/index.json`,
   install **HDRezka**, accept the trust prompt.
2. Pick the HDRezka service, search for e.g. “matrix”.
3. If you get a challenge screen, let it finish in the WebView and go back.
4. Open a movie: the quality menu lists streams, the audio-track/quality entries are labelled by voice-over.

Known limits (v0.1): no auth / premium qualities, no comments or home feed, no studio channels,
voice-overs are muxed (no separate audio tracks, so no duration-alignment check), CSS selectors for
content pages were written from knowledge of the site's markup and could only be verified for
search results (content pages are behind the anti-bot check) – expect to fix selectors via the
remote config after first real use.

GPL-3.0, see `LICENSE`.
