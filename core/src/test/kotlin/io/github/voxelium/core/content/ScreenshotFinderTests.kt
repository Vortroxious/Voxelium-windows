/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Tests/LauncherCoreTests/ScreenshotFinderTests.swift.
 */

package io.github.voxelium.core.content

import io.github.voxelium.core.TempDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ScreenshotFinderTests {
    private fun put(path: String, base: File, ageSeconds: Long): File {
        val f = File(base, path)
        f.parentFile.mkdirs()
        f.writeText("png")
        f.setLastModified(System.currentTimeMillis() - ageSeconds * 1000)
        return f
    }

    @Test
    fun theNewestScreenshotWinsAndOtherFilesAreIgnored() = TempDir().use { tmp ->
        put("screenshots/2026-12-01_10.00.00.png", tmp.dir, 300)
        val newest = put("screenshots/2026-12-05_21.00.00.png", tmp.dir, 10)
        put("screenshots/notes.txt", tmp.dir, 1)
        put("screenshots/.hidden.png", tmp.dir, 1)
        File(tmp.dir, "screenshots/folder.png").mkdirs()
        val found = ScreenshotFinder(tmp.dir).latestScreenshot()
        assertEquals(newest.name, found?.file?.name)
        assertEquals(ScreenshotFinder.Kind.SCREENSHOT, found?.kind)
    }

    @Test
    fun aMissingFolderFindsNothing() = TempDir().use { tmp ->
        val finder = ScreenshotFinder(File(tmp.dir, "nothing-here"))
        assertNull(finder.latestScreenshot())
        assertNull(finder.latestWorldIcon())
        assertNull(ScreenshotFinder.backdrop(null, emptyList()))
    }

    @Test
    fun theWorldPlayedLastGivesItsIcon() = TempDir().use { tmp ->
        put("saves/Old/icon.png", tmp.dir, 500)
        put("saves/Recent/icon.png", tmp.dir, 5)
        File(tmp.dir, "saves/NoIcon").mkdirs()
        val found = ScreenshotFinder(tmp.dir).latestWorldIcon()
        assertEquals("Recent", found?.file?.parentFile?.name)
        assertEquals(ScreenshotFinder.Kind.WORLD_ICON, found?.kind)
    }

    @Test
    fun theBackdropPrefersTheChosenFolderThenTheNewestScreenshotAnywhere() = TempDir().use { tmp ->
        val chosen = File(tmp.dir, "chosen")
        val other = File(tmp.dir, "other")
        val third = File(tmp.dir, "third")
        put("saves/World/icon.png", chosen, 1)
        put("screenshots/a.png", other, 100)
        val newer = put("screenshots/b.png", third, 50)
        // A screenshot anywhere beats the chosen folder's world icon.
        assertEquals(newer.canonicalPath, ScreenshotFinder.backdrop(chosen, listOf(other, third, chosen))?.file?.canonicalPath)
        // The chosen folder's own screenshot beats newer ones elsewhere.
        val own = put("screenshots/own.png", chosen, 1000)
        assertEquals(own.canonicalPath, ScreenshotFinder.backdrop(chosen, listOf(other, third))?.file?.canonicalPath)
        // Without any screenshot, the chosen folder's world icon comes first.
        val bare = File(tmp.dir, "bare")
        val icon = put("saves/Mine/icon.png", bare, 900)
        put("saves/Theirs/icon.png", File(tmp.dir, "bare2"), 1)
        assertEquals(icon.canonicalPath, ScreenshotFinder.backdrop(bare, listOf(File(tmp.dir, "bare2")))?.file?.canonicalPath)
    }
}
