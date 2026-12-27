package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DownloadEntity
import com.example.data.FormatUtils
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumBorderGlow
import com.example.ui.theme.QuantumObsidian
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumSurfaceElevated
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary

@Composable
fun RefreshLinkDialog(
    target: DownloadEntity,
    onSubmit: (newUrl: String, cookie: String?, userAgent: String?, referer: String?) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var newUrl by remember(target.id) { mutableStateOf("") }
    var showHeaders by remember(target.id) { mutableStateOf(false) }
    var cookie by remember(target.id) { mutableStateOf(target.cookieHeader.orEmpty()) }
    var userAgent by remember(target.id) { mutableStateOf(target.userAgentHeader.orEmpty()) }
    var referer by remember(target.id) { mutableStateOf(target.refererHeader.orEmpty()) }

    val trimmedUrl = newUrl.trim()
    val isValidUrl = trimmedUrl.startsWith("http://", ignoreCase = true) ||
        trimmedUrl.startsWith("https://", ignoreCase = true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(QuantumSurface)
                .border(1.dp, QuantumBorderGlow, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(QuantumSurfaceElevated)
                            .border(1.dp, QuantumBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Refresh Expired Link",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = QuantumTextPrimary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("refresh_link_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_dialog),
                        tint = QuantumTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(QuantumSurfaceElevated)
                    .border(1.dp, QuantumBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = target.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = QuantumTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Keeps ${FormatUtils.formatBytes(target.downloadedBytes)} already downloaded and resumes seamlessly from the saved byte offset.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                    color = NeonEmerald
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = newUrl,
                onValueChange = { newUrl = it },
                label = { Text("New direct download URL") },
                placeholder = { Text("https://...") },
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                            if (!clip.isNullOrBlank()) newUrl = clip
                        },
                        modifier = Modifier.testTag("refresh_link_paste_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = stringResource(R.string.cd_paste_url),
                            tint = NeonCyan,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = QuantumSurfaceElevated,
                    unfocusedContainerColor = QuantumSurfaceElevated,
                    focusedBorderColor = QuantumBorderGlow,
                    unfocusedBorderColor = QuantumBorder,
                    focusedTextColor = QuantumTextPrimary,
                    unfocusedTextColor = QuantumTextPrimary,
                    focusedLabelColor = ElectricVioletSoft,
                    unfocusedLabelColor = QuantumTextMuted,
                    cursorColor = ElectricVioletSoft
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("refresh_link_url_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showHeaders = !showHeaders }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Optional Refreshed Headers (Cookie / Referer / UA)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = ElectricVioletSoft
                )
                Icon(
                    imageVector = if (showHeaders) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = ElectricVioletSoft,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = showHeaders) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(modifier = Modifier.height(4.dp))
                    CompactHeaderField("Cookie", cookie) { cookie = it }
                    CompactHeaderField("Referer", referer) { referer = it }
                    CompactHeaderField("User-Agent", userAgent) { userAgent = it }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = {
                    val browserTarget = target.refererHeader?.takeIf { it.startsWith("http") }
                        ?: target.url
                    onOpenInBrowser(browserTarget)
                },
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, QuantumBorderGlow),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("refresh_link_open_browser_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = QuantumTextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Open in Browser to Grab New Link",
                    style = MaterialTheme.typography.labelLarge,
                    color = QuantumTextPrimary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = {
                    onSubmit(
                        trimmedUrl,
                        cookie.trim().ifBlank { null },
                        userAgent.trim().ifBlank { null },
                        referer.trim().ifBlank { null }
                    )
                },
                enabled = isValidUrl,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = QuantumTextPrimary,
                    disabledContainerColor = QuantumSurfaceElevated,
                    disabledContentColor = QuantumTextMuted
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("refresh_link_submit_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Resume From Saved Progress",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun CompactHeaderField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = QuantumSurfaceElevated,
            unfocusedContainerColor = QuantumSurfaceElevated,
            focusedBorderColor = QuantumBorderGlow,
            unfocusedBorderColor = QuantumBorder,
            focusedTextColor = QuantumTextPrimary,
            unfocusedTextColor = QuantumTextPrimary,
            focusedLabelColor = ElectricVioletSoft,
            unfocusedLabelColor = QuantumTextMuted,
            cursorColor = ElectricVioletSoft
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
