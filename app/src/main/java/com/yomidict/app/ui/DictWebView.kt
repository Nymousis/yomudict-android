package com.yomidict.app.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.yomidict.app.db.DictDbHelper
import java.net.URLDecoder

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DictWebView(
    html: String,
    modifier: Modifier = Modifier,
    onQueryClick: (String) -> Unit,
    onKanjiClick: (String) -> Unit
) {
    val context = LocalContext.current
    val preferences = LocalAppPreferences.current
    val scope = rememberCoroutineScope()
    val cards = remember(context, scope) { AnkiCards(context, scope) }
    val failure = remember { mutableStateOf<String?>(null) }
    failure.value?.let { detail ->
        AlertDialog(
            onDismissRequest = { failure.value = null },
            title = { Text(ui("Could not save to Anki")) },
            text = { Text(ui(detail) + "\n\n" + ui("Check your Anki card format in yomudict Settings and try again.")) },
            confirmButton = {
                TextButton(onClick = {
                    failure.value = null
                    context.startActivity(Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(MainActivity.OPEN_ANKI_SETTINGS, true))
                }) { Text(ui("Open Settings")) }
            },
            dismissButton = { TextButton(onClick = { failure.value = null }) { Text(ui("Close")) } }
        )
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.domStorageEnabled = false
                settings.builtInZoomControls = false
                webViewClient = object : WebViewClient() {
                    private var statusCheck: kotlinx.coroutines.Job? = null

                    override fun onPageFinished(view: WebView, url: String) {
                        statusCheck?.cancel()
                        statusCheck = cards.refreshButtons(view, view.tag)
                    }

                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val uri = request.url
                        // loadDataWithBaseURL uses a synthetic data: document. Let WebView
                        // load it and inline images, intercept only network resources.
                        if (uri.scheme == "data" || uri.scheme == "about") return null
                        val missing = WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), null)
                        if (uri.scheme != "https" || uri.authority != "yomidict.local") return missing
                        val path = uri.path ?: return missing
                        return try {
                            when {
                                path.startsWith("/yomitan/") && ".." !in path -> {
                                    val mime = when (path.substringAfterLast('.')) {
                                        "js" -> "text/javascript"
                                        "html" -> "text/html"
                                        "json" -> "application/json"
                                        "handlebars" -> "text/plain"
                                        else -> "text/css"
                                    }
                                    WebResourceResponse(mime, "UTF-8", ctx.assets.open(path.drop(1)))
                                }
                                path == "/media" -> {
                                    val id = uri.getQueryParameter("id")?.toLongOrNull() ?: return missing
                                    val key = uri.getQueryParameter("path")?.removePrefix("./") ?: return missing
                                    val file = DictDbHelper.getInstance(ctx).mediaFile(id, key)
                                    val mime = when (val ext = key.substringAfterLast('.').lowercase()) {
                                        "svg" -> "image/svg+xml"
                                        "jpg" -> "image/jpeg"
                                        "apng" -> "image/png"
                                        else -> "image/$ext"
                                    }
                                    WebResourceResponse(mime, null, file.inputStream())
                                }
                                else -> missing
                            }
                        } catch (_: java.io.IOException) {
                            missing
                        }
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val uri = request?.url ?: return true
                        if (uri.scheme == "yomidict" && uri.host == "anki") {
                            val index = uri.lastPathSegment?.toIntOrNull()
                            if (view != null && index != null && request.isForMainFrame && request.hasGesture()) {
                                val page = view.tag
                                val type = if (uri.getQueryParameter("type") == "kanji") "kanji" else "term"
                                if (ctx.packageManager.resolveContentProvider("com.ichi2.anki.flashcards", 0) == null) {
                                    failure.value = "Install AnkiDroid first."
                                } else if (ctx.checkSelfPermission(ANKI_PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                    failure.value = "Grant AnkiDroid access in Settings first."
                                } else if (view.getTag(com.yomidict.app.R.id.anki_save_job)
                                        ?.let { (it as kotlinx.coroutines.Job).isActive } != true) {
                                    view.setTag(com.yomidict.app.R.id.anki_save_job,
                                        cards.saveEntry(view, index, page, type) { failure.value = it })
                                }
                            }
                            return true
                        }
                        if (request.isForMainFrame && request.hasGesture() &&
                            uri.host != "yomidict.local" && uri.scheme in setOf("https", "http")
                        ) {
                            try {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
                            } catch (_: ActivityNotFoundException) {
                                // No browser installed.
                            }
                            return true
                        }
                        val url = uri.toString()
                        return handleUrl(url, onQueryClick, onKanjiClick)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                        if (url == null) return false
                        return handleUrl(url, onQueryClick, onKanjiClick)
                    }
                }
            }
        },
        update = { webView ->
            val document = withDictionaryFonts(html, preferences)
            if (webView.settings.textZoom != preferences.textSize) webView.settings.textZoom = preferences.textSize
            if (webView.tag != document) {
                webView.tag = document
                webView.loadDataWithBaseURL("https://yomidict.local/", document, "text/html", "UTF-8", null)
            }
        }
    )
}

private fun handleUrl(
    url: String,
    onQueryClick: (String) -> Unit,
    onKanjiClick: (String) -> Unit
): Boolean {
    val uri = android.net.Uri.parse(url)
    when {
        url.startsWith("yomidict://kanji/") ->
            onKanjiClick(URLDecoder.decode(url.removePrefix("yomidict://kanji/"), "UTF-8"))
        uri.host == "yomidict.local" ->
            uri.getQueryParameter("query")?.takeIf { it.isNotEmpty() }?.let(onQueryClick)
    }
    return true
}


private fun withDictionaryFonts(html: String, preferences: AppPreferences): String {
    val css = buildString {
        preferences.latinFont.css.takeIf { it.isNotEmpty() }?.let {
            append("body { font-family: $it; } ")
        }
        preferences.japaneseFont.css.takeIf { it.isNotEmpty() }?.let {
            append(":lang(ja), .headword, .kanji-glyph, .pronunciation-text, .expression, .reading, ruby " +
                "{ font-family: $it !important; }")
        }
    }
    if (css.isEmpty()) return html
    return html.replaceFirst("</head>", "<style>$css</style></head>")
}
