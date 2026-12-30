package com.pova.ui.model

internal val seekIntervals = listOf(5, 10, 15, 30)
internal fun seekSeconds(value: String) = value.toIntOrNull()?.takeIf { it in seekIntervals } ?: 10

internal fun holdAllowed(enabled: Boolean, locked: Boolean, live: Boolean, casting: Boolean) =
    enabled && !locked && !live && !casting
