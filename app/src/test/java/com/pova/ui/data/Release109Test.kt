package com.pova.ui.data

import androidx.test.core.app.ApplicationProvider
import com.pova.ui.components.yearLabel
import com.pova.ui.screens.episodeScores
import com.pova.ui.screens.timeUntil
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Release109Test {
    @get:Rule val temp = TemporaryFolder()
    private fun source(name: String, addon: String = "A", url: String = name) = StreamSource(name = name, title = name, url = "https://x.test/$url.mkv", addonName = addon)
    private val home = StreamDevice(mobile = false, hdr = false, dolby = false)
    private val show = CatalogItem("tt9", "series", "Show", null, null, description = "", year = "", rating = "", genres = listOf("Animation"), addonName = "T", addonBaseUrl = "https://x.test")

    // Logins
    @Test fun loginsAreEncryptedAndMoved() {
        val prefs = ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("logins", 0)
        prefs.edit().clear().putString("trakt_access@p 2/x", "TOKEN").putString("live_playlists", "PASSWORD").putString("trakt_known@p2", "plain").commit()
        val folder = temp.newFolder()
        val key = javax.crypto.KeyGenerator.getInstance("AES").generateKey()
        fun open() = CredentialStore(folder, prefs) { _, _ -> key }.apply { load() }
        assertEquals("TOKEN", open().get("trakt_access@p 2/x", ""))
        assertEquals(setOf("trakt_known@p2"), prefs.all.keys)
        assertTrue(folder.listFiles()!!.none { "TOKEN" in it.readBytes().decodeToString() || "PASSWORD" in it.readBytes().decodeToString() })
        // A second start finds them by their files alone.
        assertEquals("TOKEN", open().get("trakt_access@p 2/x", ""))
        assertEquals("PASSWORD", open().get("live_playlists", ""))
    }
    @Test fun whatCountsAsALogin() {
        for (name in listOf("trakt_access", "trakt_refresh@p1", "simkl_access@p1", "anilist_access@p1", "live_playlists", "daily_token")) assertTrue(name, isCredential(name))
        for (name in listOf("trakt_known@p1", "accent", "live_last|p1")) assertFalse(name, isCredential(name))
    }

    // Sources
    @Test fun neverACameraCopyByItself() {
        val rules = StreamRules()
        val cam = source("HDCAM 1080p"); val good = source("WEB 720p")
        assertEquals(good, rules.choose(listOf(cam, good), cam.taste(), home))
        assertNull(rules.choose(listOf(cam), null, home))
        assertEquals(cam, rules.copy(hideCam = false).choose(listOf(cam, good), cam.taste(), home))
    }
    @Test fun mobileDataAndPictureAreRespected() {
        val rules = StreamRules()
        val uhd = source("WEB 2160p"); val hd = source("WEB 1080p"); val dolby = source("WEB 1080p Dolby Vision")
        assertEquals(hd, rules.choose(listOf(uhd, hd), uhd.taste(), home.copy(mobile = true)))
        assertEquals(uhd, rules.choose(listOf(hd, uhd), null, home))
        assertEquals(hd, rules.choose(listOf(dolby, hd), dolby.taste(), home))
        // Better too large than nothing.
        assertEquals(uhd, rules.choose(listOf(uhd), null, home.copy(mobile = true)))
    }
    @Test fun theUsualSourceStillWins() {
        val a = source("WEB 1080p", "A", "1"); val b = source("WEB 1080p", "B", "2")
        assertEquals(b, StreamRules(wifi = "1080p").choose(listOf(a, b), b.taste(), home))
    }

    // Artwork
    @Test fun fanartFillsOnlyGaps() {
        val data = JSONObject("""{"hdtvlogo":[{"url":"https://assets.fanart.tv/l"}],"showbackground":[{"url":"https://assets.fanart.tv/w"}]}""")
        assertEquals(TitleArt("https://assets.fanart.tv/w", listOf("https://assets.fanart.tv/l")), withFanart(TitleArt(), data, "Automatic"))
        assertEquals("tmdb", withFanart(TitleArt("tmdb"), data, "Automatic").wide)
    }
    @Test fun knownArtIsKeptForEachSetup() {
        val folder = temp.newFolder()
        KnownArt(folder).apply { keep(show, TitleArt("a")); keep(show, TitleArt("b"), "Original+fanart") }
        val again = KnownArt(folder)
        assertEquals("a", again.of(show)?.wide)
        assertEquals("b", again.of(show, "Original+fanart")?.wide)
        assertNull(again.of(show, "Original"))
    }

    // Years
    @Test fun years() {
        assertEquals("2026", yearLabel("2026-"))
        assertEquals("2026", yearLabel("2026–"))
        assertEquals("2020–2025", yearLabel("2020-2025"))
        assertEquals("2020–2025", yearLabel(" 2020 – 2025 "))
        assertEquals("2020", yearLabel("2020-2020"))
        assertEquals("2024", yearLabel("2024-05-01"))
        assertEquals("", yearLabel(""))
    }

    // Broadcasts
    private fun media(id: Int, episodes: Int?, start: Int, next: Int? = null, format: String = "TV") =
        """{"id":$id,"format":"$format","status":"${if (next == null) "FINISHED" else "RELEASING"}","episodes":$episodes,"startDate":{"year":$start,"month":1,"day":1},"nextAiringEpisode":${next?.let { """{"episode":$it,"airingAt":200}""" }}}"""
    private fun page(vararg all: String) = JSONObject("""{"data":{"Page":{"media":[${all.joinToString(",")}]}}}""")

    @Test fun partsOfASeasonAreCountedTogether() {
        val rows = listOf(AnimeRow(1, 1), AnimeRow(2, 2), AnimeRow(3, 2))
        assertEquals(Broadcast(16, 200_000, 2), broadcast(page(media(1, 24, 2020), media(2, 12, 2022), media(3, null, 2023, 4)), rows, 0))
        // How long the part before was is not known, so neither is the number.
        assertNull(broadcast(page(media(1, 24, 2020), media(2, null, 2022), media(3, null, 2023, 4)), rows, 0))
        assertNull(broadcast(page(media(1, 24, 2020), media(3, null, 2023, 4)), rows, 0))
        // An extra of the same season has numbers of its own.
        assertEquals(4, broadcast(page(media(1, 24, 2020), media(2, 1, 2022, format = "OVA"), media(3, null, 2023, 4)), rows, 0)?.episode)
        assertNull(broadcast(page(media(3, null, 2023, 4)), listOf(AnimeRow(3, 2)), 300_000))
    }
    @Test fun broadcastsJoinTheCalendar() {
        val utc = ZoneId.of("UTC"); val tokyo = ZoneId.of("Asia/Tokyo")
        val late = java.time.Instant.parse("2026-05-01T16:30:00Z").toEpochMilli()
        val known = listOf(ComingUp("series:tt9", "Show", null, 2, 5, "Five", "2026-05-01"), ComingUp("series:tt9", "Show", null, 2, 6, "Six", "2026-05-08"))
        val here = withBroadcast(show, known, Broadcast(5, late, 2), tokyo)
        assertEquals(2, here.size)
        assertEquals("2026-05-02", here[0].day)
        assertEquals("Five", here[0].title)
        assertEquals("2026-05-01", withBroadcast(show, known, Broadcast(5, late, 2), utc)[0].day)
        assertEquals(3, withBroadcast(show, known, Broadcast(4, late, 2), utc).size)
        assertEquals(3, withBroadcast(show, known, Broadcast(5, late, 3), utc).size)
        assertEquals(known, withBroadcast(show, known, null, utc))
        assertEquals(here, decodeUpcoming(encodeUpcoming(here)))
    }
    @Test fun oneQuestionForTwoPlaces() = runBlocking {
        val asked = java.util.concurrent.atomic.AtomicInteger()
        val server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when {
                    "/imdb?id=tt9" in request.path.orEmpty() -> MockResponse().setBody("""[{"anilist":77,"thetvdb-season":1}]""")
                    "/imdb" in request.path.orEmpty() -> MockResponse().setBody("[]")
                    else -> { asked.incrementAndGet(); MockResponse().setBody(page(media(77, null, 2026, 3)).toString().replace("200}", "${System.currentTimeMillis() / 1000 + 5000}}")) }
                }
            }
            start()
        }
        val before = OptionalMedia.aniList to OptionalMedia.numbersAt
        OptionalMedia.aniList = server.url("/graphql").toString(); OptionalMedia.numbersAt = server.url("").toString().trimEnd('/')
        try {
            val both = listOf(show, show.copy(type = "anime")).map { async(kotlinx.coroutines.Dispatchers.IO) { OptionalMedia.airing(it) } }.awaitAll()
            assertEquals(listOf(3, 3), both.map { it?.episode })
            assertEquals(1, asked.get())
            // A cartoon that is no anime, and a show that is neither.
            assertNull(OptionalMedia.airing(show.copy(id = "tt8")))
            assertNull(OptionalMedia.airing(show.copy(genres = listOf("Drama"))))
            assertEquals(1, asked.get())
        } finally {
            OptionalMedia.aniList = before.first; OptionalMedia.numbersAt = before.second
            server.shutdown()
        }
    }
    @Test fun countdownWords() {
        assertEquals("1m", timeUntil(1))
        assertEquals("1h 0m", timeUntil(3_600_000))
        assertEquals("2d 3h", timeUntil(51 * 3_600_000L))
    }

    // Rating map
    private fun ep(n: Int, title: String = "", day: String = "") = EpisodeItem("e$n", title, 1, n, thumbnail = null, overview = "", released = day)
    private fun still(score: Double, name: String = "", day: String = "") = EpisodeStill(null, "", score, name, day)
    @Test fun fewButCertainScoresStay() {
        val here = (1..10).map { ep(it, "Name $it") }.mapIndexed { i, e -> if (i == 0) e.copy(title = "The Start") else e }
        assertEquals(mapOf(1 to 8.0), episodeScores(here, mapOf(1 to still(8.0, "The start!"), 2 to still(7.0, "Other"))))
    }
    @Test fun aDifferentDayIsADifferentEpisode() {
        val here = listOf(ep(1, "One Way", "2020-01-01"), ep(2, "Two Ways", "2020-02-01"))
        val there = mapOf(1 to still(5.0, "Two ways", "2020-02-01"), 2 to still(6.0, "Three", "2020-03-01"))
        assertEquals(mapOf(2 to 5.0), episodeScores(here, there))
    }

    // Space
    @Test fun aFullPhoneIsSaidBeforeTheDownload() = runBlocking {
        val server = MockWebServer().apply {
            dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(206).setHeader("Content-Range", "bytes 0-0/5000000000").setBody("x") }
            start()
        }
        val task = FastDownloadTask("t", "Title", "Addon", "p1", server.url("/v.mkv").toString(), emptyMap(), java.io.File(temp.root, "v.mkv").path)
        task.execute(DownloadEngine(OkHttpClient(), 1) { 1_000_000_000L }) {}
        assertEquals(FastDownloadStatus.FAILED, task.status)
        assertTrue(task.errorMessage, task.errorMessage.startsWith("Not enough space"))
        assertEquals(1, server.requestCount)
        assertFalse(java.io.File(task.filePath).exists())
        server.shutdown()
    }

    // Badges
    private val utc = ZoneId.of("UTC")
    private val noon = java.time.Instant.parse("2026-05-10T12:00:00Z").toEpochMilli()
    private fun out(season: Int, n: Int, day: String) = EpisodeItem("s${season}e$n", "", season, n, thumbnail = null, overview = "", released = day)
    private fun badge(vararg all: EpisodeItem, next: Broadcast? = null, announced: EpisodeItem? = null, status: String = "", seen: Set<String> = emptySet()) =
        showBadge(all.toList(), next, announced, status, { it.id in seen }, noon, utc)
    @Test fun aNewEpisodeIsNewForSevenDays() {
        assertEquals(ShowBadge.Kind.NEW_EPISODE, badge(out(1, 1, "2026-04-01"), out(1, 2, "2026-05-04"))?.kind)
        assertNull(badge(out(1, 1, "2026-04-01"), out(1, 2, "2026-05-03")))
        assertNull(badge(out(1, 1, "2026-04-01"), out(1, 2, "2026-05-04"), seen = setOf("s1e2")))
        // Words instead of a day, and extras, prove nothing.
        assertNull(badge(out(1, 2, "4 May 2026"), out(0, 1, "2026-05-09")))
    }
    @Test fun aNewSeasonIsSaidAsOne() {
        assertEquals(ShowBadge.Kind.NEW_SEASON, badge(out(1, 1, "2025-04-01"), out(2, 1, "2026-05-09"), out(2, 2, "2026-05-09"))?.kind)
        assertEquals(ShowBadge.Kind.NEW_EPISODE, badge(out(1, 1, "2025-04-01"), out(2, 1, "2026-05-02"), out(2, 2, "2026-05-09"))?.kind)
        assertEquals(ShowBadge.Kind.NEW_EPISODE, badge(out(1, 1, "2026-05-09"))?.kind)
    }
    @Test fun theNextEpisodeHasItsHourOnlyWhenConfirmed() {
        val later = noon + 7 * 3_600_000L
        assertEquals(ShowBadge(ShowBadge.Kind.NEXT, 1, 3, "2026-05-12"), badge(out(1, 3, "2026-05-12"), out(1, 4, "2026-05-19")))
        // Out today by its day, but not before the evening.
        assertEquals(ShowBadge(ShowBadge.Kind.NEXT, 1, 3, "2026-05-10", later), badge(out(1, 3, "2026-05-10"), next = Broadcast(3, later, 1)))
        assertEquals(ShowBadge(ShowBadge.Kind.NEXT, 1, 3, "2026-05-10"), badge(out(1, 3, "2026-05-10T19:00:00.000Z")))
        assertEquals(ShowBadge(ShowBadge.Kind.NEXT, 2, 1, "2026-06-01"), badge(announced = out(2, 1, "2026-06-01")))
        assertNull(badge(out(1, 3, "2026-05-12"), status = "Ended"))
        assertNull(badge())
        // Only one at a time: what can be watched now comes first.
        assertEquals(ShowBadge.Kind.NEW_EPISODE, badge(out(1, 2, "2026-05-09"), out(1, 3, "2026-05-16"))?.kind)
    }
    @Test fun theCalendarKnowsTheBadgeToo() {
        fun up(e: Int, day: String, at: Long = 0L) = ComingUp("series:tt9", "Show", null, 2, e, "", day, at)
        assertEquals(ShowBadge.Kind.NEW_SEASON, showBadge(show, listOf(up(1, "2026-05-08")), { false }, noon, utc)?.kind)
        assertEquals(ShowBadge.Kind.NEW_EPISODE, showBadge(show, listOf(up(5, "2026-05-08")), { false }, noon, utc)?.kind)
        assertEquals(ShowBadge.Kind.NEXT, showBadge(show, listOf(up(5, "2026-05-08"), up(6, "2026-05-15")), { it.episode == 5 }, noon, utc)?.kind)
        assertNull(showBadge(show.copy(id = "tt1"), listOf(up(5, "2026-05-08")), { false }, noon, utc))
    }

    // Downloads
    @Test fun downloadsTakeTurns() {
        fun task(id: String, at: Long, status: FastDownloadStatus = FastDownloadStatus.QUEUED) = FastDownloadTask(id, id, "", "p", "", emptyMap(), "/x", status, createdAt = at)
        val all = listOf(task("c", 3), task("b", 2), task("a", 1), task("paused", 0, FastDownloadStatus.PAUSED))
        assertEquals(listOf("a", "b"), nextDownloads(all, emptyList(), 2))
        assertEquals(listOf("b"), nextDownloads(all, listOf("a"), 2))
        assertEquals(emptyList<String>(), nextDownloads(all, listOf("a"), 1))
        assertEquals(listOf("a", "b", "c"), nextDownloads(all, emptyList(), 99))
    }

    // Watched episodes
    @Test fun episodesHaveKeysOfTheirOwn() {
        val anime = show.copy(id = "kitsu:7", imdbKey = "tt9")
        val key = WatchedEpisodes.key(show, 2, 5)
        assertTrue(WatchedEpisodes.isEpisode(key)); assertFalse(WatchedEpisodes.isEpisode("series:tt9"))
        assertTrue(WatchedEpisodes.has(setOf(key), anime, 2, 5))
        assertFalse(WatchedEpisodes.has(setOf(key), anime, 2, 50))
        assertFalse(WatchedEpisodes.any(setOf(key), show.copy(id = "tt99")))
        assertEquals(EpisodeSpot(2, 5), WatchedEpisodes.spot("x", "S2 · E5 · Name"))
        assertEquals(EpisodeSpot(1, 3), WatchedEpisodes.spot("tt9:1:3", "Name"))
        assertNull(WatchedEpisodes.spot("kitsu:7:3", null))
    }
    @Test fun aSeasonGoesToTheWebsitesAsOne() {
        val body = episodesBody(show, listOf(EpisodeSpot(1, 1), EpisodeSpot(1, 2), EpisodeSpot(2, 1)), "2026-05-10T12:00:00Z")!!.getJSONArray("shows").getJSONObject(0)
        assertEquals("tt9", body.getJSONObject("ids").getString("imdb"))
        assertEquals(2, body.getJSONArray("seasons").length())
        assertEquals(2, body.getJSONArray("seasons").getJSONObject(0).getJSONArray("episodes").length())
        assertFalse("watched_at" in episodesBody(show, listOf(EpisodeSpot(1, 1)), null).toString())
    }

    // Recommendations
    private fun film(id: String, vararg genres: String, rating: String = "", poster: String? = "p") = CatalogItem(id, "movie", "Film $id", poster, null, description = "", year = "", rating = rating, genres = genres.toList(), addonName = "T", addonBaseUrl = "https://x.test")
    private val pool = listOf(film("seen", "Drama"), film("other", "Comedy")) + (1..25).map { film("d$it", "Drama") } + (1..4).map { film("c$it", "Comedy") }
    private fun picks(turn: Int, hidden: Set<String> = emptySet()) = becauseYouWatched(pool, pool.take(2), emptySet(), hidden, turn)!!
    @Test fun otherRecommendationsComeInTurn() {
        assertEquals("seen", picks(0).first.id)
        assertEquals((1..10).map { "d$it" }, picks(0).second.map { it.id })
        assertEquals("other", picks(1).first.id)
        assertEquals((11..20).map { "d$it" }, picks(2).second.map { it.id })
        // Every turn has something, and nothing that was watched.
        (0..40).forEach { turn -> assertTrue(picks(turn).second.isNotEmpty()); assertTrue(picks(turn).second.none { it.id == "seen" || it.id == "other" }) }
        assertNull(becauseYouWatched(pool, emptyList(), emptySet(), turn = 3))
    }
    @Test fun hiddenTitlesAreNotRecommended() {
        assertFalse(picks(0, setOf("movie:d1")).second.any { it.id == "d1" })
        assertEquals(10, picks(0, setOf("movie:d1")).second.size)
        // The same number as a series is another title.
        assertTrue(picks(0, setOf("series:d1")).second.any { it.id == "d1" })
    }

    // Moods
    @Test fun moodsUseWhatIsThere() {
        val laugh = Mood.entries.first { it.fits(film("x", "Comedy")) }
        val all = listOf(film("a", "Comedy", rating = "6.0"), film("b", "Comedy", rating = "9.0"), film("w", "Comedy", rating = "9.9"), film("h", "Comedy"), film("a", "Comedy"), film("n", "Comedy", poster = null))
        assertEquals(listOf("b", "a", "w"), moodTitles(laugh, all, setOf("movie:w"), setOf("movie:h")).map { it.id })
    }

    // When it ends
    @Test fun theEndFollowsTheSpeed() {
        val item = film("a").copy(positionMs = 30 * 60_000L, durationMs = 90 * 60_000L)
        assertEquals(60 * 60_000L, finishesAt(item, 1f, 0L))
        assertEquals(40 * 60_000L, finishesAt(item, 1.5f, 0L))
        assertNull(finishesAt(item.copy(durationMs = 0L), 1f, 0L))
        assertNull(finishesAt(item.copy(positionMs = item.durationMs), 1f, 0L))
    }

    // Live TV
    @Test fun eventsAreOnlyWhatHappensNow() {
        fun kind(title: String, vararg kinds: String, live: Boolean = false) = LiveEvents.kindOf(title, kinds.toList(), live)
        assertEquals(EventKind.SPORT, kind("India v England", "Cricket"))
        assertEquals(EventKind.SPORT, kind("Premier League: Arsenal vs Leeds", "Sports", "Football"))
        assertEquals(EventKind.SPORT, kind("Grand Prix", "Motorsport", live = true))
        assertEquals(EventKind.SPORT, kind("Live: Lakers vs Celtics"))
        assertEquals(EventKind.CONCERT, kind("New Year Concert", "Music"))
        assertEquals(EventKind.SPECIAL, kind("Film Awards 2026", "Entertainment"))
        // Old ones, talk about them, and films with such names.
        for (title in listOf("India v England Highlights", "Classic Matches: Arsenal vs Leeds", "Arsenal vs Leeds (R)", "Cricket Preview")) assertNull(title, kind(title, "Sports", live = true))
        assertNull(kind("Kramer vs. Kramer", "Movie")); assertNull(kind("Kramer vs. Kramer")); assertNull(kind("Sports Tonight", "Sports")); assertNull(kind("The Parade", "Film"))
        assertNull(kind("Evening Report", "News", live = true)); assertNull(kind("Live Lounge", "Music")); assertNull(kind("Alive", "Drama"))
    }
    @Test fun aGuideSaysWhichProgrammesAreEvents() = runBlocking {
        val xml = """<tv><programme channel="a" start="20260510180000 +0000" stop="20260510210000 +0000"><title>Cup Final</title><category lang="en">Football</category><live/></programme>
            <programme channel="a" start="20260510210000 +0000" stop="20260510220000 +0000"><title>Match Talk</title><category>Football</category></programme></tv>"""
        val found = mutableListOf<Programme>()
        Xmltv.read(xml.byteInputStream(), 0L, Long.MAX_VALUE, { id, _ -> id }) { found += it }
        assertEquals(listOf(EventKind.SPORT, null), found.map { it.event })
    }
    @Test fun channelsStayWhenTheirTablesGrow() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("live.db")
        // As 1.0.8 left it.
        context.openOrCreateDatabase("live.db", 0, null).run {
            execSQL("CREATE TABLE IF NOT EXISTS `channels` (`playlist` TEXT NOT NULL, `position` INTEGER NOT NULL, `channelKey` TEXT NOT NULL, `name` TEXT NOT NULL, `groupName` TEXT NOT NULL, `logo` TEXT, `url` TEXT NOT NULL, `headers` TEXT NOT NULL, `guideId` TEXT NOT NULL, PRIMARY KEY(`playlist`, `position`))")
            execSQL("CREATE TABLE IF NOT EXISTS `programmes` (`playlist` TEXT NOT NULL, `guideId` TEXT NOT NULL, `start` INTEGER NOT NULL, `end` INTEGER NOT NULL, `title` TEXT NOT NULL, `about` TEXT NOT NULL, `picture` TEXT, PRIMARY KEY(`playlist`, `guideId`, `start`))")
            execSQL("CREATE INDEX IF NOT EXISTS `index_programmes_playlist_end` ON `programmes` (`playlist`, `end`)")
            execSQL("INSERT INTO channels VALUES ('p', 0, 'k', 'Nova', '', NULL, 'https://x.test', '', 'nova')")
            version = 1; close()
        }
        val db = com.pova.ui.data.db.LiveDatabase.open(context)
        runBlocking { assertEquals("Nova", db.live().channels().single().name); assertTrue(db.live().eventsNow(5L).isEmpty()) }
        db.close(); context.deleteDatabase("live.db")
    }
    @Test fun aSwipeTurnsTheChannelLikeAPage() {
        assertEquals(1, com.pova.ui.player.channelSwipe(-300f, 1000)); assertEquals(-1, com.pova.ui.player.channelSwipe(300f, 1000))
        assertEquals(0, com.pova.ui.player.channelSwipe(-60f, 1000)); assertEquals(0, com.pova.ui.player.channelSwipe(300f, 0))
    }

    // The player
    @Test fun twoPointsMakeSubtitlesFit() {
        val timing = com.pova.ui.player.SubtitleTiming()
        // A film made faster for television: 25 pictures a second instead of 23.976, and subtitles that begin half a second late.
        assertTrue(timing.fit(600_000L to 500, 6_000_000L to 5_900))
        assertEquals(500, timing.at(600_000L)); assertEquals(5_900, timing.at(6_000_000L)); assertEquals(3_200, timing.at(3_300_000L))
        // The player counts from somewhere else.
        val start = 1_000_000_000_000L
        assertEquals(start + 3_300_000_000L - 3_200_000L, timing.shifted(start + 3_300_000_000L, start))
        timing.move(100); assertEquals(5_900 + 100, timing.at(6_000_000L))
        assertFalse("too close", timing.fit(600_000L to 0, 610_000L to 400)); assertFalse("too much", timing.fit(0L to 0, 200_000L to 60_000))
        assertEquals("a bad point changes nothing", 6_000, timing.at(6_000_000L))
        timing.reset(); assertEquals(0, timing.at(6_000_000L))
    }
    @Test fun aSeriesKeepsItsPictureAndItsDrift() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = PovaStorage(context, androidx.room.Room.inMemoryDatabaseBuilder(context, com.pova.ui.data.db.PovaDatabase::class.java).build(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO))
        fun choices(profile: String) = com.pova.ui.player.SeriesChoices(store, com.pova.ui.player.seriesKey(profile, show))
        assertNull(choices("a").picture)
        choices("a").run { picture(2); delay(300, 0.04) }
        assertEquals(2, choices("a").picture); assertEquals(300, choices("a").delay); assertEquals(0.04, choices("a").drift, 1e-9)
        assertNull("another profile has its own", choices("b").picture)
        choices("a").picture(null); assertNull(choices("a").picture)
        choices("a").reset(); assertEquals(0.0, choices("a").drift, 0.0)
    }
    @Test fun streamInformationSaysOnlyWhatIsKnown() {
        assertEquals("8.2 Mb/s", com.pova.ui.player.bitrateWords(8_210_000.0)); assertEquals("640 kb/s", com.pova.ui.player.bitrateWords(640_000.0)); assertNull(com.pova.ui.player.bitrateWords(-1.0))
        assertEquals("23.976 fps", com.pova.ui.player.frameWords(23.976f)); assertEquals("25 fps", com.pova.ui.player.frameWords(25f)); assertNull(com.pova.ui.player.frameWords(-1f))
        assertNull(com.pova.ui.player.averageBits(0.0, 7_200_000L)); assertNull(com.pova.ui.player.averageBits(900.0, 0L))
        val counter = com.pova.ui.player.FrameCounter()
        for (second in 0..5) counter.count(second * 1_000L, second * 25)
        assertEquals(25f, counter.rate, 0.01f)
        counter.count(900_000L, 130); counter.count(901_000L, 155); assertEquals("a jump does not count", 25f, counter.rate, 0.01f)
    }

    // Backups, caches and the search in Settings
    @Test fun aLockedBackupOpensOnlyWithItsPassword() {
        val text = """{"app":"pova","prefs":{},"name":"తెలుగు"}"""
        val locked = LockedBackup.lock(text, "correct horse", 1_000)
        assertTrue(LockedBackup.isLocked(locked)); assertFalse(LockedBackup.isLocked(text)); assertFalse(LockedBackup.isLocked("no file"))
        assertFalse("prefs" in locked)
        assertEquals(text, LockedBackup.open(locked, "correct horse"))
        assertThrows(LockedBackup.WrongPassword::class.java) { LockedBackup.open(locked, "wrong horse") }
        assertNotEquals("never the same twice", locked, LockedBackup.lock(text, "correct horse", 1_000))
        // Changed by somebody on the way.
        val box = org.json.JSONObject(locked); val data = box.getJSONObject("locked").getString("data")
        box.getJSONObject("locked").put("data", (if (data[0] == 'A') "B" else "A") + data.drop(1))
        assertThrows(LockedBackup.WrongPassword::class.java) { LockedBackup.open(box.toString(), "correct horse") }
        assertThrows(IllegalArgumentException::class.java) { LockedBackup.lock(text, "short") }
        assertTrue("guessing takes long", org.json.JSONObject(LockedBackup.lock(text, "correct horse")).getJSONObject("locked").getInt("rounds") >= 300_000)
    }
    @Test fun keysTravelOnlyWhenAskedFor() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun phone() = PovaStorage(context, androidx.room.Room.inMemoryDatabaseBuilder(context, com.pova.ui.data.db.PovaDatabase::class.java).build(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO))
        val first = phone()
        backupKeys.forEach { first.saveString(it, "key of $it") }
        first.saveString("opensubtitles_password", "my password"); first.saveString("trakt_access@p1", "my login"); first.saveString("app_font", "ROUNDED")
        assertFalse("key of" in first.exportBackupJson())
        val full = first.exportBackupJson(withKeys = true)
        assertTrue(backupKeys.all { "key of $it" in full }); assertFalse("my password" in full || "my login" in full)
        backupKeys.forEach { first.saveString(it, "") }
        val second = phone()
        second.importBackupJson(LockedBackup.open(LockedBackup.lock(full, "a long password", 1_000), "a long password"))
        assertEquals(backupKeys.map { "key of $it" }, backupKeys.map { second.getString(it, "") })
        assertEquals("ROUNDED", second.getString("app_font", ""))
        assertEquals("a locked file is no plain one", -1, second.importBackupJson(LockedBackup.lock(full, "a long password", 1_000)))
    }
    @Test fun everyCacheIsEmptiedByItself() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun file(path: String) = java.io.File(context.cacheDir, path).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(200_000)) }
        val art = file("artwork/one"); val words = file("orbit-captions/track.srt"); val update = file("updates/new.apk")
        val before = PhoneCache.sizes(context)
        assertTrue(before[PhoneCache.Kind.PICTURES]!! >= 200_000 && before[PhoneCache.Kind.SUBTITLES]!! >= 200_000 && before[PhoneCache.Kind.OTHER]!! >= 200_000)
        PhoneCache.clear(context, PhoneCache.Kind.SUBTITLES, playing = true); assertTrue("it may be on the screen", words.exists())
        PhoneCache.clear(context, PhoneCache.Kind.SUBTITLES)
        assertFalse(words.exists()); assertTrue(art.exists() && update.exists())
        art.delete(); update.delete(); Unit
    }
    @Test fun settingsAreFoundByTheirOtherNames() {
        fun first(query: String) = com.pova.ui.screens.findSettings(query).firstOrNull()?.title
        assertEquals("Subtitles", first("subt")); assertEquals("Hold for 2× speed", first("2x")); assertEquals("Download over Wi-Fi only", first("wifi only")); assertEquals("Hide spoilers", first("blur story"))
        assertEquals("Storage", first("clear cache")); assertEquals("App font", first("font app")); assertEquals("Profiles", first("PIN")); assertEquals("Add-ons", first("addons"))
        assertNull(first("zzz")); assertNull(first("  "))
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Lang.use(context, AppLanguage.HINDI)
        try { assertEquals("Subtitles", first(Lang.t("Subtitles"))); assertEquals("English still works", "Subtitles", first("subtitles")) } finally { Lang.use(context, AppLanguage.ENGLISH) }
    }
}
