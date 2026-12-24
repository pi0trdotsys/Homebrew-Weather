package dev.pi0trdotsys.homebrewweather.widget

/**
 * Noon UTC on 17 December 2026, first quarter: neither a full nor a new moon. Widget content says when the moon is full
 * or new, so a test that let it read the real clock failed for about two days around each (on 24 December 2026, 14 did).
 */
const val ORDINARY_DAY_MS = 1_797_508_800_000L
