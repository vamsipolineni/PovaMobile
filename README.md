# pova for Android

![pova banner](docs/screenshots/pova-0-banner.jpg)

A **Kotlin + Jetpack Compose** streaming app with live theming, Stremio-compatible add-ons and **Media3 ExoPlayer** playback.

It is made for Android phones and tablets (`com.pova.ui`).

## Screenshots

| Home | Film details | Live TV | TV guide |
| :---: | :---: | :---: | :---: |
| ![Home](docs/screenshots/pova-1-home.jpg) | ![Film details](docs/screenshots/pova-2-film.jpg) | ![Live TV](docs/screenshots/pova-3-live-tv.jpg) | ![TV guide](docs/screenshots/pova-4-guide.jpg) |

| Library | Themes | Player |
| :---: | :---: | :---: |
| ![Library](docs/screenshots/pova-5-library.jpg) | ![Themes](docs/screenshots/pova-6-themes.jpg) | ![Player](docs/screenshots/pova-7-player.jpg) |

## Features

- **Bring Your Own Addons:** Paste any `https://`, `stremio://`, or local `http://` `manifest.json` URL in **Settings → Sources** to load live catalogs, metadata, episodes, cast, and playable streams. Starts cleanly on a **No Sources Available** card with zero bundled content.
- **Six Looks:** **Midnight** (true black, what new users start with), **Artwork** (follows the poster on screen), **Aurora**, **Ember**, **Frost** and **Your colour**, with **liquid glass**, off at first, from clear to tinted. **Effects** goes light by itself on slower phones and when the phone gets hot (**Settings → Appearance**).
- **Customizable Home Layout:**
  - Non-sticky **`pova`** header + copper ribbon logo + profile avatar (profile pop-up)
  - Two heroes (**Top Deck**, **Full screen**) with pill or rounded buttons
  - **Continue Watching** with translucent curved-rectangle time-left badges, progress bars, and bottom-to-top **long-press preview popup**
  - Catalog rows with their own distinct **long-press preview popup** and **See All** grid
  - Film rows where the **middle one stands out**, or posters **side by side**, or each poster **framed in its colour**, with the **rating on the poster** and **sharp, medium or soft corners**, a **Daily Top 10**, what is **popular on each streaming service** in your country, your **MDBList lists**, and **Edit Home rows** to show, hide and move them
