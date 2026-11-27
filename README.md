# MrMovixPro

An original, ad-free Android movie and video player built with Kotlin, Jetpack Compose and Media3 (ExoPlayer).
It plays content **from sources you control**: your own Jellyfin or Plex server, your own JSON catalog or M3U
playlist, public-domain / Creative Commons collections, with optional TMDB metadata.

There are no ads, no ad SDKs, no analytics and no built-in third-party streaming backend.

## Features

| Area | What you get |
|---|---|
| Home | Hero banner, Continue watching, Categories, Favorites, Recently added, Top rated, per-genre rows |
| Search | Full-text search over title, overview, genre and cast, plus type filters (Movies / Episodes / Series / Shorts / Live) |
| Categories | Genre grid pages built from whatever your sources provide |
| Details | Backdrop, poster, rating badge, runtime, score, genres, cast, license, "More like this", favorite toggle |
| Player | Full-screen landscape Media3 player for HLS, DASH and progressive files. **Quality picker** (Auto + each rendition), **source picker** (e.g. HLS vs original file), playback speed, subtitles / audio tracks, resume position |
| Downloads | Media3 `DownloadManager` + foreground `DownloadService`. **Pick the quality before downloading** (every HLS/DASH rendition is listed). Pause, resume, delete, offline playback, notification progress |
| Shorts | Vertical swipe feed for items with `"type": "short"` |
| Favorites & history | Saved on device; history drives Continue watching |
| Kids mode | PIN-locked. Shows only titles rated at or below the chosen age (Under 7 / 7+ / 12+ / 13+). **Unrated titles are hidden.** Sources and settings are locked. Kid-friendly light theme |
| Adult mode | Off by default. Needs an 18+ confirmation and the PIN. Shows 18+ titles (NC-17, X, A, R18, "18", TMDB adult flag...) |
| Open in another app | Hands the stream to any installed player or casting app (VLC, a DLNA/Chromecast caster, etc.) |
| Logins | Jellyfin username/password login (only the access token is stored), Plex token, optional bearer token for JSON catalogs |

### How Kids and Adult filtering works

Every title's rating string is normalised to a minimum age (`ContentRating.minAge`), covering MPA (G, PG, PG-13, R, NC-17),
US TV (TV-Y ... TV-MA), BBFC (U, 12A, 15, 18), CBFC (U, U/A, A), FSK, ACB (M, MA15+) and plain numbers like "16+".
One rule set (`ViewingMode.allows`) is applied to **every** list in the app: home, search, categories, details,
player, shorts, favorites, history / continue watching and downloads. The player refuses blocked titles too,
so history entries or old downloads can't be used to get around the filter.

| Mode | Shows | Hides |
|---|---|---|
| Kids (limit N) | Rated titles with min age ≤ N | Anything above N, **all unrated titles**, all 18+ |
| Standard | Everything below 18, unrated (unless "Hide unrated" is on) | 18+ |
| Adult on | Everything | Nothing |

PIN rules: turning Kids mode **on** needs a PIN to exist; turning it **off**, enabling Adult content, changing the kids
age limit and changing the PIN all need the PIN. Five wrong tries lock PIN entry for 60 seconds. The PIN is stored
as a salted SHA-256 hash. Adult content can never be active while Kids mode is on. Backups are disabled, but
anyone who can clear the app's data from Android settings can reset it, so pair Kids mode with Android's own
parental controls (Family Link / screen pinning) on a child's device.

## Adding content sources

Open **Profile › Content sources & TMDB › Add source**. Only add content you own or have the rights to stream.

### JSON catalog

Host a file anywhere (your web server, a GitHub raw URL, a NAS) in the same shape as
`app/src/main/assets/sample_catalog.json`:

```json
{
  "name": "My catalog",
  "items": [
    {
      "id": "my-film-1",
      "title": "My Film",
      "overview": "Short description",
      "posterUrl": "https://example.com/poster.jpg",
      "backdropUrl": "https://example.com/backdrop.jpg",
      "year": 2021,
      "genres": ["Drama"],
      "rating": "PG-13",
      "durationMinutes": 95,
      "type": "movie",
      "cast": ["Actor One"],
      "license": "Owned by me",
      "streams": [
        { "url": "https://example.com/film/master.m3u8", "label": "Adaptive (HLS)" },
        { "url": "https://example.com/film/film-1080p.mp4", "label": "1080p file" }
      ]
    }
  ]
}
```

`type` is one of `movie`, `series`, `episode`, `short`, `live`. A bare JSON array of items also works.
List an HLS (`.m3u8`) or DASH (`.mpd`) stream to get the quality picker during playback and the full quality list
before download. Set `"adult": true` to force a title into the 18+ bucket.

