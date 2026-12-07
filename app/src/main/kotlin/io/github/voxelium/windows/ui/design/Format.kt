/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The Mac's formatters: ByteCountFormatter (.file), compact numbers, medium dates.
 */

package io.github.voxelium.windows.ui.design

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Format {
    /** "12 KB", "4.5 MB", "1.2 GB" (decimal units, as Explorer's and the Mac's file sizes). */
    fun fileSize(bytes: Long): String {
        if (bytes < 1000) return if (bytes == 0L) "Zero KB" else "$bytes bytes"
        val units = listOf("KB", "MB", "GB", "TB")
        var v = bytes / 1000.0
        var i = 0
        while (v >= 1000 && i < units.lastIndex) { v /= 1000; i++ }
        return if (i == 0 || v >= 100) "${v.toLong()} ${units[i]}" else "%.1f %s".format(Locale.US, v, units[i])
    }

    /** "1.2M", "34K", "980". */
    fun compact(n: Long): String = when {
        n >= 1_000_000_000 -> trim(n / 1e9) + "B"
        n >= 1_000_000 -> trim(n / 1e6) + "M"
        n >= 1_000 -> trim(n / 1e3) + "K"
        else -> n.toString()
    }

    private fun trim(v: Double) = if (v >= 100) v.toLong().toString() else "%.1f".format(Locale.US, v).removeSuffix(".0")

    private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault())

    /** "7 Dec 2026, 15:04" in the PC's own format. */
    fun dateTime(i: Instant): String = dateTime.format(i)
}
