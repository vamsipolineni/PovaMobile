package com.pova.ui.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The logos and clean pictures of titles that were open before, so that their pages have them at once, also after a restart. */
class KnownArt(folder: File) {
    private val file = File(folder, "title_art.json")
    /** The one opened last is the last. */
    private val titles by lazy {
        LinkedHashMap<String, TitleArt>().also { map ->
            runCatching {
                JSONArray(file.readText()).objects().forEach { one ->
                    val logos = one.optJSONArray("logos")
                    map[one.getString("key")] = TitleArt(one.optString("wide").ifEmpty { null }, List(logos?.length() ?: 0) { logos!!.getString(it) }, one.optString("tall").ifEmpty { null })
                }
            }
        }
    }

    /** [setup] names the language and the websites that were asked: with others there are other logos. */
    private fun key(item: CatalogItem, setup: String) = "${item.addonBaseUrl}|${item.type}|${item.id}" + if (setup.isEmpty()) "" else "|$setup"

    @Synchronized fun of(item: CatalogItem, setup: String = ""): TitleArt? = titles[key(item, setup)]

    /** Reads the file, or else the first page that is opened waits for it. */
    @Synchronized fun warm() { titles.size }

    /** Writes to the phone, so not from the main thread. */
    @Synchronized fun keep(item: CatalogItem, art: TitleArt, setup: String = "") {
        val key = key(item, setup)
        if (art == TitleArt() || (titles[key] == art && titles.keys.last() == key)) return
        titles.remove(key)
        titles[key] = art
        while (titles.size > MOST) titles.remove(titles.keys.first())
        val rows = titles.map { (key, one) -> JSONObject().put("key", key).put("wide", one.wide).put("tall", one.tall).put("logos", JSONArray(one.logos)) }
        runCatching {
            val fresh = File(file.path + ".new").apply { writeText(JSONArray(rows).toString()) }
            if (!fresh.renameTo(file)) fresh.delete()
        }
    }

    @Synchronized fun forget() { titles.clear(); file.delete() }

    private companion object { const val MOST = 400 }
}
