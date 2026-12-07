/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Accounts/AccountsView.swift): who you play as. The
 * Microsoft account, signed in on Microsoft's own page in the browser, with the tokens encrypted
 * for this Windows user (DPAPI) instead of the Mac's Keychain. Microsoft accounts only.
 *
 * Windows' extra step: without an embedded browser, Live sign-in ends on a blank Microsoft page
 * whose address carries the sign-in code, and the player pastes that address here.
 */

package io.github.voxelium.windows.ui.accounts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.voxelium.windows.model.AccountModel
import io.github.voxelium.windows.platform.Desktop
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.AlertButton
import io.github.voxelium.windows.ui.design.Banner
import io.github.voxelium.windows.ui.design.BannerKind
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.OutlineButton
import io.github.voxelium.windows.ui.design.PageColumn
import io.github.voxelium.windows.ui.design.PageHeader
import io.github.voxelium.windows.ui.design.PrimaryButton
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXAlert
import io.github.voxelium.windows.ui.design.VXTextField
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxPressable
import io.github.voxelium.windows.ui.design.vxShake
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val expiryFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(ZoneId.systemDefault())

@Composable
fun AccountsPage() {
    val accounts = LocalApp.current.accounts
    val c = VX.colors
    var confirmSignOut by remember { mutableStateOf(false) }
    val acc = accounts.account
    PageColumn {
        pageItem { PageHeader("Accounts") }
        pageItem { SectionLabel("Play as") }
        pageItem {
            if (acc != null) AccountRow(acc.username, "Microsoft · single-player, servers and Realms")
            else Text("Sign in with the Microsoft account that owns Minecraft: Java Edition to play.", style = VXType.body, color = c.onSurfaceVariant)
        }
        pageItem { SectionLabel("Microsoft account", Modifier.padding(top = 8.dp)) }
        pageItem {
            if (acc != null) {
                Column(
                    Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(VX.Radius.medium)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Labeled("Signed in as", acc.username)
                    Labeled("Sign-in valid until", expiryFormat.format(acc.minecraftTokenExpiry))
                    Text("Voxelium renews the sign-in by itself while you're online.", style = VXType.caption, color = c.onSurfaceVariant)
                    OutlineButton("Sign out", tint = c.error, height = 40.dp) { confirmSignOut = true }
                }
            } else SignInCard(accounts)
        }
    }
    if (confirmSignOut) {
        VXAlert(
            "Sign out of ${acc?.username ?: "Microsoft"}?",
            "Voxelium forgets this account's sign-in. Your worlds and versions stay. You need to sign in again to play.",
            listOf(
                AlertButton("Sign out", destructive = true) { confirmSignOut = false; accounts.signOut() },
                AlertButton("Cancel", cancel = true) { confirmSignOut = false },
            ),
            onDismiss = { confirmSignOut = false },
        )
    }
}

/** The Mac's LabeledContent: label on the left, value on the right. */
@Composable
private fun Labeled(label: String, value: String) {
    val c = VX.colors
    Row {
        Text(label, style = VXType.body, color = c.onSurface)
        Spacer(Modifier.weight(1f))
        Text(value, style = VXType.body, color = c.onSurfaceVariant)
    }
}

/** One account to play as, checked when it's the one Play uses. */
@Composable
private fun AccountRow(title: String, detail: String) {
    val c = VX.colors
    RowCard(selected = true) {
        Box(Modifier.size(40.dp).background(c.secondaryContainer, RoundedCornerShape(VX.Radius.small)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Key, null, tint = c.onSecondaryContainer, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = VXType.headline, color = c.onSurface, maxLines = 1)
            Text(detail, style = VXType.caption, color = c.onPrimaryContainer, maxLines = 1)
        }
        Icon(Icons.Filled.Check, null, tint = c.primary, modifier = Modifier.size(18.dp))
    }
}

