package com.example.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.ui.theme.QuantumObsidian
import com.example.ui.theme.QuantumObsidianDeep
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary
import java.net.URLEncoder

const val QUANTUM_BROWSER_HOME_URL = "https://www.google.com"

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

    // Navigate back inside WebView history before returning to Downloads tab
    BackHandler(enabled = isActiveTab) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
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
        // Browser Top Control Bar: Smart URL / Google Search + Interceptor Badge
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(QuantumSurface)
                .border(width = 0.dp, color = Color.Transparent)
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
                        focusedContainerColor = QuantumObsidianDeep,
                        unfocusedContainerColor = QuantumObsidianDeep,
                        focusedBorderColor = ElectricViolet,
                        unfocusedBorderColor = QuantumBorder,
                        focusedTextColor = QuantumTextPrimary,
                        unfocusedTextColor = QuantumTextPrimary,
                        cursorColor = NeonCyan
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("browser_address_bar")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Compact Navigation Controls Strip + Live Interceptor Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack,
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_browser_back),
                            tint = if (canGoBack) QuantumTextPrimary else QuantumTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (VideoResolver.isSupportedVideoPlatform(currentUrl)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(ElectricViolet.copy(alpha = 0.24f))
                                .border(1.dp, ElectricVioletSoft.copy(alpha = 0.7f), RoundedCornerShape(50))
                                .clickable { onGrabVideo(currentUrl) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("browser_grab_video_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HighQuality,
                                contentDescription = stringResource(R.string.cd_grab_video),
                                tint = ElectricVioletSoft,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "GRAB VIDEO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp
                                ),
                                color = QuantumTextPrimary
                            )
                        }
                    }

                    // Download Interceptor Active Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(NeonEmerald.copy(alpha = 0.12f))
                            .border(1.dp, NeonEmerald.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (VideoResolver.isSupportedVideoPlatform(currentUrl)) "ON" else "INTERCEPTOR ON",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp
                            ),
                            color = NeonEmerald
                        )
                    }
                }
            }
        }

        // Loading Progress Bar
        AnimatedVisibility(
            visible = isLoading && loadProgress in 1..99,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            LinearProgressIndicator(
                progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                color = NeonCyan,
                trackColor = QuantumBorder,
                strokeCap = StrokeCap.Square,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }

        // Persistent Android WebView with Full Cookie Support & Automatic Download Interceptor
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
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.parseColor("#0B0E14"))

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            loadsImagesAutomatically = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            setSupportZoom(true)
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            mediaPlaybackRequiresUserGesture = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                            javaScriptCanOpenWindowsAutomatically = false
                            setSupportMultipleWindows(false)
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
                                val targetUrl = request?.url?.toString() ?: return false
                                val scheme = request.url.scheme?.lowercase()
                                // Keep http/https inside Quantum Browser; block unknown app schemes gracefully
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?
                            ) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    if (!isEditingAddress) addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                loadProgress = 100
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    if (!isEditingAddress) addressInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                pageTitle = view?.title.orEmpty().ifBlank { "Browser" }
                                runCatching { CookieManager.getInstance().flush() }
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
                        }

                        // IDM/1DM-style Automatic Download Interceptor
                        setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, contentLength ->
                            if (downloadUrl.isNullOrBlank()) return@setDownloadListener
                            val cookies = runCatching {
                                CookieManager.getInstance().getCookie(downloadUrl)
                            }.getOrNull()
                            val referer = this.url ?: currentUrl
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
                            onInterceptDownload(downloadUrl, smartName, headers)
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
        }
    }
}
