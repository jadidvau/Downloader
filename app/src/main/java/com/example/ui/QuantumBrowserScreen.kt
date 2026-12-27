package com.example.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.FormatUtils
import com.example.engine.DownloadRequestHeaders
import com.example.engine.VideoResolver
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumBorderGlow
import com.example.ui.theme.QuantumCoral
import com.example.ui.theme.QuantumObsidian
import com.example.ui.theme.QuantumObsidianDeep
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumSurfaceElevated
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary
import kotlinx.coroutines.delay
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

const val QUANTUM_BROWSER_HOME_URL = "https://www.google.com"

private const val FALLBACK_CHROME_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private val KNOWN_AD_KEYWORDS = listOf(
    "luugy",
    "popads",
    "popunder",
    "popcash",
    "propellerads",
    "adsterra",
    "doubleclick",
    "googlesyndication",
    "googleadservices",
    "clickadu",
    "exoclick",
    "monetag",
    "syndication",
    "adservice",
    "adnxs",
    "hilltopads",
    "onclickalgo",
    "onclickmega",
    "onclicksuper",
    "pushwelcome",
    "pushub",
    "realsrv",
    "trafficjunky",
    "juicyads",
    "admaven",
    "ad-maven",
    "adcash",
    "alwingulla",
    "in-page-push",
    "highperformanceformat",
    "profitablegatecpm",
    "effectivegatecpm",
    "highcpmgate",
    "toprevenuegate",
    "pemsrv",
    "magsrv",
    "tsyndicate",
    "clksite",
    "clkmon"
)

private data class BlockedRedirectNotice(
    val url: String,
    val reason: String,
    val timestampMs: Long = System.currentTimeMillis()
)

private data class BrowserErrorState(
    val failedUrl: String,
    val errorCode: String,
    val message: String
)

/**
 * Turns user input into either a direct HTTP/HTTPS URL or a Google Search URL.
 */
fun resolveSmartBrowserInput(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isBlank()) return QUANTUM_BROWSER_HOME_URL
    if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        return trimmed
    }
    val looksLikeDomain = !trimmed.contains(' ') &&
        trimmed.contains('.') &&
        !trimmed.startsWith('.') &&
        !trimmed.endsWith('.')
    return if (looksLikeDomain) {
        "https://$trimmed"
    } else {
        val encoded = runCatching { URLEncoder.encode(trimmed, "UTF-8") }.getOrDefault(trimmed)
        "https://www.google.com/search?q=$encoded"
    }
}

/**
 * Produces a clean mobile Chrome User-Agent by stripping Android WebView markers (`; wv`, `Version/x.x`).
 */
