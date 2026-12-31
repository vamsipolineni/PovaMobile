package com.pova.ui.data

import org.json.JSONArray
import org.json.JSONObject

// Only structured advisory fields supplied by the provider. Never infer from genres or plot.
internal fun advisoryTags(meta: JSONObject): List<String> {
    val result = linkedSetOf<String>()
    fun append(raw: String) {
        val text = raw.trim().lowercase()
        val tag = when (text) {
            "violence", "strong violence" -> "Violence"
            "gore", "blood and gore" -> "Gore"
            "profanity", "language", "strong language", "coarse language" -> "Language"
            "nudity" -> "Nudity"
            "sex", "sexual content" -> "Sexual content"
            "smoking", "tobacco" -> "Smoking"
            "substances", "substance use", "drugs", "drug use" -> "Substances"
            "alcohol", "alcohol use" -> "Alcohol"
            "frightening scenes", "frightening & intense scenes" -> "Frightening scenes"
            "violence & gore" -> "Violence & gore"
            "sex & nudity" -> "Sex & nudity"
            "alcohol, drugs & smoking" -> "Alcohol, drugs & smoking"
            else -> return
        }
        result.add(tag)
    }
    for (key in listOf("descriptors","advisory","advisories","contentAdvisory","contentWarnings","parentalAdvisory","parentsGuide")) {
        when (val field = meta.opt(key)) {
            is String -> field.split(',', ';', '|').forEach(::append)
            is JSONArray -> for (i in 0 until field.length()) {
                when (val value = field.opt(i)) {
                    is String -> append(value)
                    is JSONObject -> if (value.optString("severity").lowercase() in setOf("mild","moderate","severe"))
                        append(value.optString("category"))
                }
            }
            is JSONObject -> for (name in field.keys()) {
                if (field.optString(name).lowercase() in setOf("mild","moderate","severe","true")) append(name)
            }
        }
    }
    return result.toList()
}
