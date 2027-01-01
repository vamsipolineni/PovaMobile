# Third-party notices

pova's own source is MIT licensed (see LICENSE).

The APK bundles `org.jellyfin.media3:media3-ffmpeg-decoder`, which is licensed under **GPL-3.0**. An APK that
contains it must be distributed under GPL-3.0 terms, including access to the matching source code. To ship an
MIT-only APK, remove that one dependency from `app/build.gradle.kts`: playback still works, and the phone's own
decoders handle audio. Full text: [GPL-3.0.txt](app/src/main/assets/licenses/GPL-3.0.txt).

The fonts are licensed under the **SIL Open Font License 1.1**:

- Inter — [SIL Open Font License](app/src/main/assets/licenses/Inter-OFL.txt)
- Google Sans Flex — [SIL Open Font License](app/src/main/assets/licenses/GoogleSansFlex-OFL.txt)
- Roboto Flex — [SIL Open Font License](app/src/main/assets/licenses/RobotoFlex-OFL.txt)

pova ships smaller copies of the last two: Latin letters only, with weights from 400 to 800 and, for Google Sans Flex, its roundness.

These texts are also inside the APK, under `assets/licenses`, and in the app under **Settings → Licences**.

OkHttp and Guava contain data from the [Public Suffix List](https://publicsuffix.org/list/public_suffix_list.dat), under the **Mozilla Public
License 2.0**. pova does not change it. Full text: [MPL-2.0.txt](app/src/main/assets/licenses/MPL-2.0.txt).

Other libraries (AndroidX, Media3, Room, WorkManager, Paging, OkHttp, Okio, Coil, Guava, Accompanist, Poko, Kotlin, MaterialKolor) are used under their
own licences: [Apache-2.0](app/src/main/assets/licenses/Apache-2.0.txt), and MIT for [MaterialKolor](app/src/main/assets/licenses/MaterialKolor-MIT.txt) and
[Colormath](app/src/main/assets/licenses/Colormath-MIT.txt). Casting uses Google Play services, under the Android SDK licence.

The photos of the login page, "Pick for me" and "Movie night" are from Wikimedia Commons, where their makers gave up all rights (**CC0 1.0**).
pova cuts and darkens them:

- [Kino Atlas Interier J](https://commons.wikimedia.org/wiki/File:Kino_Atlas_Interier_J.jpg) and [Kino Atlas Interier K](https://commons.wikimedia.org/wiki/File:Kino_Atlas_Interier_K.jpg), by Mojmir Churavy
- [Bell & Howell film projector](https://commons.wikimedia.org/wiki/File:Bell_%26_Howell_film_projector_Recreation_Hall_The_Retreat_Hospital_Aug25_02.jpg), by Malcolmxl5

The profile pictures and the drawings in Settings use [Fluent Emoji](https://github.com/microsoft/fluentui-emoji) by Microsoft, under the **MIT** licence:
[FluentEmoji-MIT.txt](app/src/main/assets/licenses/FluentEmoji-MIT.txt).

Film facts come from TMDB. pova uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.
Where to watch comes from JustWatch.
Openings to skip come from TheIntroDB and AniSkip, and the numbers of anime from arm.haglund.dev. Subtitles come from OpenSubtitles.
pova can connect to Trakt, SIMKL and AniList. It is not made, endorsed or approved by any of them.

OMDb supplies optional fallback ratings, awards and age ratings. The OpenSubtitles and OMDb vector icons are local redrawings based on the marks from [OpenSubtitles](https://www.opensubtitles.org/favicon.ico) and [OMDb](https://www.omdbapi.com/favicon.ico). Service marks belong to their respective owners.
