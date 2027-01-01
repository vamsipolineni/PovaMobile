# What changed in pova

## 1.0.9

### Films and series
- Details pages have tabs: Episodes, More like this, and Details & cast. Each keeps its place and what it loaded.
- More like this shows three posters in a row and scrolls down.
- Mark one episode or a whole season as watched or unwatched. Hold an episode for its menu: play, download, watched and the full story.
- Hide spoilers blurs pictures and stories of episodes you have not watched.
- New Episode, New Season and Next Episode badges, and a countdown card for confirmed anime broadcasts.
- Upcoming shows the broadcast times of saved anime. Anime airing schedules moved to Settings → Layout → Details page.
- Rating maps keep certain scores even when only some episodes have one, and never guess from the position of an episode.

### Home and Discover
- Recently viewed row, other recommendations with one tap, and Don't recommend this.
- Continue Watching and the hero say when a title ends, at the speed it is played at.
- What are you in the mood for? on Discover.
- Logos and backgrounds come from TMDB, then Fanart.tv, add-ons and MetaHub. Artwork no longer waits for the slowest of them, and a title in words no longer flashes before its logo.

### Player
- Picture size is remembered for each series, with a way back to the default.
- Two-point subtitle sync for subtitles that drift away.
- Stream information shows bitrate, frame rate, dynamic range and dropped frames.

### Live TV
- Swipe left or right to change the channel.
- Events now, from the TV guide, and up to ten recently watched channels.

### Downloads
- Download chosen episodes or a whole season. One, two or three at once, and only over Wi-Fi if you like.

### Settings
- Search settings; a result opens its page and lights up the row.
- Backups can have a password (AES-256) and can then carry your API keys.
- Storage shows and empties pictures, details and subtitles separately.
- App font: Pova Original, Rounded, Google Sans Flex or System default.

### Smoother
- Tabs, options, themes, styles and fonts glide or fade to the chosen one instead of jumping. The content below a tab, and another season, come in softly.

### Tidied up
- Your year is only in Settings, no longer a second time in Library & stats. Old parts nothing used are gone.

### Fixed
- Logins of Trakt, SIMKL and AniList are encrypted, and keys, logins and playlists stay out of the backup of the phone.
- Source rules for mobile data and picture format are followed when the next episode starts by itself.
- The player starts at the saved place instead of loading the beginning first.
- A download says that the phone is full before it starts.
- Films and series wait less for slow artwork providers, and two screens never ask for the same schedule twice.
- A poster that does not load shows the name, is asked for again and comes back with the connection. One that is missing or gone is replaced.
- Rows of Home, TMDB rows, lists, cast pages and channel logos that did not answer come back by themselves.
- Facts an add-on leaves empty are never read as "null", and a page that leaves out its poster keeps the one from the list.
- Titles that an add-on calls "anime" or "other" get their full details.
- Search says when add-ons did not answer, instead of "No matching titles", and can be tried again.

## 1.0.8

- Series Details now uses swipeable episode cards with artwork, progress and short descriptions.
- Home shows up to ten recommendations, watched percentages and more compact poster sizes. Both Top 10 layouts and recommendations follow poster size.
- Added Inter typography, more space below Live TV filters and per-profile channel group memory.
- Added optional Fanart.tv artwork, artwork language selection and AniList broadcast times.
- Show age ratings even without advisory descriptors and use available structured advisories.
- Added subtitle style preview during playback, encoding options, a single retry for temporary download errors, series speed memory, cumulative seek feedback and picture-in-picture bounds.
- Added download storage information, completion and failure alerts and separate resets for Appearance, Playback and Subtitles.
- Kept existing per-profile removal of individual recent searches.

## 1.0.7

### Added
- Per-profile series preferences for audio, subtitle selection and timing. Reset them from the subtitle panel. Matching uses track information from the current episode.
- End-of-episode and end-of-movie sleep options, plus a warning before opening a stream with custom headers in another player.
- Provider-supplied content advisories in movie and series details and at playback start when controls are hidden. No genres are used as parental guidance.
- A status legend and distinct colors for Add-on Health.

### Changed
- Store integration keys and OpenSubtitles passwords and tokens using Android Keystore encryption. Existing credentials migrate after a verified write. Backups still exclude secrets.
- Keep Live TV controls visible and return to the top by tapping the selected Live TV tab.
- Align Hero logos above metadata and use vector icons for OMDb and OpenSubtitles.

