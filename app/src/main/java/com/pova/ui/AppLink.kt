package com.pova.ui

import android.content.Context
import android.content.Intent
import android.net.Uri

/** A place in the app that a widget, icon shortcut or notification opens. */
sealed interface AppLink {
    data object Search : AppLink
    data object Downloads : AppLink
    /** A saved or started title's page. */
    data class Open(val type: String, val id: String) : AppLink
    /** Carry on with a title from Continue Watching. */
    data class Resume(val type: String, val id: String) : AppLink

    fun intent(context: Context): Intent = Intent(Intent.ACTION_VIEW, uri(), context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    // The address keeps one title's intent apart from another's.
    private fun uri(): Uri = when (this) {
        Search -> Uri.parse("pova://search")
        Downloads -> Uri.parse("pova://downloads")
        is Open -> title("open", type, id)
        is Resume -> title("resume", type, id)
    }

    private fun title(host: String, type: String, id: String) =
        Uri.Builder().scheme("pova").authority(host).appendPath(type).appendPath(id).build()

    companion object {
        fun from(intent: Intent?): AppLink? {
            val uri = intent?.data?.takeIf { it.scheme == "pova" } ?: return null
            val (type, id) = uri.pathSegments.let { it.getOrNull(0) to it.getOrNull(1) }
            return when (uri.host) {
                "search" -> Search
                "downloads" -> Downloads
                "open" -> if (type != null && id != null) Open(type, id) else null
                "resume" -> if (type != null && id != null) Resume(type, id) else null
                else -> null
            }
        }
    }
}
