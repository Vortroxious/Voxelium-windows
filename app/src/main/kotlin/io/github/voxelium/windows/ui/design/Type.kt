/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Voxelium for Mac's type scale (Font.vxLargeTitle … vxBadge in VoxeliumTheme.swift) on Inter,
 * the closest open font to the Mac's SF Pro. Sizes are the macOS text styles' point sizes.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp

object VXType {
    /** Inter 4.1 (SIL Open Font Licence), bundled in resources/font. */
    val inter: FontFamily by lazy {
        fun font(file: String, weight: FontWeight) = Font(
            identity = "inter-$file",
            data = VXType::class.java.getResourceAsStream("/font/$file.ttf")!!.use { it.readBytes() },
            weight = weight,
        )
        FontFamily(
            font("inter_regular", FontWeight.Normal),
            font("inter_medium", FontWeight.Medium),
            font("inter_semibold", FontWeight.SemiBold),
            font("inter_bold", FontWeight.Bold),
            font("inter_extrabold", FontWeight.ExtraBold),
            font("inter_black", FontWeight.Black),
        )
    }

    private fun style(size: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = inter, fontSize = size.sp, fontWeight = weight)

    /** largeTitle, heavy: page titles. */
    val largeTitle by lazy { style(26, FontWeight.ExtraBold) }
    /** title2, heavy. */
    val title by lazy { style(17, FontWeight.ExtraBold) }
    /** title3, heavy. */
    val titleSmall by lazy { style(15, FontWeight.ExtraBold) }
    /** headline, bold: row titles, sidebar entries. */
    val headline by lazy { style(13, FontWeight.Bold) }
    /** body. */
    val bodyLarge by lazy { style(13) }
    /** subheadline: Voxelium's body text. */
    val body by lazy { style(11) }
    /** subheadline, semibold (banner titles). */
    val bodyStrong by lazy { style(11, FontWeight.SemiBold) }
    /** subheadline, bold (outline buttons). */
    val bodyBold by lazy { style(11, FontWeight.Bold) }
    /** caption. */
    val caption by lazy { style(10) }
    /** footnote, bold: section labels, selected chips. */
    val label by lazy { style(10, FontWeight.Bold) }
    /** footnote, semibold: chips. */
    val chip by lazy { style(10, FontWeight.SemiBold) }
    /** caption2, heavy: loader badges. */
    val badge by lazy { style(10, FontWeight.ExtraBold) }
    /** headline, heavy: the primary button. */
    val button by lazy { style(13, FontWeight.ExtraBold) }
}
