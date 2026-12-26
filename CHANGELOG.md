# What changed in pova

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