### M3U playlist

```
#EXTM3U
#EXTINF:5400 tvg-id="film1" tvg-logo="https://example.com/p.jpg" group-title="Drama;Classic" rating="PG" year="1950" type="movie",My Classic Film
https://example.com/film1.mp4
```

Supported attributes: `tvg-id`, `tvg-logo`, `group-title` (genres, split on `;` or `|`), `rating` / `tvg-rating` /
`content-rating` / `age`, `year`, `type`, `description`, `backdrop`. Entries without a rating are **Unrated**
(hidden in Kids mode) unless you set the source's "Default rating" when adding it.

### Jellyfin

Server URL (e.g. `http://192.168.1.10:8096`) plus username and password, or an API key plus your user id.
Uses Jellyfin's `OfficialRating` for filtering and its HLS transcoding endpoint for adaptive playback.

### Plex

Server URL (e.g. `http://192.168.1.10:32400`) plus your `X-Plex-Token`. Movie and TV libraries are imported
(episodes for TV), using Plex's `contentRating`. Offers an adaptive HLS stream and the original file.

### TMDB (metadata only)

Paste a TMDB v3 API key or v4 read token. Titles missing a poster, overview or rating are matched on TMDB and get
artwork, overview, score, the US certification and TMDB's adult flag. A rating supplied by your source is never
replaced, so TMDB can only fill gaps. TMDB is never used as a stream source.

## Sample catalog

The bundled "Open Movies (sample)" source makes the app work out of the box and demonstrates the filters:

| Title | License | Rating used | Kids (12) | Standard | Adult on |
|---|---|---|---|---|---|
| Big Buck Bunny | CC BY 3.0, Blender Foundation | G | ✓ | ✓ | ✓ |
| Elephants Dream | CC BY 2.5 | PG | ✓ | ✓ | ✓ |
| Sintel | CC BY 3.0 | PG-13 | ✗ | ✓ | ✓ |
| Tears of Steel | CC BY 3.0 | PG-13 | ✗ | ✓ | ✓ |
| Plan 9 from Outer Space | Public domain | PG | ✓ | ✓ | ✓ |
| Night of the Living Dead | Public domain | 18 | ✗ | ✗ | ✓ |
| Android Screens clips (shorts) | Media3 test media | G | ✓ | ✓ | ✓ |
| Bip-Bop test pattern (short) | Apple HLS example | Unrated | ✗ | ✓ | ✓ |

Ratings on the sample titles are illustrative (open movies don't carry official certificates). Night of the Living
Dead is tagged 18 to demonstrate the Adult filter. Tears of Steel and Big Buck Bunny include multi-bitrate DASH
streams so the quality pickers have something to show. You can disable or delete the sample source at any time.

## Building

Requirements: Android Studio (Ladybug or newer) or JDK 17 + Android SDK 35.

```
./gradlew testDebugUnitTest   # rating/filter/M3U/sample-catalog unit tests
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

`.github/workflows/android.yml` runs the unit tests and builds the debug APK on every push to `main`. The newest APK
is always at **Releases › Latest debug build**
(`https://github.com/letsdeepchat/MrMovixPro/releases/download/latest/MrMovixPro-debug.apk`), and pushing a `v*` tag
also attaches the APK to a versioned release.

Installing: open that link on the phone, allow "Install unknown apps" for your browser when Android asks, and install.
It's a debug build signed with a debug key, so uninstall it before installing a future release-signed build.

## Project layout

```
app/src/main/java/com/mrmovix/pro/
  data/model/      CatalogItem, StreamSource, SourceConfig, ContentRating, ViewingMode (the filter)
  data/source/     ContentSource + Sample, JSON, M3U, Jellyfin, Plex sources, TMDB enricher
  data/repo/       SettingsRepository (modes + PIN), CatalogRepository, LibraryRepository
  download/        MediaDeps (cache, DownloadManager), DownloadRepository (quality prep), MrDownloadService
  player/          PlayerActivity (quality / source / speed pickers, resume)
  ui/              MainViewModel (all filtered flows), theme, components, screens
```

To add a new kind of source, implement `ContentSource.load()` returning `CatalogItem`s, add a `SourceType`, and wire
it in `CatalogRepository.sourceFor`.

## Not included

* No ads, trackers or analytics of any kind.
* No built-in third-party streaming backend: the app only plays what your configured sources provide.
* Native Chromecast / DLNA casting isn't built in; "Open in another app" hands the stream to a casting app instead.
