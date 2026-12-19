# PipePipe HDRezka Plugin — Architecture & Design Spec

**Target Platform:** PipePipe v5.6.0+ (`.ppp` plugin format)  
**Target Source:** HDRezka (`rezka.ag` and mirrors)  
**Scope:** v0.1 MVP (Anonymous Playback, Multi-Audio Translations, Subtitles, Virtual Channels)

---

## 1. Overview & Runtime Constraints

The plugin integrates HDRezka into PipePipe by implementing a standalone `StreamingService` based on `InfinityLoop1308/PipePipePluginTemplate`, declared via `src/main/resources/plugin.json` and packaged as a `.ppp` file.

### PipePipe Runtime Environment
PipePipe exposes only a minimal set of libraries at runtime:
- `PipePipeExtractor`
- `nanojson`
- `jsoup`
- `commons-lang3`
- `spotbugs-annotations`

No external scraping frameworks, headless browsers, or heavy HTTP clients may be bundled. All HTML parsing, JSON handling, and de-obfuscation must be implemented in pure Java/Kotlin against these primitives and PipePipe's built-in HTTP downloader.

### Built-in Platform Features Leveraged
- `plugin.json` `settings`: User-configurable mirror URL override and preferences.
- `plugin.json` `login` WebView flow: Used strictly as a fallback to let users pass Cloudflare / DDoS-Guard / Anubis JS challenges and persist session cookies (e.g., `cf_clearance`).
- **Local PipePipe Database:** Watch history, playback progress saving, local bookmarks, watch-later lists, and channel subscriptions work out of the box *provided* the plugin emits deterministic, mirror-independent canonical IDs and URLs.

---

## 2. Data & Navigation Model

HDRezka's hierarchy (*Franchise → Series → Season → Episode → Translation/Voiceover → Quality → Subtitles*) is mapped onto PipePipe's YouTube-like extractor model as follows:

| HDRezka Entity | PipePipe Extractor | Mapping Strategy |
| :--- | :--- | :--- |
| **Movie / Episode** | `StreamExtractor` | Single playable item. Translations/voiceovers are mapped as separate `AudioStream` tracks (subject to cut/length alignment checks). |
| **TV Series Season** | `PlaylistExtractor` | Each season is exposed as its own standalone playlist. Search returns both matching playlists (seasons) and individual episodes where relevant. |
| **Director / Studio** | `ChannelExtractor` | Each director and studio/publisher maps to a virtual channel. For multi-credit items, a deterministic primary-channel selection rule picks the single uploader shown on PipePipe cards. |
| **Subtitles** | `SubtitlesStream` | `.vtt`/`.srt` tracks are parsed and attached out of the box in v0.1. |

### Canonical Identifiers (Mirror-Independent)
To prevent PipePipe's local watch history, playback progress, bookmarks, and channel subscriptions from breaking when a mirror rotates:
- Every stream, season playlist, and virtual channel uses a **canonical internal ID / permalink** decoupled from whichever active mirror domain is currently serving the content.
- The active mirror host is resolved at request time inside the networking layer, never baked into persisted item identifiers.

---

## 3. Mirrors, Anti-Bot & Playback Strategy

### Mirror Resolution & Anti-Bot Survival
1. **Thin Discovery Layer:** A lightweight discovery script (run at build time and/or as a cached client-side check with short timeouts) maintains an up-to-date list of working mirrors.
2. **Hardcoded Fallbacks:** Known fallback domains bundled in the plugin if discovery fails or times out.
3. **Manual Override (`plugin.json`):** A user-editable mirror URL setting takes precedence when configured.
4. **WebView Challenge Fallback:** PipePipe's built-in `login` WebView is invoked only when a mirror returns a JS/anti-bot challenge, allowing the user to clear it manually and persist `cf_clearance` cookies.

### Anonymous-First Auth Boundary
- **v0.1 Scope:** Anonymous playback only. No user credentials (`dle_user_id` / `dle_password`), login management, or account-specific bookmarks are handled.
- **Future Extensibility:** Premium tiers (`1080p Ultra` / `4K`) remain out of scope unless HDRezka developers collaborate on an official API/auth mechanism.

### Headers & Stream Selection
- **Emulated Per-Item Headers:** `Referer` and `User-Agent` values are matched per movie/series/session to what actually works for that specific item and CDN.
- **Quality-to-Speed Selection:** Instead of blindly selecting the highest resolution or hardcoding HLS vs. MP4, the resolver evaluates available streams and prioritizes the **best quality-to-speed / throughput ratio** for reliable mobile playback without buffering or 403/timeout failures.
- **Audio Track Alignment:** Because different dubbing studios can introduce distinct intro bumpers or slightly different cuts, translation-to-`AudioStream` mapping should verify/prefer compatible duration alignment where metadata allows.

---

## 4. Maintainability & Hot-Swappable Config

Because HDRezka has no official public API, HTML class names, AJAX endpoints, and player de-obfuscation parameters can change without notice.

- **Isolated Selector & Endpoint Unit:** All CSS selectors, URL patterns, AJAX endpoints, and stream-parsing constants live in a single decoupled configuration module—never scattered across extractor classes.
- **Remote Config Without Version Bumps:**
  - The plugin fetches a lightweight remote JSON/config payload (with a short timeout) that overrides selectors, endpoints, and discovery defaults without requiring a new `.ppp` release.
  - Bundled default constants remain compiled in as an immediate fallback if the remote config is unreachable or malformed.

---

## 5. v0.1 MVP Scope Summary

**Included in v0.1:**
- `SearchExtractor` (returns playlists/seasons and episodes where relevant)
- `PlaylistExtractor` (seasons as standalone playlists)
- `ChannelExtractor` (directors and studios/publishers as virtual channels)
- `StreamExtractor` (movies & episodes, multi-audio translations, subtitles, per-item headers, quality/speed selection)
- Mirror discovery + fallback + manual `plugin.json` override + WebView challenge fallback
- Isolated, hot-swappable selector/endpoint config layer
- Canonical IDs for seamless local bookmarks, watch-later, progress saving, and subscriptions

**Deferred / Out of Scope for v0.1:**
- Full HDRezka user authentication & premium quality tiers (`1080p Ultra` / `4K`)
- Comments, server-side account bookmarks, or Kiosk/home feeds beyond core search/browse needs

---

## 6. Recommended Next Steps

1. **Scaffold the Plugin Repo:** Initialize from `PipePipePluginTemplate`, define `plugin.json` (metadata, mirror override setting, fallback WebView config), and stub out `StreamingService` + canonical ID helpers.
2. **Build the Config & Mirror Layer:** Implement the isolated selector/endpoint config schema, remote loader with timeout + bundled fallback, and mirror discovery script.
3. **Implement the Stream Pipeline:** Build the de-obfuscation utility, translation-to-`AudioStream` mapper, subtitle parser, per-item header attachment, and quality-to-speed scorer.
