package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class LangTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    @After fun reset() {
        Lang.use(context, AppLanguage.ENGLISH)
        // Compose has posted a message about the change. Lost with this test, it would leave every later screen test waiting.
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    /** A gap that got lost in translation would drop a name or a number. */
    @Test fun everyTranslationKeepsItsGaps() {
        fun gaps(text: String) = Regex("""\{\d\}""").findAll(text).map { it.value }.toSet()
        val rows = File("src/main/assets/translations.tsv").readLines().drop(1)
        assertTrue(rows.size > 500)
        for (row in rows) {
            val (en, hi, te) = row.split('\t').also { assertEquals(row, 3, it.size) }
            assertEquals(row, gaps(en), gaps(hi))
            assertEquals(row, gaps(en), gaps(te))
            assertTrue(row, hi.isNotBlank() && te.isNotBlank())
        }
        assertEquals("written twice", emptyList<String>(), rows.groupBy { it.substringBefore('\t') }.filter { it.value.size > 1 }.keys.toList())
    }

    @Test fun translatesWholeTextsTemplatesAndLines() {
        assertEquals("Home", Lang.t("Home"))
        Lang.use(context, AppLanguage.HINDI)
        assertEquals("होम", Lang.t("Home"))
        assertEquals("सीज़न 2 · एपिसोड 4", Lang.t("Season 2 · Episode 4"))
        assertEquals("सहेजे गए · 4", Lang.t("Saved · 4"))
        assertEquals("आप अक्सर ड्रामा देखते हैं", Lang.t("You often watch Drama"))
        assertEquals("a name stays a name", "Home हटाई गई", Lang.t("Deleted Home"))
        assertEquals("\$5 \\ हटाई गई", Lang.t("Deleted \$5 \\"))
        assertEquals("3 में से 2", Lang.t("2 of 3"))
        assertEquals("a title stays a title", "North of Noon", Lang.t("North of Noon"))
        assertEquals("Unknown words", Lang.t("Unknown words"))
        Lang.use(context, AppLanguage.TELUGU)
        assertEquals("హోమ్", Lang.t("Home"))
    }
}