/** Microsoft sign-in: the button, then each step of it. Each step fades into the next; a failure shakes once. */
@Composable
private fun SignInCard(accounts: AccountModel) {
    val c = VX.colors
    val app = LocalApp.current
    val clipboard = LocalClipboardManager.current
    val state = accounts.signIn
    val card = Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(VX.Radius.medium)).padding(14.dp)
    val cancel: @Composable () -> Unit = {
        Text("Cancel", style = VXType.label, color = c.onSurface, modifier = Modifier.vxPressable({ accounts.cancelSignIn() }))
    }
    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = { fadeIn(Motion.content()) togetherWith fadeOut(Motion.content()) },
    ) { s ->
        when (s) {
            AccountModel.SignIn.Idle -> Column(card, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "The account must own Minecraft: Java Edition. You sign in on Microsoft's own page; Voxelium never sees your password, and the sign-in is kept encrypted for your Windows account.",
                    style = VXType.caption, color = c.onSurfaceVariant,
                )
                PrimaryButton("Sign in with Microsoft", height = 48.dp, leading = Icons.Outlined.PersonAddAlt) { accounts.startSignIn { Desktop.browse(it) } }
            }
            is AccountModel.SignIn.Working -> Banner(BannerKind.Progress, s.text) { cancel() }
            AccountModel.SignIn.InWindow -> Column(card, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = c.primary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Text("Sign in in the Microsoft window", style = VXType.headline, color = c.onSurface)
                }
                Text(
                    "Microsoft's sign-in page opened in a window of its own. Sign in there; Voxelium finishes by itself and closes the window.",
                    style = VXType.caption, color = c.onSurfaceVariant,
                )
                cancel()
            }
            AccountModel.SignIn.WaitingForAddress -> {
                var address by remember { mutableStateOf("") }
                Column(card, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Finish signing in", style = VXType.headline, color = c.onSurface)
                    Text(
                        "Microsoft's page opened in your browser. After you sign in, the browser may ask to open an app or keep loading: copy the whole address from the address bar and paste it here. Installing Microsoft Edge or Google Chrome lets Voxelium finish by itself.",
                        style = VXType.caption, color = c.onSurfaceVariant,
                    )
                    VXTextField(address, { address = it }, "ms-xal-00000000402b5328://auth/?code=…", description = "The address after signing in", monospaced = true)
                    PrimaryButton("Finish sign-in", height = 48.dp, enabled = address.isNotBlank()) { accounts.submitAddress(address) }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Open the page again", style = VXType.label, color = c.primary,
                            modifier = Modifier.vxPressable({ accounts.startSignIn { Desktop.browse(it) } }))
                        cancel()
                    }
                }
            }
            is AccountModel.SignIn.WaitingForCode -> Column(card, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val host = runCatching { java.net.URI(s.code.verificationUrl).host }.getOrNull() ?: "microsoft.com/link"
                Text("Enter this code at $host", style = VXType.body, color = c.onSurface)
                SelectionContainer {
                    Text(s.code.userCode, style = VXType.largeTitle.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 30.sp), color = c.primary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 1.5.dp, modifier = Modifier.size(12.dp))
                    Text("Waiting for you to approve…", style = VXType.caption, color = c.onSurfaceVariant)
                }
                PrimaryButton("Copy code and open the page", height = 48.dp, leading = Icons.Outlined.OpenInBrowser) {
                    clipboard.setText(AnnotatedString(s.code.userCode))
                    app.toasts.show("Code copied: paste it on Microsoft's page")
                    Desktop.browse(s.code.verificationUrl)
                }
                cancel()
            }
            is AccountModel.SignIn.Failed -> Box(Modifier.vxShake(s.message)) {
                Banner(BannerKind.Error, "Sign-in didn't work", s.message) {
                    Text("Try again", style = VXType.label, color = c.onSurface, modifier = Modifier.vxPressable({ accounts.startSignIn { Desktop.browse(it) } }))
                }
            }
        }
    }
}
