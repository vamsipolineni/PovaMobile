# Third-party notices

pova's own source is MIT licensed (see LICENSE).

The APK bundles `org.jellyfin.media3:media3-ffmpeg-decoder`, which is licensed under **GPL-3.0**. An APK that
contains it must be distributed under GPL-3.0 terms, including access to the matching source code. To ship an
MIT-only APK, remove that one dependency from `app/build.gradle.kts`: playback still works, and the phone's own
decoders handle audio. Full text: [GPL-3.0.txt](app/src/main/assets/licenses/GPL-3.0.txt).

The fonts are licensed under the **SIL Open Font License 1.1**:

- Fraunces: [Fraunces-OFL.txt](app/src/main/assets/licenses/Fraunces-OFL.txt)
- Plus Jakarta Sans: [PlusJakartaSans-OFL.txt](app/src/main/assets/licenses/PlusJakartaSans-OFL.txt)

These texts are also inside the APK, under `assets/licenses`, and in the app under **Settings → Licences**.

Other libraries (AndroidX, Media3, Room, WorkManager, Paging, OkHttp, Coil, MaterialKolor) are used under their
own licences: [Apache-2.0](app/src/main/assets/licenses/Apache-2.0.txt), and MIT for [MaterialKolor](app/src/main/assets/licenses/MaterialKolor-MIT.txt) and
[Colormath](app/src/main/assets/licenses/Colormath-MIT.txt). Casting uses Google Play services, under the Android SDK licence.

Film facts come from TMDB. pova uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.
Where to watch comes from JustWatch.