### Fixed
- Identify subtitle sources, ignore outdated subtitle loads and retain playback and the previous track if a new external file fails to load.
- Distinguish download errors and offer a different source for failed downloads. Restart transfers when changing links.
- Read and validate backup files off the UI thread.
- Reuse Hero artwork in Details and briefly wait for pending artwork before showing a fallback.

## 1.0.6

### Added
- Optional OMDb fallback for missing IMDb, Rotten Tomatoes and Metascore ratings, awards and age ratings. Title responses are cached for seven days. Backups exclude the key.
- Source lists remember playback failures for this session. Failed links move down the list and can be retried.
- Swipe horizontally to preview a seek and release to jump. Vertical swipes still control brightness and volume separately.
- Films and episodes can show a five-second rating and genre advisory when playback starts.

### Changed
- Profiles and Library & stats have distinct names. Integrations lists TMDB, MDBList, OpenSubtitles and OMDb with service logos. Installed add-ons use their manifest logos where available.
- Add-on Health shows status, average latency and success rate. Enable or pause add-ons on the Add-ons page.
- Hero and Details prefer clean TMDB artwork, then add-on pictures, then higher-resolution Cinemeta or MetaHub fallbacks.
- Manrope replaces Fraunces for headings. Poster flights take 260 ms, tab changes 150 ms and drill-in transitions 200 ms. Light effects keep the simple fade.

### Fixed
- Check for updates independently of Home loading and check once after an offline launch reconnects.
- Keep the update prompt above Android navigation controls.
- Restore each Settings and Add-ons page’s scroll position when returning.

## 1.0.5

### Added
- Hold to play at twice the speed. Choose a double-tap jump of 5, 10, 15 or 30 seconds and control the brightness and volume gestures separately.
- Import a TTF or OTF subtitle font for your profile.
- Choose source preferences for mobile data and Wi-Fi, cached streams, HDR and Dolby Vision. Hide CAM and telesync copies or reveal all sources.
- View recent add-on response times and failures, pause an add-on or check enabled manifests.

### Changed
- External ASS, SRT and VTT subtitles follow the playback clock without reloading the video.
- Settings now has separate pages for playback, subtitles, sources and add-ons.
- Reuse background gradients and glass outlines, and reduce idle player and completed download polling.

### Fixed
- Hero shows retains both selected add-on rows and opens with the list collapsed.
- Transport stream files with metadata after the .ts extension stay visible.
- Setup messages now point to Add-ons.
- The open source picker follows changes between Wi-Fi and mobile data.
- Subtitle font import rejects incomplete headers before replacing the current font.

## 1.0.4

### Added
- The page of a title shows soft shapes for the story, episodes, cast and details while they load, instead of one small sign.
- Many more details: original title, release date, seasons, episodes, creator, network, studio, budget and box office. These come from TMDB and need a TMDB key.
- Wins, nominations, the age rating and, for a series, whether it goes on, in thin frames below the name. TMDB fills in a missing age rating.
- "More" and "Less" below a long story, which can now be read to its end.
- In the player: the picture quality, where the source offers several, a font for subtitles, and a slider for their timing.
- A rating map for series: the score of every episode of a season in colours, with the best and the lowest. The scores come from TMDB and need a TMDB key. It can be switched off in Extras.
- A title of the Daily Top 10 says its place, like "#1 in movies today", on the large cards of Home and on its own page.
- After TMDB is added or switched on, pova offers to restart. "Ignore" goes on without it.

### Changed
- Home has two styles for its large films: "Top Deck", which a new install starts with, and the new "Full screen", where the picture fills the top of the phone. "Wide" and "Three for tonight" are gone; whoever had one of them now has "Top Deck".
- The player is new, for films, series and Live TV: plain buttons, the time left at the end of the bar, one menu for "Audio & subtitles" and one for "Settings", with everything else inside. For a channel it also shows when a programme began and when it ends.
- Continue Watching has smaller cards with everything on the picture. Hold a card for its details, to save it, to mark it as watched or to remove it.
- On the page of a title, "Download" stands in the row of buttons, in place of "Trailer". Trailers have their own part further down, when the add-on names any.
- Signing up and logging in: a taller card, bigger fields, and soft movement between "Sign up" and "Log in". A tap anywhere on a field opens it.
- The scores from MDBList stand beside the logo of each website, in its colour. The digital release stands in a thin frame.
- At first only the scores of IMDb, Rotten Tomatoes and Popcorn show. The others can be switched on in Extras. Your own choices stay.

