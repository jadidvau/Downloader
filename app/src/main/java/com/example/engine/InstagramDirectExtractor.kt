package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.Locale

data class InstagramDirectResult(
    val mp4Url: String,
    val title: String,
    val shortcode: String,
    val referer: String,
    val origin: String,
    val userAgent: String,
    val cookie: String? = null,
    val viaSniffer: Boolean = false
)

/**
 * Extracts direct MP4 URLs from public Instagram Reels and Posts WITHOUT login.
 *
 * Strategy:
 * 1. Direct OkHttp fetch of Instagram's public `/embed/captioned/` page (fastest, zero Python/yt-dlp).
 * 2. Silent offscreen WebView request sniffer (captures `.mp4` from `cdninstagram.com` / `fbcdn.net`).
 */
object InstagramDirectExtractor {

    const val INSTAGRAM_ORIGIN = "https://www.instagram.com"
    const val INSTAGRAM_REFERER = "https://www.instagram.com/"
    const val CHROME_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private const val SNIFFER_TIMEOUT_MS = 11_000L

    private val SHORTCODE_REGEX = Regex(
        """instagram\.com/(?:[A-Za-z0-9_.]+/)?(?:reels?|p)/([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )

    // Priority-ordered MP4 extraction regexes (exact order required for public embeds)
    private val VIDEO_URL_JSON_REGEX = Regex(
        """"video_url"\s*:\s*"(https://[^"]+)"""",
        RegexOption.IGNORE_CASE
    )
    private val OG_VIDEO_META_REGEX = Regex(
        """<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val OG_VIDEO_META_REVERSED_REGEX = Regex(
        """<meta[^>]+content=["'](https://[^"']+)["'][^>]+property=["']og:video(?::secure_url)?["']""",
        RegexOption.IGNORE_CASE
    )
    private val VIDEO_SRC_TAG_REGEX = Regex(
        """<video[^>]+src=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val CDN_MP4_FALLBACK_REGEX = Regex(
        """https://[^"'\s<>\\]+\.(?:cdninstagram\.com|fbcdn\.net)/[^"'\s<>\\]+\.mp4[^"'\s<>\\]*""",
        RegexOption.IGNORE_CASE
    )

    private val CAPTION_OG_TITLE_REGEX = Regex(
        """<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val CAPTION_DIV_REGEX = Regex(
        """class=["']Caption["'][^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun isInstagramMediaUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        return lower.contains("instagram.com/reel/") ||
            lower.contains("instagram.com/reels/") ||
            lower.contains("instagram.com/p/")
    }

    fun extractShortcode(url: String): String? {
        return SHORTCODE_REGEX.find(url.trim())?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    fun buildCleanCanonicalUrl(url: String): String {
        val code = extractShortcode(url) ?: return url.trim().substringBefore('?')
        val isPost = url.contains("/p/", ignoreCase = true)
        return if (isPost) {
            "https://www.instagram.com/p/$code/"
        } else {
            "https://www.instagram.com/reel/$code/"
        }
    }

    fun buildEmbedUrls(url: String): List<String> {
        val code = extractShortcode(url) ?: return emptyList()
        val isPost = url.contains("/p/", ignoreCase = true)
        return if (isPost) {
            listOf(
                "https://www.instagram.com/p/$code/embed/captioned/",
                "https://www.instagram.com/reel/$code/embed/captioned/"
            )
        } else {
            listOf(
                "https://www.instagram.com/reel/$code/embed/captioned/",
                "https://www.instagram.com/p/$code/embed/captioned/"
            )
        }
    }

    /**
     * Step 1: Fast OkHttp fetch of Instagram's public `/embed/captioned/` HTML.
     */
    fun extractViaPublicEmbed(url: String, client: OkHttpClient): InstagramDirectResult? {
        val code = extractShortcode(url) ?: return null
        val embedUrls = buildEmbedUrls(url)

        for (embedUrl in embedUrls) {
            val fetched = runCatching { fetchEmbedHtml(embedUrl, client) }.getOrNull() ?: continue
            val unescapedHtml = unescapeEmbedHtml(fetched.html)
            val rawMp4Url = findDirectMp4Url(unescapedHtml) ?: continue
            val mp4Url = cleanCandidateUrl(rawMp4Url)
            if (!isUsableMp4Url(mp4Url)) continue
            val title = extractFriendlyTitle(unescapedHtml, code, url.contains("/p/", ignoreCase = true))

            return InstagramDirectResult(
                mp4Url = mp4Url,
                title = title,
                shortcode = code,
                referer = INSTAGRAM_REFERER,
                origin = INSTAGRAM_ORIGIN,
                userAgent = CHROME_USER_AGENT,
                cookie = fetched.cookieHeader,
                viaSniffer = false
            )
        }
        return null
    }

    private data class EmbedFetchResponse(
        val html: String,
        val cookieHeader: String?
    )

    private fun fetchEmbedHtml(embedUrl: String, client: OkHttpClient): EmbedFetchResponse? {
        val request = Request.Builder()
            .url(embedUrl)
            .get()
            .header("User-Agent", CHROME_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Dest", "document")
            .header("Sec-Fetch-Site", "none")
            .header("Upgrade-Insecure-Requests", "1")
            .header("Cache-Control", "no-cache")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val html = response.body?.string()?.takeIf { it.isNotBlank() } ?: return null
            // Capture anonymous session cookies (Set-Cookie) returned by Instagram embed page
            val cookieMap = LinkedHashMap<String, String>()
            val allResponses = generateSequence(response) { it.priorResponse }.toList().asReversed()
            for (resp in allResponses) {
                for (rawCookie in resp.headers("Set-Cookie")) {
                    val pair = rawCookie.substringBefore(';').trim()
                    val name = pair.substringBefore('=').trim()
                    val value = pair.substringAfter('=', "").trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        cookieMap[name] = value
                    }
                }
            }
            val combinedCookie = cookieMap.entries
                .takeIf { it.isNotEmpty() }
                ?.joinToString("; ") { "${it.key}=${it.value}" }
            EmbedFetchResponse(html = html, cookieHeader = combinedCookie)
        }
    }

    internal fun unescapeEmbedHtml(rawHtml: String): String {
        return rawHtml
            .replace("\\\\/", "/")
            .replace("\\/", "/")
            .replace("\\u0026", "&", ignoreCase = true)
            .replace("\\u0025", "%", ignoreCase = true)
            .replace("\\u003d", "=", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
    }

    private fun findDirectMp4Url(html: String): String? {
        val candidates = sequence {
            VIDEO_URL_JSON_REGEX.findAll(html).forEach { yield(it.groupValues[1]) }
            OG_VIDEO_META_REGEX.findAll(html).forEach { yield(it.groupValues[1]) }
            OG_VIDEO_META_REVERSED_REGEX.findAll(html).forEach { yield(it.groupValues[1]) }
            VIDEO_SRC_TAG_REGEX.findAll(html).forEach { yield(it.groupValues[1]) }
            CDN_MP4_FALLBACK_REGEX.findAll(html).forEach { yield(it.value) }
        }

        for (raw in candidates) {
            val cleaned = cleanCandidateUrl(raw)
            if (isUsableMp4Url(cleaned)) {
                return cleaned
            }
        }
        return null
    }

    private fun cleanCandidateUrl(raw: String): String {
        return VideoResolver.unescapeExtractedUrl(raw)
    }

    private fun isUsableMp4Url(url: String): Boolean {
        if (!url.startsWith("https://", ignoreCase = true) &&
            !url.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }
        val lower = url.lowercase(Locale.US)
        if (lower.contains(".jpg") || lower.contains(".jpeg") ||
            lower.contains(".png") || lower.contains(".webp")
        ) {
            // Only reject image extensions if there's no .mp4 marker
            if (!lower.contains(".mp4")) return false
        }
        // Avoid partial DASH byte-range fragments if we are grabbing a direct progressive file
        if (lower.contains("bytestart=") || lower.contains("byteend=")) {
            return false
        }
        return lower.contains(".mp4") ||
            lower.contains("cdninstagram.com") ||
            lower.contains("fbcdn.net")
    }

    private fun extractFriendlyTitle(html: String, shortcode: String, isPost: Boolean): String {
        val defaultName = if (isPost) "Instagram_Post_$shortcode" else "Instagram_Reel_$shortcode"

        val ogTitle = CAPTION_OG_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.replace(Regex("&quot;|&#34;"), "")
            ?.replace(Regex("&#x27;|&#39;"), "'")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()

        val cleanedOg = ogTitle
            ?.substringAfter("on Instagram:")
            ?.substringAfter("Instagram:")
            ?.trim(' ', '"', '\'', '“', '”', '.')
            ?.take(60)
            ?.takeIf { it.length >= 4 && !it.contains("login", ignoreCase = true) }

        if (!cleanedOg.isNullOrBlank()) {
            return cleanedOg
        }

        val divText = CAPTION_DIV_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.replace(Regex("<[^>]+>"), " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(60)
            ?.takeIf { it.length >= 4 }

        return divText ?: defaultName
    }

    /**
     * Step 3: Silent offscreen WebView request sniffer (zero login!).
     * Loads the public embed page, triggers video playback if needed, and captures the
     * first full `.mp4` network request from `cdninstagram.com` or `fbcdn.net`.
     */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun sniffViaHiddenWebView(
        context: Context,
        url: String,
        timeoutMs: Long = SNIFFER_TIMEOUT_MS
    ): InstagramDirectResult? {
        val code = extractShortcode(url) ?: return null
        val embedUrls = buildEmbedUrls(url)
        if (embedUrls.isEmpty()) return null

        val primaryEmbed = embedUrls.first()
        val deferred = CompletableDeferred<String?>()

        return withContext(Dispatchers.Main) {
            var webView: WebView? = null
            try {
                webView = WebView(context.applicationContext).apply {
                    setWillNotDraw(true)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        userAgentString = CHROME_USER_AGENT
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl.isNotBlank() && isSniffedInstagramMp4(reqUrl)) {
                                deferred.complete(reqUrl)
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            super.onPageFinished(view, loadedUrl)
                            if (deferred.isCompleted) return
                            // Probe DOM <video> tags and nudge autoplay so CDN video request fires
                            val jsProbe = """
                                (function() {
                                  var v = document.querySelector('video');
                                  if (v) {
                                    var src = v.currentSrc || v.src || '';
                                    if (src && src.indexOf('http') === 0) return src;
                                    var s = v.querySelector('source');
                                    if (s && s.src) return s.src;
                                    try { v.muted = true; v.play(); } catch(e) {}
                                  }
                                  var btn = document.querySelector('.EmbeddedMediaImage, [role="button"], .PlayButton');
                                  if (btn) { try { btn.click(); } catch(e) {} }
                                  return '';
                                })();
                            """.trimIndent()
                            view?.evaluateJavascript(jsProbe) { raw ->
                                val unquoted = raw?.trim()?.trim('"')
                                    ?.replace("\\u0026", "&")
                                    ?.replace("\\/", "/")
                                    .orEmpty()
                                if (unquoted.startsWith("http") && isSniffedInstagramMp4(unquoted)) {
                                    deferred.complete(unquoted)
                                }
                            }
                        }
                    }
                }

                webView.loadUrl(primaryEmbed)
                val capturedUrl = withTimeoutOrNull(timeoutMs) { deferred.await() }
                if (!capturedUrl.isNullOrBlank()) {
                    val isPost = url.contains("/p/", ignoreCase = true)
                    val cleanedMp4 = cleanCandidateUrl(capturedUrl)
                    val sniffCookies = runCatching {
                        val cm = android.webkit.CookieManager.getInstance()
                        val igCookie = cm.getCookie(INSTAGRAM_ORIGIN).orEmpty().trim()
                        val cdnCookie = cm.getCookie(cleanedMp4).orEmpty().trim()
                        listOf(igCookie, cdnCookie)
                            .filter { it.isNotBlank() }
                            .joinToString("; ")
                            .takeIf { it.isNotBlank() }
                    }.getOrNull()
                    InstagramDirectResult(
                        mp4Url = cleanedMp4,
                        title = if (isPost) "Instagram_Post_$code" else "Instagram_Reel_$code",
                        shortcode = code,
                        referer = INSTAGRAM_REFERER,
                        origin = INSTAGRAM_ORIGIN,
                        userAgent = CHROME_USER_AGENT,
                        cookie = sniffCookies,
                        viaSniffer = true
                    )
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching {
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                    webView?.removeAllViews()
                    webView?.destroy()
                }
            }
        }
    }

    private fun isSniffedInstagramMp4(rawUrl: String): Boolean {
        val lower = runCatching { URLDecoder.decode(rawUrl, "UTF-8") }
            .getOrDefault(rawUrl)
            .lowercase(Locale.US)
        val isCdnHost = lower.contains("cdninstagram.com") || lower.contains("fbcdn.net")
        if (!isCdnHost) return false
        val hasMp4 = lower.contains(".mp4") || lower.contains("mime_type=video")
        if (!hasMp4) return false
        if (lower.contains("bytestart=") || lower.contains("byteend=")) return false
        val host = runCatching { Uri.parse(rawUrl).host.orEmpty() }.getOrDefault("")
        return host.contains("cdninstagram.com", ignoreCase = true) ||
            host.contains("fbcdn.net", ignoreCase = true)
    }
}
