package com.pova.ui.data

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.Display

private val cameraRelease = Regex("""(?i)(?<![a-z0-9])(?:hd[ ._-]?)?(?:cam(?:rip)?|telesync|ts)(?![a-z0-9])""")
// An add-on can append file size, language or quality after the file name.
private val transportSuffix = Regex("""(?i)\.ts(?=$|[\s\[\](){}|,;?&#])""")
internal fun cameraCopy(name: String, title: String): Boolean = sequenceOf(name, title).any {
    cameraRelease.containsMatchIn(transportSuffix.replace(it, " "))
}

internal data class StreamRules(
    val enabled: Boolean = true,
    val mobile: String = "1080p",
    val wifi: String = "Highest",
    val cached: Boolean = true,
    val hideCam: Boolean = true,
    val picture: String = "Auto"
) {
    companion object {
        val qualities = listOf("Highest", "1080p", "720p")
        val pictures = listOf("Auto", "HDR", "Dolby Vision", "SDR")
        fun read(storage: PovaStorage) = StreamRules(
            storage.getBool("smart_sources", true),
            storage.getString("mobile_quality", "1080p").takeIf { it in qualities } ?: "1080p",
            storage.getString("wifi_quality", "Highest").takeIf { it in qualities } ?: "Highest",
            storage.getBool("cached_first", true), storage.getBool("hide_cam", true),
            storage.getString("picture_pref", "Auto").takeIf { it in pictures } ?: "Auto"
        )
    }
    fun save(storage: PovaStorage) {
        storage.saveBool("smart_sources", enabled)
        storage.saveString("mobile_quality", mobile)
        storage.saveString("wifi_quality", wifi)
        storage.saveBool("cached_first", cached)
        storage.saveBool("hide_cam", hideCam)
        storage.saveString("picture_pref", picture)
    }
}

internal data class StreamDevice(val mobile: Boolean, val hdr: Boolean, val dolby: Boolean) {
    companion object {
        @Suppress("DEPRECATION")
        fun from(manager: ConnectivityManager?, display: Display?): StreamDevice {
            val cellular = runCatching { manager?.getNetworkCapabilities(manager.activeNetwork)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true }.getOrDefault(false)
            val modes = runCatching { display?.hdrCapabilities?.supportedHdrTypes?.toSet() }.getOrNull().orEmpty()
            return StreamDevice(cellular, Display.HdrCapabilities.HDR_TYPE_HDR10 in modes,
                Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in modes)
        }
    }
}

// Lower wins. Prefer an identified compatible format, then the selected resolution.
// Unknown formats stay available. Equal scores keep the provider's order.
internal fun StreamRules.rank(facts: SourceFacts, device: StreamDevice): Int {
    if (!enabled) return 0
    val quality = if (device.mobile) mobile else wifi
    val target = when (quality) { "720p" -> 2; "1080p" -> 1; else -> 0 }
    val tier = facts.quality.ordinal
    val distance = when {
        facts.quality == SourceQuality.UNKNOWN -> 5
        tier >= target -> tier - target
        else -> 3 + (target - tier) - 1
    }
    val dv = facts.badges.any { it.name == "Dolby Vision" }
    val hdr = facts.badges.any { it.name.startsWith("HDR") }
    val supported = dv && device.dolby || hdr && device.hdr
    val avoid = (dv || hdr) && (!supported || picture == "SDR")
    val preferred = when (picture) {
        "Dolby Vision" -> dv && device.dolby
        "HDR" -> hdr && device.hdr
        "Auto" -> supported
        else -> false
    }
    return (if (avoid) 100 else 0) + distance * 10 +
        (if (cached && !facts.cached) 2 else 0) + (if (preferred) 0 else 1)
}