### Fixed
- The whole cast and all trailers are shown, not only the first ones. When no add-on names the cast, TMDB does.
- "N/A" and "null" no longer stand among the details.
- Battery: a paused channel went on loading after the app was left, and a paused film kept its decoder. Now a channel stops after two seconds and a film after a minute; both go on where they should when you come back.
- Battery: while the app is not on the screen, it no longer reloads Home at every change of network, nor the charts every quarter of an hour. The widget is only drawn again when something changed, and new episodes are not looked for while the battery is low.
- Battery: the line below the large films of Home redraws the screen once a second instead of four times. Home, left alone, is drawn about half as often.
- With large letters, the names below the round buttons of a title are no longer cut off.
- In Appearance and Layout, a tap on the name below a picture chooses it too.
- pova could be open twice, for example after the widget and then the app icon. Now it opens only once, which saves memory and power.
- In the player, the sound is named in words people know, like "AAC" or "Dolby Digital".

### Removed
- Everything made for television sets: the separate TV app, its side bar and the remote control. Live TV and "Cast to TV" stay.

## 1.0.3

### Added
- **Continue with Google** on the login page of phones, when it is set up: see docs/ACCOUNTS.md.
- New profile pictures in 3D: forty of them. Whoever had one of the old ones has the new one of the same kind.
- The login page shows a cinema.
- New pictures in Settings. Every choice for the large cards of Home has one of its own.
- With "Names on the menu" off, the menu is narrower.
- The falling snow of Christmas has crystals, depth and wind.
- Search by voice has a window of its own that shows the words as they are understood. It asks for the microphone; without it, the window of the phone is used as before.

### Fixed
- "Pick for me" and "Movie night" have photos of their own, instead of cut-off posters.
- The fields of the login page move softly when they are tapped.
- The page of a title keeps asking its add-on by itself when the first answer fails or is empty, and waits longer for slow add-ons. Titles whose list has only a picture get their name as soon as the add-on answers.
- The story and cast are shown when only the name is missing from the answer.
- The story, cast, trailers and episodes come from the open film catalog again when an add-on does not give them. No TMDB key is needed.
- Titles that share their name are told apart by the names of their episodes and by their cast, when the add-on gives no year. "Criminal Justice" gets the year, rating and logo of the right one of its two shows.
- When a page tells more than the list did, the logo of the title is looked for again.
- A page that lacks only its rating gets one, also when a film and a show have the same name and year.
- When an add-on gives one rating in its list and another on its page, the page shows the one that stands on the poster.
- Rating and genres are back under titles and on the large cards of Home, also without TMDB. When nothing comes at first, they are asked for again.
- "More like this" also works without TMDB: by genre, or else with what stands in the same row.
- A film catalog that fails once is asked again, so pages without a TMDB key do not stay empty.
- An open page no longer waits behind what Home and Discover ask TMDB.
- The Movies and Series filters ask add-ons for less at a time, and leave one alone that does not answer.

## 1.0.2

### New

- **A new "Who's watching?" screen.** Everybody at once, two by two. The profile that was used last opens by itself after ten seconds; a line around the face shows how long. Touch the screen to choose yourself. You can switch this off in Settings → Profiles.
- **A PIN for each profile.** Settings → Profiles → the pencil → Own PIN. A profile with a PIN has a small lock, is asked for it every time and never opens by itself. The PIN for grown-ups opens it too.
- **Search by voice.** Tap the microphone in the search field in Discover and say a name. Phones without speech recognition do not show it.
- **Subtitles from OpenSubtitles.** Add your own free key in Settings → Sources → Extras and choose your languages. Then, in the player: Subtitles → Find subtitles. Logging in to your OpenSubtitles account gives more of them a day.
- **SIMKL and AniList, next to Trakt.** Settings → Keep in sync. Every profile connects its own accounts, and you choose whether watched and saved titles are sent. SIMKL works in both directions; AniList is told about anime you finish or save, and changes nothing in pova.
- **Christmas.** Settings → Appearance → Christmas puts lights, snow and a hat over any theme, from 1 December to 6 January. When Home opens, a little snow falls for ten seconds or until you scroll. It is off until you switch it on.
- **Accounts.** Sign up with an email address to have the same profiles, lists and progress on all your devices. An account is optional.

### Better

- pova remembers who used it last.
- **Skip intro knows many more openings.** When the add-on does not say where the opening is, pova asks TheIntroDB (series) and AniSkip (anime). They are told the title, the episode and its length. Settings → Playback → Find more intros switches it off.
- Changing the PIN for grown-ups takes the old one.

