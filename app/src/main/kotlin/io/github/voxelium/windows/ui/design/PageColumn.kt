/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A page's scrolling list, its content centred at the Mac's 720 dp with the 32 dp page margin
 * (the Mac's `ScrollView { LazyVStack }.frame(maxWidth: 720)`).
 */
@Composable
fun PageColumn(
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    state: LazyListState = rememberLazyListState(),
    top: Dp = 20.dp,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(start = VX.pageMargin, end = VX.pageMargin, top = top, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(spacing),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** One item of a [PageColumn], at the content width. */
fun LazyListScope.pageItem(key: Any? = null, extraBelow: Dp = 0.dp, content: @Composable LazyItemScope.() -> Unit) {
    item(key) { Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().padding(bottom = extraBelow)) { content() } }
}
