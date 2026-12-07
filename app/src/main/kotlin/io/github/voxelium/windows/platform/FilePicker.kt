/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The Mac's .fileImporter and save panel: Windows' own Open and Save dialogs (java.awt.FileDialog
 * is the native common dialog on Windows), and a chooser that takes folders too, for worlds.
 */

package io.github.voxelium.windows.platform

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter

object FilePicker {
    private val isWindows = System.getProperty("os.name").startsWith("Windows")

    /** Files to open, filtered to [extensions] (without dots). Empty when cancelled. */
    fun openFiles(title: String, extensions: List<String>, multiple: Boolean = true): List<File> {
        val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
        d.isMultipleMode = multiple
        // Windows' dialog takes a pattern as its file name; the filter is for the Mac and Linux.
        if (isWindows) d.file = extensions.joinToString(";") { "*.$it" }
        d.setFilenameFilter { _, name -> extensions.any { name.lowercase().endsWith(".$it") } }
        d.isVisible = true
        return d.files.toList()
    }

    /** Where to save a file, suggesting [name]. Null when cancelled. */
    fun saveFile(title: String, name: String): File? {
        val d = FileDialog(null as Frame?, title, FileDialog.SAVE)
        d.file = name
        d.isVisible = true
        val chosen = d.file ?: return null
        return File(d.directory, chosen)
    }

    /** Folders or [extensions] files (worlds come as either). Empty when cancelled. */
    fun openFilesOrFolders(title: String, description: String, extensions: List<String>): List<File> {
        lookAndFeel
        val chooser = JFileChooser()
        chooser.dialogTitle = title
        chooser.fileSelectionMode = JFileChooser.FILES_AND_DIRECTORIES
        chooser.isMultiSelectionEnabled = true
        chooser.fileFilter = FileNameExtensionFilter(description, *extensions.toTypedArray())
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFiles.toList() else emptyList()
    }

    /** The chooser in Windows' own look. */
    private val lookAndFeel by lazy { runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) } }
}