private fun buildCleanChromeUserAgent(defaultUserAgent: String?): String {
    if (defaultUserAgent.isNullOrBlank()) return FALLBACK_CHROME_MOBILE_UA
    var cleaned = defaultUserAgent
        .replace("; wv", "", ignoreCase = true)
        .replace(";wv", "", ignoreCase = true)
        .replace(Regex("\\s*Version/\\d+(?:\\.\\d+)*"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
    if (!cleaned.contains("Chrome/", ignoreCase = true)) {
        return FALLBACK_CHROME_MOBILE_UA
    }
    if (!cleaned.contains("Mobile", ignoreCase = true)) {
        cleaned = "$cleaned Mobile"
    }
    return cleaned
}

/**
 * Matches only clearly known ad/pop-under networks and explicit `?rb=` ad-redirect params.
 * Unknown intermediate download-step domains are allowed so multi-step redirects work smoothly.
 */
private fun isKnownAdUrl(url: String): Boolean {
    if (url.isBlank()) return false
    val lowerUrl = url.lowercase(Locale.US)
    val parsed = runCatching { Uri.parse(url) }.getOrNull()
    val host = parsed?.host?.lowercase(Locale.US).orEmpty()
    val query = parsed?.encodedQuery?.lowercase(Locale.US).orEmpty()

    if (KNOWN_AD_KEYWORDS.any { keyword -> host.contains(keyword) || lowerUrl.contains(keyword) }) {
        return true
    }

    // Explicit ?rb= / &rb= ad-redirect parameter
    if (query.startsWith("rb=") || query.contains("&rb=") ||
        lowerUrl.contains("?rb=") || lowerUrl.contains("&rb=")
    ) {
        return true
    }

    return false
}

private fun formatWebErrorCode(error: WebResourceError?): String {
    val rawDesc = error?.description?.toString()?.trim().orEmpty()
    if (rawDesc.startsWith("net::", ignoreCase = true)) {
        return rawDesc.removePrefix("net::").removePrefix("NET::")
    }
    return when (error?.errorCode) {
        WebViewClient.ERROR_HOST_LOOKUP -> "ERR_NAME_NOT_RESOLVED"
        WebViewClient.ERROR_CONNECT -> "ERR_CONNECTION_REFUSED"
        WebViewClient.ERROR_TIMEOUT -> "ERR_CONNECTION_TIMED_OUT"
        WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "ERR_SSL_PROTOCOL_ERROR"
        WebViewClient.ERROR_IO -> "ERR_CONNECTION_RESET"
        WebViewClient.ERROR_BAD_URL -> "ERR_INVALID_URL"
        WebViewClient.ERROR_UNSUPPORTED_SCHEME -> "ERR_UNKNOWN_URL_SCHEME"
        WebViewClient.ERROR_REDIRECT_LOOP -> "ERR_TOO_MANY_REDIRECTS"
        WebViewClient.ERROR_AUTHENTICATION -> "ERR_PROXY_AUTH_FAILED"
        else -> if (rawDesc.isNotBlank()) rawDesc else "ERR_PAGE_LOAD_FAILED"
    }
}

private fun friendlyErrorMessage(errorCode: String): String {
    return when {
        errorCode.contains("NAME_NOT_RESOLVED", ignoreCase = true) ->
            "The site address couldn't be found. Check the URL or your internet connection."
        errorCode.contains("INTERNET_DISCONNECTED", ignoreCase = true) ->
            "You're offline right now. Turn on Wi-Fi or Mobile Data and retry."
        errorCode.contains("CONNECTION_REFUSED", ignoreCase = true) ->
            "The server refused the connection. It may be temporarily down or blocking access."
        errorCode.contains("TIMED_OUT", ignoreCase = true) ->
            "The server took too long to respond. Try reloading the page."
        errorCode.contains("SSL", ignoreCase = true) || errorCode.contains("CERT", ignoreCase = true) ->
            "Secure connection failed. The website's SSL certificate may be invalid."
        errorCode.contains("UNKNOWN_URL_SCHEME", ignoreCase = true) ->
            "This link tried to open an unsupported external app scheme."
        errorCode.contains("TOO_MANY_REDIRECTS", ignoreCase = true) ->
            "This page got stuck in a redirect loop. Try going back or toggling the Shield."
        else ->
            "We couldn't load this webpage. You can go back to your previous page or retry."
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun QuantumBrowserScreen(
    isActiveTab: Boolean,
    pendingUrl: String?,
    onPendingUrlConsumed: () -> Unit,
    onInterceptDownload: (url: String, fileName: String, headers: DownloadRequestHeaders) -> Unit,
    onGrabVideo: (String) -> Unit = {},
    onExitBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(QUANTUM_BROWSER_HOME_URL) }
    var addressInput by remember { mutableStateOf(QUANTUM_BROWSER_HOME_URL) }
    var isEditingAddress by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("Google") }

    // Ad & Redirect Shield state (ON by default)
    var adShieldEnabled by remember { mutableStateOf(true) }
    var blockedNotice by remember { mutableStateOf<BlockedRedirectNotice?>(null) }
    var blockedCount by remember { mutableIntStateOf(0) }
    val allowOnceUrls = remember { mutableSetOf<String>() }

    // Dark-mode main-frame error overlay state
    var pageError by remember { mutableStateOf<BrowserErrorState?>(null) }

    // Keep latest state references readable inside WebViewClient / WebChromeClient callbacks
    val latestAdShieldEnabled by rememberUpdatedState(adShieldEnabled)
    val latestCurrentUrl by rememberUpdatedState(currentUrl)
    val latestContext by rememberUpdatedState(context)
    val latestOnInterceptDownload by rememberUpdatedState(onInterceptDownload)

    // Auto-dismiss the subtle "Blocked redirect" pill after 6 seconds
    LaunchedEffect(blockedNotice?.timestampMs) {
        if (blockedNotice != null) {
            delay(6_000L)
            blockedNotice = null
        }
    }

    // Navigate back inside WebView history (or dismiss error overlay) before returning to Downloads tab
    BackHandler(enabled = isActiveTab) {
        val wv = webViewRef
        if (pageError != null) {
            pageError = null
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
            } else {
                currentUrl = QUANTUM_BROWSER_HOME_URL
                addressInput = QUANTUM_BROWSER_HOME_URL
                wv?.loadUrl(QUANTUM_BROWSER_HOME_URL)
            }
        } else if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onExitBrowser()
        }
    }

    // Consume external/HTML-redirected URLs seamlessly
    LaunchedEffect(pendingUrl, webViewRef) {
        val target = pendingUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        val resolved = resolveSmartBrowserInput(target)
        pageError = null
        blockedNotice = null
        currentUrl = resolved
        addressInput = resolved
        isEditingAddress = false
        wv.loadUrl(resolved)
        onPendingUrlConsumed()
    }

    // Flush persistent cookies whenever user leaves Browser tab or screen disposes
    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    val navigateToInput = {
        val target = resolveSmartBrowserInput(addressInput)
        keyboard?.hide()
        focusManager.clearFocus()
        pageError = null
        blockedNotice = null
        isEditingAddress = false
        currentUrl = target
        addressInput = target
        webViewRef?.loadUrl(target)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(QuantumObsidian)
    ) {
        // Browser Top Control Bar: Smart URL / Google Search + Shield & Interceptor Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(QuantumSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = {
                        isEditingAddress = true
                        addressInput = it
                    },
                    placeholder = {
                        Text(
                            text = "Search Google or enter URL...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = QuantumTextMuted,
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = when {
                                currentUrl.startsWith("https://", ignoreCase = true) && !isEditingAddress ->
                                    Icons.Rounded.Lock
                                isEditingAddress -> Icons.Rounded.Search
                                else -> Icons.Rounded.Public
                            },
                            contentDescription = null,
                            tint = if (currentUrl.startsWith("https://", ignoreCase = true) && !isEditingAddress) {
                                NeonEmerald
                            } else {
                                NeonCyan
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (isEditingAddress && addressInput.isNotEmpty()) {
                            IconButton(
                                onClick = { addressInput = "" },
                                modifier = Modifier.testTag("browser_clear_url")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_clear_url),
                                    tint = QuantumTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    if (isLoading) {
                                        webViewRef?.stopLoading()
                                    } else {
                                        pageError = null
                                        webViewRef?.reload()
                                    }
                                },
                                modifier = Modifier.testTag("browser_reload_button")
                            ) {
                                Icon(
                                    imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.cd_browser_reload),
                                    tint = NeonCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(onGo = { navigateToInput() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = QuantumSurfaceElevated,
                        unfocusedContainerColor = QuantumSurfaceElevated,
                        focusedBorderColor = QuantumBorderGlow,
                        unfocusedBorderColor = QuantumBorder,
                        focusedTextColor = QuantumTextPrimary,
                        unfocusedTextColor = QuantumTextPrimary,
                        cursorColor = ElectricVioletSoft
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("browser_address_bar")
                )

                IconButton(
                    onClick = {
                        val target = currentUrl.trim()
                        if (target.startsWith("http://", true) || target.startsWith("https://", true)) {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                                .onFailure {
                                    Toast.makeText(
                                        context,
                                        "No external browser found",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                        } else {
                            Toast.makeText(
                                context,
                                "Open a webpage first",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier.testTag("browser_open_external_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = stringResource(R.string.cd_open_in_external_browser),
                        tint = NeonCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Navigation Controls + Ad & Redirect Shield + Interceptor Status + Grab Video
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            pageError = null
                            webViewRef?.goBack()
                        },
                        enabled = canGoBack || pageError != null,
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_browser_back),
                            tint = if (canGoBack || pageError != null) QuantumTextPrimary else QuantumTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            pageError = null
                            webViewRef?.goForward()
                        },
                        enabled = canGoForward,
                        modifier = Modifier.testTag("browser_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.cd_browser_forward),
                            tint = if (canGoForward) QuantumTextPrimary else QuantumTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            pageError = null
                            blockedNotice = null
                            isEditingAddress = false
                            currentUrl = QUANTUM_BROWSER_HOME_URL
                            addressInput = QUANTUM_BROWSER_HOME_URL
                            webViewRef?.loadUrl(QUANTUM_BROWSER_HOME_URL)
                        },
                        modifier = Modifier.testTag("browser_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = stringResource(R.string.cd_browser_home),
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                ) {
                    if (VideoResolver.isSupportedVideoPlatform(currentUrl)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .background(ElectricViolet.copy(alpha = 0.2f))
                                .border(1.dp, ElectricVioletSoft.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable { onGrabVideo(currentUrl) }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("browser_grab_video_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HighQuality,
                                contentDescription = stringResource(R.string.cd_grab_video),
                                tint = ElectricVioletSoft,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "GRAB VIDEO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                ),
                                color = QuantumTextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    // Ad & Redirect Shield Toggle Chip (ON by default)
                    val shieldAccent = if (adShieldEnabled) NeonCyan else QuantumTextMuted
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (adShieldEnabled) QuantumSurfaceElevated
                                else QuantumObsidian
                            )
                            .border(
                                width = 1.dp,
                                color = if (adShieldEnabled) QuantumBorderGlow else QuantumBorder,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                val next = !adShieldEnabled
                                adShieldEnabled = next
                                // Dynamically toggle multi-window so Shield OFF supports native _blank & POST forms
                                webViewRef?.settings?.setSupportMultipleWindows(next)
                                if (!next) blockedNotice = null
                                Toast.makeText(
                                    context,
                                    if (next) "Ad & Redirect Shield ON" else "Shield OFF — native redirects enabled",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                            .testTag("browser_ad_shield_toggle")
                    ) {
                        Icon(
                            imageVector = if (adShieldEnabled) Icons.Rounded.GppGood else Icons.Rounded.GppBad,
                            contentDescription = stringResource(R.string.cd_toggle_ad_shield),
                            tint = shieldAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (adShieldEnabled) {
                                if (blockedCount > 0) "SHIELD $blockedCount" else "SHIELD ON"
                            } else {
                                "SHIELD OFF"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (adShieldEnabled) QuantumTextPrimary else QuantumTextMuted,
                            maxLines = 1
                        )
                    }

                    // Download Interceptor Active Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(QuantumSurfaceElevated)
                            .border(1.dp, QuantumBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "INTERCEPTOR",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.sp
                            ),
                            color = QuantumTextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Always show thin neon loading progress bar whenever loadProgress is between 1 and 99
        AnimatedVisibility(
            visible = loadProgress in 1..99,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            LinearProgressIndicator(
                progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                color = ElectricVioletSoft,
                trackColor = QuantumBorder,
                strokeCap = StrokeCap.Square,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .testTag("browser_loading_bar")
            )
        }

        // Persistent Android WebView + Dark Error Card + Blocked Redirect Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(QuantumObsidianDeep)
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("quantum_browser_webview"),
                update = { wv ->
                    // Keep multi-window inspection tied to Shield state so Shield OFF preserves native _blank & POST forms
                    wv.settings.setSupportMultipleWindows(adShieldEnabled)
                },
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        // White background ensures transparent/loading pages never look like a blank dark void
                        setBackgroundColor(android.graphics.Color.WHITE)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            @Suppress("DEPRECATION")
                            databaseEnabled = true
                            loadsImagesAutomatically = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            setSupportZoom(true)
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            mediaPlaybackRequiresUserGesture = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                            javaScriptCanOpenWindowsAutomatically = true
                            // ON when Shield is enabled (inspect pop-ups); OFF lets native _blank & POST forms navigate
                            setSupportMultipleWindows(latestAdShieldEnabled)
                            // Strip "; wv" & WebView markers so sites treat us like standard Chrome
                            userAgentString = buildCleanChromeUserAgent(userAgentString)
                        }

                        // Enable full persistent cookies & third-party logins
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val targetUri = request?.url ?: return false
                                val targetUrl = targetUri.toString()
                                val scheme = targetUri.scheme?.lowercase(Locale.US)

                                // Always block non-http/https schemes (intent://, market://, etc.) from breaking the page
                                if (scheme != "http" && scheme != "https") {
                                    if (latestAdShieldEnabled) {
                                        blockedCount++
                                        Toast.makeText(
                                            latestContext,
                                            "Blocked external redirect",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    return true
                                }

                                // Allow explicit one-time overrides tapped by the user
                                if (allowOnceUrls.remove(targetUrl)) {
                                    return false
                                }

                                // Check Ad & Redirect Shield against strictly known ad/pop-under networks only
                                if (latestAdShieldEnabled && isKnownAdUrl(targetUrl)) {
                                    blockedCount++
                                    if (request.isForMainFrame) {
                                        blockedNotice = BlockedRedirectNotice(
                                            url = targetUrl,
                                            reason = "Blocked redirect"
                                        )
                                    }
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?
                            ) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                pageError = null
                                if (!url.isNullOrBlank() && url != "about:blank") {
                                    currentUrl = url
                                    if (!isEditingAddress) addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                super.onPageCommitVisible(view, url)
                                // Ensure previous error overlays never obscure newly committed page content
                                pageError = null
                                if (!url.isNullOrBlank() && url != "about:blank") {
                                    currentUrl = url
                                    if (!isEditingAddress) addressInput = url
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                loadProgress = 100
                                if (!url.isNullOrBlank() && url != "about:blank") {
                                    currentUrl = url
                                    if (!isEditingAddress) addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                pageTitle = view?.title.orEmpty().ifBlank { "Browser" }
                                runCatching { CookieManager.getInstance().flush() }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                // Only show dark-mode error card for MAIN FRAME failures so blocked ad iframes never wipe the page
                                if (request?.isForMainFrame != true) return
                                val failedUrl = request.url?.toString().orEmpty()
                                val errorCode = formatWebErrorCode(error)
                                if (errorCode.contains("ABORTED", ignoreCase = true) ||
                                    errorCode.contains("BLOCKED_BY_ORB", ignoreCase = true)
                                ) {
                                    return
                                }
                                isLoading = false
                                loadProgress = 0
                                pageError = BrowserErrorState(
                                    failedUrl = failedUrl.ifBlank { latestCurrentUrl },
                                    errorCode = errorCode,
                                    message = friendlyErrorMessage(errorCode)
                                )
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                // Always keep safe default SSL verification (cancel unsafe connections)
                                handler?.cancel()
                                val failingUrl = error?.url.orEmpty()
                                val activeMainUrl = view?.url ?: latestCurrentUrl
                                val isMainFrameSslError = failingUrl.isBlank() ||
                                    activeMainUrl.isBlank() ||
                                    failingUrl.startsWith(activeMainUrl.substringBefore('?'), ignoreCase = true)
                                if (isMainFrameSslError) {
                                    val codeLabel = when (error?.primaryError) {
                                        SslError.SSL_EXPIRED -> "ERR_CERT_DATE_INVALID"
                                        SslError.SSL_IDMISMATCH -> "ERR_CERT_COMMON_NAME_INVALID"
                                        SslError.SSL_NOTYETVALID -> "ERR_CERT_NOT_YET_VALID"
                                        SslError.SSL_UNTRUSTED -> "ERR_CERT_AUTHORITY_INVALID"
                                        else -> "ERR_SSL_PROTOCOL_ERROR"
                                    }
                                    isLoading = false
                                    loadProgress = 0
                                    pageError = BrowserErrorState(
                                        failedUrl = failingUrl.ifBlank { activeMainUrl },
                                        errorCode = codeLabel,
                                        message = friendlyErrorMessage(codeLabel)
                                    )
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                isLoading = newProgress in 1..99
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) pageTitle = title
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val mainWebView = view ?: return false

                                // Silently block background script-triggered pop-ups when Shield is ON
                                if (latestAdShieldEnabled && !isUserGesture) {
                                    blockedCount++
                                    return false
                                }

                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false

                                // Create a lightweight temporary WebView to inspect the target URL before blocking
                                val handled = AtomicBoolean(false)
                                val destroyed = AtomicBoolean(false)
                                val cleanUa = mainWebView.settings.userAgentString
                                val refererUrl = mainWebView.url ?: latestCurrentUrl

                                val tempWebView = WebView(latestContext)

                                fun safeDestroyTemp(delayMs: Long = 0L) {
                                    if (destroyed.compareAndSet(false, true)) {
                                        tempWebView.stopLoading()
                                        if (delayMs > 0L) {
                                            tempWebView.postDelayed({
                                                runCatching { tempWebView.destroy() }
                                            }, delayMs)
                                        } else {
                                            tempWebView.post {
                                                runCatching { tempWebView.destroy() }
                                            }
                                        }
                                    }
                                }

                                fun handlePopupNavigation(rawUrl: String?) {
                                    if (rawUrl.isNullOrBlank() || rawUrl == "about:blank") return
                                    if (!handled.compareAndSet(false, true)) return

                                    val scheme = runCatching { Uri.parse(rawUrl).scheme?.lowercase(Locale.US) }.getOrNull()
                                    if (scheme != "http" && scheme != "https") {
                                        if (latestAdShieldEnabled) {
                                            blockedCount++
                                        }
                                        safeDestroyTemp()
                                        return
                                    }

                                    // Block strictly known ad/pop-under URLs when Shield is ON (unless allowed once)
                                    val allowedOnce = allowOnceUrls.remove(rawUrl)
                                    if (latestAdShieldEnabled && !allowedOnce && isKnownAdUrl(rawUrl)) {
                                        blockedCount++
                                        blockedNotice = BlockedRedirectNotice(
                                            url = rawUrl,
                                            reason = "Blocked pop-up ad"
                                        )
                                        Toast.makeText(
                                            latestContext,
                                            "Blocked pop-up ad",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        safeDestroyTemp()
                                        return
                                    }

                                    // Legitimate direct download link -> hand straight to Quantum Downloader engine
                                    if (FormatUtils.looksLikeDirectDownloadUrl(rawUrl)) {
                                        val cookies = runCatching {
                                            CookieManager.getInstance().getCookie(rawUrl)
                                        }.getOrNull()
                                        val smartName = FormatUtils.extractSmartFileName(
                                            url = rawUrl,
                                            contentDisposition = null,
                                            mimeType = null
                                        )
                                        latestOnInterceptDownload(
                                            rawUrl,
                                            smartName,
                                            DownloadRequestHeaders(
                                                cookie = cookies,
                                                userAgent = cleanUa,
                                                referer = refererUrl
                                            )
                                        )
                                        safeDestroyTemp()
                                        return
                                    }

                                    // Legitimate navigation or multi-step download page -> pass Referer & load in main WebView
                                    pageError = null
                                    currentUrl = rawUrl
                                    if (!isEditingAddress) addressInput = rawUrl
                                    val navHeaders = if (refererUrl.isNotBlank()) {
                                        mapOf("Referer" to refererUrl)
                                    } else {
                                        emptyMap()
                                    }
                                    mainWebView.loadUrl(rawUrl, navHeaders)
                                    // Delay teardown slightly so main WebView starts loading cleanly first
                                    safeDestroyTemp(delayMs = 450L)
                                }

                                tempWebView.apply {
                                    settings.apply {
                                        javaScriptEnabled = false
                                        userAgentString = cleanUa
                                    }
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                                    setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, contentLength ->
                                        if (downloadUrl.isNullOrBlank()) {
                                            safeDestroyTemp()
                                            return@setDownloadListener
                                        }
                                        if (!handled.compareAndSet(false, true)) {
                                            safeDestroyTemp()
                                            return@setDownloadListener
                                        }
                                        if (latestAdShieldEnabled && isKnownAdUrl(downloadUrl)) {
                                            blockedCount++
                                            Toast.makeText(
                                                latestContext,
                                                "Blocked pop-up ad",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            safeDestroyTemp()
                                            return@setDownloadListener
                                        }
                                        val cookies = runCatching {
                                            CookieManager.getInstance().getCookie(downloadUrl)
                                        }.getOrNull()
                                        val smartName = FormatUtils.extractSmartFileName(
                                            url = downloadUrl,
                                            contentDisposition = contentDisposition,
                                            mimeType = mimeType
                                        )
                                        latestOnInterceptDownload(
                                            downloadUrl,
                                            smartName,
                                            DownloadRequestHeaders(
                                                cookie = cookies,
                                                userAgent = userAgent ?: cleanUa,
                                                referer = refererUrl,
                                                contentDisposition = contentDisposition,
                                                mimeType = mimeType,
                                                contentLength = contentLength
                                            )
                                        )
                                        safeDestroyTemp()
                                    }

                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            popupView: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            handlePopupNavigation(request?.url?.toString())
                                            return true
                                        }

                                        // Fallback safety net: Android WebView sometimes skips shouldOverrideUrlLoading for initial popup URL
                                        override fun onPageStarted(
                                            popupView: WebView?,
                                            url: String?,
                                            favicon: Bitmap?
                                        ) {
                                            super.onPageStarted(popupView, url, favicon)
                                            handlePopupNavigation(url)
                                        }
                                    }
                                }

                                transport.webView = tempWebView
                                resultMsg.sendToTarget()
                                return true
                            }
                        }

                        // IDM/1DM-style Automatic Download Interceptor
                        setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, contentLength ->
                            if (downloadUrl.isNullOrBlank()) return@setDownloadListener
                            val cookies = runCatching {
                                CookieManager.getInstance().getCookie(downloadUrl)
                            }.getOrNull()
                            val referer = this.url ?: latestCurrentUrl
                            val smartName = FormatUtils.extractSmartFileName(
                                url = downloadUrl,
                                contentDisposition = contentDisposition,
                                mimeType = mimeType
                            )
                            val headers = DownloadRequestHeaders(
                                cookie = cookies,
                                userAgent = userAgent,
                                referer = referer,
                                contentDisposition = contentDisposition,
                                mimeType = mimeType,
                                contentLength = contentLength
                            )
                            latestOnInterceptDownload(downloadUrl, smartName, headers)
                        }

                        webViewRef = this
                        val initialUrl = pendingUrl?.takeIf { it.isNotBlank() }?.let {
                            resolveSmartBrowserInput(it)
                        } ?: QUANTUM_BROWSER_HOME_URL
                        currentUrl = initialUrl
                        addressInput = initialUrl
                        loadUrl(initialUrl)
                        if (!pendingUrl.isNullOrBlank()) {
                            onPendingUrlConsumed()
                        }
                    }
                }
            )

            // Quantum Dark-Mode Main-Frame Error Overlay (replaces unreadable white/black system error page)
            val activeError = pageError
            if (activeError != null) {
                BrowserDarkErrorOverlay(
                    error = activeError,
                    onGoBack = {
                        pageError = null
                        val wv = webViewRef
                        if (wv != null && wv.canGoBack()) {
                            wv.goBack()
                        } else {
                            currentUrl = QUANTUM_BROWSER_HOME_URL
                            addressInput = QUANTUM_BROWSER_HOME_URL
                            wv?.loadUrl(QUANTUM_BROWSER_HOME_URL)
                        }
                    },
                    onRetry = {
                        val target = activeError.failedUrl
                        pageError = null
                        if (target.isNotBlank()) {
                            webViewRef?.loadUrl(target)
                        } else {
                            webViewRef?.reload()
                        }
                    }
                )
            }

            // Subtle Floating "Blocked Redirect" Pill with "Allow" Action
            androidx.compose.animation.AnimatedVisibility(
                visible = blockedNotice != null && pageError == null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                val notice = blockedNotice
                if (notice != null) {
                    BlockedRedirectPill(
                        notice = notice,
                        onAllow = {
                            allowOnceUrls.add(notice.url)
                            blockedNotice = null
                            pageError = null
                            currentUrl = notice.url
                            addressInput = notice.url
                            isEditingAddress = false
                            webViewRef?.loadUrl(notice.url)
                        },
                        onDismiss = { blockedNotice = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockedRedirectPill(
    notice: BlockedRedirectNotice,
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    val hostLabel = remember(notice.url) {
        runCatching { Uri.parse(notice.url).host.orEmpty() }
            .getOrDefault("")
            .removePrefix("www.")
            .ifBlank { notice.url }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(QuantumSurfaceElevated.copy(alpha = 0.96f))
            .border(1.dp, QuantumBorderGlow, RoundedCornerShape(999.dp))
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("blocked_redirect_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(NeonCyan.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Block,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notice.reason,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = QuantumTextPrimary,
                    maxLines = 1
                )
                Text(
                    text = hostLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = QuantumTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = onAllow,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("blocked_redirect_allow_button")
            ) {
                Text(
                    text = "Allow",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    color = NeonEmerald
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("blocked_redirect_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_blocked_redirect),
                    tint = QuantumTextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun BrowserDarkErrorOverlay(
    error: BrowserErrorState,
    onGoBack: () -> Unit,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(QuantumObsidian)
            .padding(24.dp)
            .testTag("browser_dark_error_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(QuantumSurface)
                .border(1.dp, QuantumBorderGlow, RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(QuantumCoral.copy(alpha = 0.14f))
                    .border(1.dp, QuantumCoral.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = QuantumCoral,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Webpage Not Available",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = QuantumTextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(QuantumCoral.copy(alpha = 0.12f))
                    .border(1.dp, QuantumCoral.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = error.errorCode,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    ),
                    color = QuantumCoral
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = error.message,
                style = MaterialTheme.typography.bodyMedium,
                color = QuantumTextSecondary,
                textAlign = TextAlign.Center
            )

            if (error.failedUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(QuantumSurfaceElevated)
                        .border(1.dp, QuantumBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = error.failedUrl,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp
                        ),
                        color = QuantumTextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onGoBack,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, QuantumBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("browser_error_go_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = QuantumTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Go Back",
                        color = QuantumTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricViolet,
                        contentColor = QuantumTextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("browser_error_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Retry",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
