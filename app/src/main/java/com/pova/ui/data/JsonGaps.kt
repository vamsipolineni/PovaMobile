package com.pova.ui.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Takes out what is there but says nothing: null, and texts that are empty or only the word for null. `optString` would give
 * "null" to be read on a page, and would not look any further, such as in "year" when "releaseInfo" is empty.
 */
internal fun JSONObject.withoutGaps(): JSONObject {
    val names = keys().asSequence().toList()
    for (name in names) {
        val value = opt(name)
        if (saysNothing(value)) remove(name) else tidy(value)
    }
    return this
}

private fun tidy(value: Any?) {
    when (value) {
        is JSONObject -> value.withoutGaps()
        is JSONArray -> for (i in value.length() - 1 downTo 0) {
            val one = value.opt(i)
            if (saysNothing(one)) value.remove(i) else tidy(one)
        }
    }
}

private fun saysNothing(value: Any?) = value == null || value == JSONObject.NULL || value is String && (value.isBlank() || value == "null" || value == "undefined")

/** The address of a picture. Some add-ons leave out "https:". */
internal fun JSONObject.picture(name: String): String? = optString(name).trim().let { if (it.startsWith("//")) "https:$it" else it }.takeIf { it.startsWith("http", true) }
