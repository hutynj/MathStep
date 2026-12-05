package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

internal object KatexAssetLoader {
    private val cache = ConcurrentHashMap<String, ByteArray>()
    private val prefixes = listOf(
        "META-INF/resources/webjars/katex/0.16.11/dist/",
        "META-INF/resources/webjars/katex/0.16.11/",
        "webjars/katex/0.16.11/dist/"
    )

    fun loadResource(relativePath: String): WebResourceResponse? {
        val clean = relativePath.trimStart('/')
        if (clean.isEmpty() || clean.contains("..")) return null
        val bytes = cache[clean] ?: readFromClasspath(clean)?.also { cache[clean] = it } ?: return null
        val mime = when {
            clean.endsWith(".css") -> "text/css"
            clean.endsWith(".js") -> "application/javascript"
            clean.endsWith(".woff2") -> "font/woff2"
            clean.endsWith(".woff") -> "font/woff"
            clean.endsWith(".ttf") -> "font/ttf"
            clean.endsWith(".html") -> "text/html"
            else -> "application/octet-stream"
        }
        return WebResourceResponse(mime, "UTF-8", ByteArrayInputStream(bytes))
    }

    fun isKatexAvailable(): Boolean = loadResource("katex.min.js") != null && loadResource("katex.min.css") != null

    private fun readFromClasspath(cleanPath: String): ByteArray? {
        val loader = KatexAssetLoader::class.java.classLoader ?: ClassLoader.getSystemClassLoader()
        for (prefix in prefixes) {
            loader.getResourceAsStream(prefix + cleanPath)?.use { stream ->
                return stream.readBytes()
            }
        }
        return null
    }
}

internal fun replaceUnicodeRootsForKatex(input: String): String {
    if (!input.contains('√') && !input.contains('∛')) return input
    val sb = StringBuilder(input.length + 16)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch == '√' || ch == '∛') {
            val isCube = ch == '∛'
            val cmd = if (isCube) "\\sqrt[3]" else "\\sqrt"
            var j = i + 1
            while (j < input.length && input[j].isWhitespace()) j++
            if (j < input.length && input[j] == '(') {
                var depth = 1
                var k = j + 1
                while (k < input.length && depth > 0) {
                    if (input[k] == '(') depth++ else if (input[k] == ')') depth--
                    k++
                }
                val rawInner = if (depth == 0) input.substring(j + 1, k - 1) else input.substring(j + 1)
                val inner = replaceUnicodeRootsForKatex(rawInner).trim()
                sb.append(cmd).append('{').append(inner.ifEmpty { "\\square" }).append('}')
                i = if (depth == 0) k else input.length
                continue
            } else if (j < input.length && input[j] == '{') {
                var depth = 1
                var k = j + 1
                while (k < input.length && depth > 0) {
                    if (input[k] == '{') depth++ else if (input[k] == '}') depth--
                    k++
                }
                val rawInner = if (depth == 0) input.substring(j + 1, k - 1) else input.substring(j + 1)
                val inner = replaceUnicodeRootsForKatex(rawInner).trim()
                sb.append(cmd).append('{').append(inner.ifEmpty { "\\square" }).append('}')
                i = if (depth == 0) k else input.length
                continue
            } else if (j < input.length && (input[j].isDigit() || input[j].isLetter())) {
                val start = j
                while (j < input.length && (input[j].isDigit() || input[j] == '.')) j++
                if (j == start && input[j].isLetter()) j++
                val token = input.substring(start, j)
                sb.append(cmd).append('{').append(token).append('}')
                i = j
                continue
            }
            sb.append(cmd).append("{\\square}")
            i++
        } else {
            sb.append(ch)
            i++
        }
    }
    return sb.toString()
}

private val REGEX_KATEX_EMPTY_SQRT = Regex("""\\sqrt\s*(\[\s*3\s*\])?\s*\{\s*\}""")
private val REGEX_KATEX_EMPTY_POW = Regex("""\^\{\s*\}""")
private val REGEX_SUPERSCRIPTS = Regex("""[⁰¹²³⁴⁵⁶⁷⁸⁹]+""")
private val REGEX_MULTI_SPACE = Regex(""" {2,}""")