### Fixed

- An add-on that is switched on again shows its rows at once. Before, one failed answer left them away until pova was started again.
- A saved title that Trakt does not know is no longer taken out of Saved.
- The large cards on Home show the logo of more titles. When the usual place has none, pova takes the one from TMDB, in English or the language of the film (needs a TMDB key and "Artwork").
- The large cards from TMDB come back when the only add-on is switched off and on.
- Home and Discover say when your add-ons are only switched off. Before, they said that none was added.

### Good to know

- Trakt has moved to Settings → Keep in sync. The profile that was connected stays connected.
- Trakt and SIMKL changed how apps log in this autumn. pova now works with new Trakt apps, which have no secret, and with new SIMKL apps.
- The Movies filter no longer shows series whose add-on only calls them "other". pova asks what they are, and keeps the ones nobody knows under All.
- The page of a title shows its add-on's facts without waiting for other add-ons, and its poster softly until the large picture is there.
- "Pick for me" shows the logo of the title, or its whole name over several lines, and looks up the description when the row has none.
- "Pick for me" no longer suggests titles without a name or picture.
- Library: slide a finger along the bar at the top to change between Saved, Lists, Upcoming and Downloads, as on the navigation dock.
- Details page: the logo comes without the name in letters flashing up first, and titles that were open before have theirs at once.
- Details page: the logo and a clean picture from TMDB are looked for again once the page knows the full name, year or number. More logos are found, also for new Indian titles. A name printed on the picture no longer shows through the real one.
- Trakt, SIMKL and AniList now also get titles from add-ons that do not give an IMDb number, or that call everything "other". Their pages in Settings name the saved titles that could not be sent. pova looks the number up and sends nothing when it is not sure which title is meant.
- SIMKL and AniList need a free key, as Trakt does. The page says where to get it.
- Logins for Trakt, SIMKL and AniList stay on this device and are not in a backup file.
- Settings → Licences now also names the Public Suffix List, which is part of a library that pova uses.
- Your OpenSubtitles key and account stay on this device and are not in a backup file.
- PINs stay on one device. On another device with the same account, set them there too.

## 1.0.1

### New

- **Daily Top 10, your way.** Choose movies, series or both, today or this week, and the whole world or titles made in your country (Settings → Sources → Extras → Daily Top 10).
- **A second look for Daily Top 10.** Wide cards, or posters with big numbers behind them (Settings → Layout → Daily Top 10).
- **Choose your streaming services.** Switch each service on or off for "Popular on streaming today" (Settings → Sources → Extras → Streaming services).
- **HBO Max, Hulu and Apple TV** in the streaming row. A service that is not in your country shows what is popular in the United States, marked "US".
- **Every profile has its own library.** Saved titles, lists, watched marks, Continue Watching and recent searches now belong to one profile. Add-ons and settings are still shared.
- **Clear cache** in Settings. It removes saved pictures and answers. Your add-ons, keys, library, progress, settings and downloads stay.
- **Separate filters** for Movies, Series and TV Shows in Discover.
- **Cinematic background** behind the top of Home, in the Artwork look.

### Better

- Details open faster, and a title you opened before comes back straight away.
- More titles show their logo and a clean picture without a printed name, on Home and on the details page.
- The details page takes the colours of the picture earlier, and they fade in softly.
- Long names are shown in full on the details page, and wide logos are larger.
- The bar at the top of the details page shows the logo of the title when you scroll.
- "More like this" shows only posters, without names under them.
- Movie night shows "Finding films…" while it looks, instead of "0 films fit".
- Film rows are side by side by default.
- Names on the menu are off by default. You can switch them on in Settings → Layout.

### Fixed

- Titles with the same name no longer get each other's picture or details.
- Search finds titles without the exact name, and the best match comes first when you sort by Newest or Top Rated.
- Pick for me and Movie night work with more add-ons.
- Movie night did too much work while films were loading, which could make it stutter.
- "Where to watch" was missing for many titles. It now finds them, and says so when no service has a title.

### Good to know when you update

- Your saved titles, progress, add-ons and settings stay.
- Choices that pova already saved also stay. If you still see names on the menu, switch them off in Settings → Layout.
- Other profiles you already had start with a copy of the library that was shared before. New profiles start empty.
- Daily Top 10, the streaming row and "Where to watch" need a TMDB key in Extras.
- Streaming information comes from JustWatch, through TMDB.
