/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Browse/ModrinthBrowseView.swift: HitRow,
 * FadingIcon): the pieces Modrinth, CurseForge and modpack browsing share.
 */

package io.github.voxelium.windows.ui.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.content.ContentKind
import io.github.voxelium.windows.ui.design.Format
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXTextField
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.motionEnabled
import io.github.voxelium.windows.ui.design.vxPressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

enum class BrowseSource { Modrinth, CurseForge }

/** Browse pushed over a version page: where, and for which tab. */
data class BrowseTarget(val source: BrowseSource, val kind: ContentKind)

const val OFFLINE_TEXT = "No internet connection. Please turn on your internet and try again."

/** One search result (Modrinth or CurseForge): icon, title, summary, author, downloads. */
@Composable
fun HitRow(title: String, description: String, author: String?, downloads: Long, iconUrl: String?, installed: Boolean) {
    val c = VX.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        FadingIcon(iconUrl, 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = VXType.headline, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (installed) Text("Installed", style = VXType.badge, color = c.primary)
            }
            Text(description, style = VXType.caption, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(author?.let { "by $it" }, "${Format.compact(downloads)} downloads").joinToString(" · "),
                style = VXType.caption, color = c.onSurfaceVariant.copy(alpha = 0.85f),
            )
        }
    }
}

/** A result as a pressable card. */
@Composable
fun HitCard(onClick: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    RowCard(Modifier.vxPressable(onClick, scale = 0.98f, interaction = interaction), interaction = interaction) {
        Box(Modifier.weight(1f)) { content() }
    }
}

/** Pictures from the web, kept for the session (the Mac's URLCache). */
object IconCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 400
    }
    private val client by lazy {
        HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build()
    }

    fun cached(url: String): ImageBitmap? = synchronized(cache) { cache[url] }

    suspend fun load(url: String): ImageBitmap? = cached(url) ?: withContext(Dispatchers.IO) {
        runCatching {
            val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(15)).header("User-Agent", "Voxelium-Windows").build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
            val bytes = response.body()
            if (response.statusCode() != 200 || bytes.size > (4 shl 20)) null
            else SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
        }.getOrNull()?.also { synchronized(cache) { cache[url] = it } }
    }
}

/** A project's icon from the web: a placeholder box, then the picture fading in (one already in the cache shows at once). */
@Composable
fun FadingIcon(url: String?, size: Dp = 44.dp) {
    val c = VX.colors
    val motion = motionEnabled
    val first = remember(url) { url?.let { IconCache.cached(it) } }
    var image by remember(url) { mutableStateOf(first) }
    val alpha = remember(url) { Animatable(if (first != null) 1f else 0f) }
    LaunchedEffect(url) {
        if (image == null && url != null) {
            image = IconCache.load(url)
            if (image != null) alpha.animateTo(1f, if (motion) Motion.content() else Motion.reduced())
        }
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(VX.Radius.small)).background(c.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (image == null || alpha.value < 1f) Icon(Icons.Outlined.Inventory2, null, tint = c.onSurfaceVariant, modifier = Modifier.size(size * 0.42f))
        image?.let { Image(it, null, Modifier.fillMaxSize().alpha(alpha.value), contentScale = ContentScale.Fit) }
    }
}

/** The Mac's .searchable field: searches when Enter is pressed (or the field is cleared). */
@Composable
fun SearchField(query: String, onQuery: (String) -> Unit, placeholder: String, onSearch: () -> Unit) {
    val c = VX.colors
    VXTextField(
        query, onQuery, placeholder,
        modifier = Modifier.onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) { onSearch(); true } else false
        },
        description = placeholder,
        leading = { Icon(Icons.Filled.Search, null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp)) },
        trailing = if (query.isEmpty()) null else ({
            Icon(Icons.Filled.Cancel, "Clear search", tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp).vxPressable({ onQuery(""); onSearch() }))
        }),
        surface = true,
    )
}

/** "Load more" under the results, or its spinner. */
@Composable
fun LoadMore(loading: Boolean, onLoad: () -> Unit) {
    val c = VX.colors
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 1.5.dp, modifier = Modifier.size(12.dp))
                Text("Loading more…", style = VXType.bodyLarge, color = c.onSurfaceVariant)
            }
        } else {
            Text("Load more", style = VXType.bodyBold, color = c.primary, modifier = Modifier.vxPressable(onLoad).padding(8.dp))
        }
    }
}

/** A spinner with a line of text ("Loading versions…"). */
@Composable
fun Working(text: String) {
    val c = VX.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
        Text(text, style = VXType.bodyLarge, color = c.onSurface)
    }
}

/** A small icon and a line of text in one colour (the Mac's Label). */
@Composable
fun IconLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp).padding(top = 1.dp))
        Text(text, style = VXType.bodyLarge, color = color)
    }
}

/** A thin progress bar. */
@Composable
fun ProgressBar(fraction: Float) {
    val c = VX.colors
    Box(Modifier.fillMaxWidth().height(4.dp).background(c.surfaceHighest, CircleShape)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).background(c.primary, CircleShape))
    }
}