private fun mapUnicodeSuperscripts(raw: String): String = buildString(raw.length + 3) {
    append("^{")
    for (c in raw) {
        append(
            when (c) {
                '⁰' -> '0'
                '¹' -> '1'
                '²' -> '2'
                '³' -> '3'
                '⁴' -> '4'
                '⁵' -> '5'
                '⁶' -> '6'
                '⁷' -> '7'
                '⁸' -> '8'
                '⁹' -> '9'
                else -> c
            }
        )
    }
    append('}')
}

internal fun prepareKatexDisplayLatex(rawLatex: String, centerAlign: Boolean): String {
    var s = normalizeLatexForDisplay(rawLatex).trim()
    if (s.isEmpty()) return ""

    s = replaceUnicodeRootsForKatex(s)
        .replace(REGEX_KATEX_EMPTY_SQRT) { m ->
            if (m.groupValues[1].isNotEmpty()) "\\sqrt[3]{\\square}" else "\\sqrt{\\square}"
        }
        .replace(REGEX_KATEX_EMPTY_POW, "^{\\square}")
        .replace("−", "-")
        .replace("×", "\\times ")
        .replace("·", "\\cdot ")
        .replace("÷", "\\div ")
        .replace("±", "\\pm ")
        .replace("≤", "\\le ")
        .replace("≥", "\\ge ")
        .replace("≠", "\\ne ")
        .replace("≈", "\\approx ")
        .replace("⇒", "\\Rightarrow ")
        .replace("→", "\\to ")
        .replace("∞", "\\infty ")
        .replace("π", "\\pi ")
        .replace("°", "^{\\circ}")
        .replace(REGEX_SUPERSCRIPTS) { m -> mapUnicodeSuperscripts(m.value) }
        .replace(REGEX_MULTI_SPACE, " ")
        .trim()

    val hasExplicitEnv = s.contains("\\begin{cases}") ||
        s.contains("\\begin{matrix}") ||
        s.contains("\\begin{pmatrix}") ||
        s.contains("\\begin{bmatrix}") ||
        s.contains("\\begin{aligned}") ||
        s.contains("\\begin{gathered}")
    if (s.contains("\\\\") && !hasExplicitEnv) {
        val env = if (centerAlign) "gathered" else "aligned"
        s = "\\begin{$env} $s \\end{$env}"
    }
    return s
}

private fun colorToCssHex(color: Color): String {
    val rgb = color.toArgb() and 0x00FFFFFF
    return String.format("#%06X", rgb)
}

private val KATEX_HTML = """
<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link rel="stylesheet" href="https://katex.local/katex.min.css" />
  <script src="https://katex.local/katex.min.js"></script>
  <style>
    html, body {
      margin: 0;
      padding: 0;
      background: transparent;
      overflow-x: auto;
      overflow-y: hidden;
      -webkit-text-size-adjust: 100%;
    }
    #formula-root {
      width: 100%;
      box-sizing: border-box;
      padding: 4px 2px;
      line-height: 1.35;
      font-family: -apple-system, BlinkMacSystemFont, sans-serif;
    }
    .katex-display {
      margin: 0.15em 0 !important;
      overflow-x: auto;
      overflow-y: hidden;
    }
  </style>
</head>
<body>
  <div id="formula-root"></div>
  <script>
    var lastReportedHeight = -1;
    function measureAndReport(force) {
      var root = document.getElementById('formula-root');
      if (!root || !window.MathStepBridge) return;
      var h = Math.ceil(root.getBoundingClientRect().height);
      if (h > 0 && (force || h !== lastReportedHeight)) {
        lastReportedHeight = h;
        window.MathStepBridge.onRendered(h);
      }
    }
    if (typeof ResizeObserver !== 'undefined') {
      var ro = new ResizeObserver(function() { measureAndReport(false); });
      var rootEl = document.getElementById('formula-root');
      if (rootEl) ro.observe(rootEl);
    }
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(function() { measureAndReport(false); });
    }
    window.renderFormula = function(tex, colorHex, fontPx, centered) {
      var root = document.getElementById('formula-root');
      if (!root) return;
      root.style.color = colorHex;
      root.style.fontSize = fontPx + 'px';
      root.style.textAlign = centered ? 'center' : 'left';
      try {
        if (typeof katex !== 'undefined') {
          katex.render(tex, root, {
            displayMode: true,
            throwOnError: false,
            strict: false,
            trust: false
          });
        } else {
          root.textContent = tex;
        }
      } catch (e) {
        root.textContent = tex;
      }
      requestAnimationFrame(function() {
        measureAndReport(true);
        setTimeout(function() { measureAndReport(false); }, 60);
      });
    };
  </script>
</body>
</html>
""".trimIndent()