- **Multi-Profile Support:** Automatically shows **Who's watching?** on launch when 2+ profiles exist. Each has a letter, one of 24 drawn pictures, or an own photo that stays on the phone. Saved titles, lists, watched marks, Continue Watching and recent searches belong to one profile; add-ons and settings are for everybody.
- **Live TV:** add your own **M3U playlist** by link or as a file (**Settings → Sources → TV playlists**) with a **TV guide** (XMLTV), groups, search, favourites, **Events now**, recently watched channels, and changing channel in the player with a swipe. The app comes without any channels. Playlist links can hold a password, so they stay out of backups.
- **Playback & Persistence:** **Media3 ExoPlayer** with auto-landscape, resume progress saved to **Continue Watching**, **Coil** poster/backdrop caching, **Saved Library**, and live network/offline detection.
- **Series Flow:** **Next episode** card with a countdown, automatic start of the next aired episode, and **Skip intro** (exact when the addon gives times, otherwise an 85-second jump).
- **Choosing:** **Pick for me** suggests one title and says why; **Movie night** filters films by mood and time.
- **Details pages with tabs:** **Episodes**, **More like this** and **Details & cast**. Hold an episode for its menu, mark seasons as watched, and **hide spoilers**.
- **Library:** own lists, a calendar of coming episodes, and downloads that play inside pova. **Smart downloads** replace a watched episode with the next one over Wi-Fi.
- **Kids Profiles:** show only titles marked as made for children; a PIN leads out.
- **Actors:** tap someone in the cast to see what else they are in (complete with a TMDB token, otherwise from the add-ons' search).
- **With a TMDB token:** similar titles, all films of a series in order, where to watch in your country (information from JustWatch), and missing episode pictures.
- **Player:** subtitle timing in 0.1 s steps, two-point sync for subtitles that drift away, picture size remembered for each series, and preview pictures above the time bar when the add-on sends them (see below).
- **Accounts (optional):** profiles, saved titles, lists and progress are the same on all of somebody's phones. Needs a free Firebase project: see [docs/ACCOUNTS.md](docs/ACCOUNTS.md).
- **Trakt and SIMKL:** scrobbling, watched films and the watchlist. **AniList:** finished and saved anime. Each profile connects its own accounts.
- **Backups:** one file, with a **password** (AES-256-GCM) if you like; only then it can carry your API keys.
- **App font:** Inter, Rounded (Google Sans Flex with Roboto Flex), Google Sans Flex or that of the phone.
- **Languages:** English, हिन्दी and తెలుగు. The table is `app/src/main/assets/translations.tsv`; what it lacks stays English.
- **Outside the App:** **Continue Watching** widget, icon shortcuts, and alerts when a saved show has a new episode.
- **Your Year in pova:** hours, genres and favourites on a card to share.

## Download & Install

From the [Releases](../../releases) page, for Android 8.0+ (`minSdk 26`): `pova-android-….apk`. The app updates itself with this file.

## Build from Source

Needs **JDK 21** and **Android SDK 35** (`sdk.dir` in `local.properties`).

| Command | Result |
|---|---|
| `./gradlew assembleDebug` | `pova debug`, installs next to the real app |
| `./gradlew assemblePreview` | `pova preview`: release speed, debug key, also installs next to it |
| `./gradlew assembleRelease` | Release APK, signed when `keystore.properties` exists |
| `./gradlew verifyRoborazziDebug` | All tests, including screenshots |
| `./gradlew recordRoborazziDebug` | Accept changed screenshots |
| `./gradlew generateReleaseBaselineProfile` | Measure a new baseline profile (needs a device) |

`keystore.properties` holds `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. CI reads the same values
from the secrets `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Pushing a tag that matches
`versionName` publishes a release.

`trakt.properties` (optional, never committed) holds the `id` of a free app from
[app.trakt.tv/settings/apps/api](https://app.trakt.tv/settings/apps/api) (and its `secret`, which only older apps have).
A new app there lets only you and 16 invited people log in until Trakt gives it Production access.
Without it, each user can enter their own key in **Settings → Keep in sync → Trakt**.

`sync.properties` (optional, never committed) holds `simkl`, the Client ID of a free app from
[simkl.com/settings/developer](https://simkl.com/settings/developer) (type "TV, devices & command line"), and `anilist`, the ID of a free client from
[anilist.co/settings/developer](https://anilist.co/settings/developer) with the redirect address `https://anilist.co/api/v2/oauth/pin`.

`firebase.properties` (optional, never committed) turns accounts on: see [docs/ACCOUNTS.md](docs/ACCOUNTS.md).

### Preview pictures for add-on authors

pova reads a WebVTT file whose cues are picture addresses, optionally with `#xywh=x,y,w,h`. It looks for its address in
`thumbnails`, `previewThumbnails` or `storyboard`, on the stream or in its `behaviorHints`, and among the stream's
`subtitles` for a track with `kind` or `lang` set to `thumbnails`.

## Project layout

```
app/src/main/java/com/pova/ui
  model/        one ViewModel per feature, joined by PovaAppState
  data/         add-on protocol, storage, downloads; data/db is the Room database
  work/         background downloads and Home refresh
  player/       player engine, recovery, casting, player screen
  screens/      everything else on screen
  components/   shared parts; theme/ has colours, type, spacing and motion
benchmark/      startup and scrolling benchmarks, baseline profile
```

## Licence

MIT. The APK also bundles a GPL-3.0 decoder: see [NOTICE.md](NOTICE.md).
