/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Settings → Diagnostics: this PC (the Mac's MacInfo).
 */

package io.github.voxelium.windows.platform

import java.lang.management.ManagementFactory
import java.util.concurrent.TimeUnit

object MachineInfo {
    private val isWindows = System.getProperty("os.name").startsWith("Windows")

    val system: String get() = "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})"

    /** "AMD Ryzen 7 5800X" on Windows (from the registry's processor name), else the processor identifier. */
    val processor: String by lazy {
        (if (isWindows) {
            runCatching {
                com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(
                    com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE,
                    "HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", "ProcessorNameString",
                ).trim()
            }.getOrNull()
        } else null)
            ?: System.getenv("PROCESSOR_IDENTIFIER")
            ?: "${Runtime.getRuntime().availableProcessors()} cores (${System.getProperty("os.arch")})"
    }

    /** Installed memory in bytes. */
    val memoryBytes: Long
        get() = (ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean)?.totalMemorySize ?: 0L

    /**
     * The graphics cards and their driver versions, from Windows (Win32_VideoController). Slow
     * (PowerShell starts), so call it off the UI thread. Null when not on Windows.
     */
    fun graphics(): List<String>? {
        if (!isWindows) return null
        return runCatching {
            val p = ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                "Get-CimInstance Win32_VideoController | ForEach-Object { \$_.Name + ' (driver ' + \$_.DriverVersion + ')' }",
            ).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            if (!p.waitFor(15, TimeUnit.SECONDS)) { p.destroyForcibly(); return null }
            out.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }.getOrNull()
    }

    fun formatBytes(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024 * 1024)
        return if (gb >= 1) "%.0f GB".format(gb) else "${bytes / (1024 * 1024)} MB"
    }
}