private class KatexRenderTracker {
    var lastJsCall: String? = null
    var notifiedReady: Boolean = false
    var lastHeightDp: Int = -1
}

private fun buildRenderJs(
    preparedLatex: String,
    textColorHex: String,
    fontSizePx: Float,
    centerAlign: Boolean
): String =
    "window.renderFormula(${JSONObject.quote(preparedLatex)}, ${JSONObject.quote(textColorHex)}, $fontSizePx, $centerAlign);"

/**
 * Offline WebView-backed KaTeX formula renderer serving WebJar assets directly from APK classpath.
 * Reports exact rendered CSS pixel height to Compose and invokes [onReady] once painted.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KaTeXFormulaView(
    latex: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
    centerAlign: Boolean = true,
    onReady: () -> Unit = {}
) {
    val preparedLatex = remember(latex, centerAlign) {
        prepareKatexDisplayLatex(latex, centerAlign)
    }
    val currentOnReady by rememberUpdatedState(onReady)
    val textColor = MaterialTheme.colorScheme.onSurface
    val textColorHex = remember(textColor) { colorToCssHex(textColor) }
    val fontSizePx = fontSize.value.coerceIn(11f, 34f)
    val latestPreparedLatex by rememberUpdatedState(preparedLatex)
    val latestTextColorHex by rememberUpdatedState(textColorHex)
    val latestFontSizePx by rememberUpdatedState(fontSizePx)
    val latestCenterAlign by rememberUpdatedState(centerAlign)
    var renderedHeightDp by remember { mutableIntStateOf(36) }
    var pageLoaded by remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val tracker = remember { KatexRenderTracker() }

    Box(modifier = modifier.fillMaxWidth()) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(renderedHeightDp.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    isFocusable = false
                    isFocusableInTouchMode = false
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = WebView.OVER_SCROLL_NEVER
                    settings.javaScriptEnabled = true
                    settings.loadWithOverviewMode = false
                    settings.useWideViewPort = false
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onRendered(heightPx: Int) {
                                mainHandler.post {
                                    val coerced = heightPx.coerceIn(26, 620)
                                    if (coerced != tracker.lastHeightDp) {
                                        tracker.lastHeightDp = coerced
                                        renderedHeightDp = coerced
                                    }
                                    if (!tracker.notifiedReady) {
                                        tracker.notifiedReady = true
                                        currentOnReady()
                                    }
                                }
                            }
                        },
                        "MathStepBridge"
                    )

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean = true

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse {
                            val uri = request?.url
                            if (uri != null && uri.scheme == "https" && uri.host == "katex.local") {
                                val path = uri.path?.trimStart('/').orEmpty()
                                KatexAssetLoader.loadResource(path)?.let { return it }
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    404,
                                    "Not Found",
                                    emptyMap(),
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            return WebResourceResponse(
                                "text/plain",
                                "UTF-8",
                                403,
                                "Forbidden",
                                emptyMap(),
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageLoaded = true
                            val js = buildRenderJs(
                                latestPreparedLatex,
                                latestTextColorHex,
                                latestFontSizePx,
                                latestCenterAlign
                            )
                            tracker.lastJsCall = js
                            tracker.notifiedReady = false
                            view?.evaluateJavascript(js, null)
                        }
                    }

                    loadDataWithBaseURL(
                        "https://katex.local/index.html",
                        KATEX_HTML,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            },
            update = { webView ->
                if (pageLoaded) {
                    val js = buildRenderJs(preparedLatex, textColorHex, fontSizePx, centerAlign)
                    if (js != tracker.lastJsCall) {
                        tracker.lastJsCall = js
                        tracker.notifiedReady = false
                        webView.evaluateJavascript(js, null)
                    }
                }
            },
            onRelease = { webView ->
                mainHandler.removeCallbacksAndMessages(null)
                webView.stopLoading()
                webView.removeJavascriptInterface("MathStepBridge")
                webView.destroy()
            }
        )
    }
}
