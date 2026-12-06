/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.windows.platform

import com.sun.jna.Native
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window

/** What Voxelium asks of Windows itself. Every call is a no-op on other systems. */
object WindowsSystem {
    val isWindows: Boolean = System.getProperty("os.name").startsWith("Windows")

    private interface Dwm : StdCallLibrary {
        fun DwmSetWindowAttribute(hwnd: WinDef.HWND, attribute: Int, value: IntByReference, size: Int): Int
    }

    private interface User32 : StdCallLibrary {
        fun SystemParametersInfoW(action: Int, param: Int, value: IntByReference, winIni: Int): Boolean
    }

    private val dwm by lazy { runCatching { Native.load("dwmapi", Dwm::class.java) }.getOrNull() }
    private val user32 by lazy { runCatching { Native.load("user32", User32::class.java) }.getOrNull() }

    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
    private const val DWMWA_CAPTION_COLOR = 35
    private const val DWMWA_TEXT_COLOR = 36
    private const val DWMWCP_ROUND = 2
    private const val SPI_GETCLIENTAREAANIMATION = 0x1042

    /**
     * Gives the window's own title bar Voxelium's colours, like the Mac's unified toolbar.
     * Windows 11 colours the caption; Windows 10 gets at least the dark title bar.
     * `rgb` values are 0xRRGGBB.
     */
    fun styleTitleBar(window: Window, dark: Boolean, captionRgb: Long, textRgb: Long) {
        if (!isWindows) return
        val dwm = dwm ?: return
        val hwnd = WinDef.HWND(Native.getComponentPointer(window) ?: return)
        fun set(attribute: Int, value: Int) {
            runCatching { dwm.DwmSetWindowAttribute(hwnd, attribute, IntByReference(value), 4) }
        }
        set(DWMWA_USE_IMMERSIVE_DARK_MODE, if (dark) 1 else 0)
        set(DWMWA_WINDOW_CORNER_PREFERENCE, DWMWCP_ROUND)
        set(DWMWA_CAPTION_COLOR, colorRef(captionRgb))
        set(DWMWA_TEXT_COLOR, colorRef(textRgb))
    }

    /** Windows' Settings → Accessibility → Visual effects → Animation effects (on by default). */
    fun animationEffectsOn(): Boolean {
        if (!isWindows) return true
        val user32 = user32 ?: return true
        val on = IntByReference(1)
        return runCatching { user32.SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, on, 0) && on.value != 0 }
            .getOrDefault(true)
    }

    /** COLORREF is 0x00BBGGRR. */
    private fun colorRef(rgb: Long): Int {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        return ((b shl 16) or (g shl 8) or r).toInt()
    }
}
