package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.EditorialSpacing
import com.example.ui.theme.StixTwoMathFontFamily
import org.json.JSONObject

private object KatexRuntimeCache {
    val heightDpCache = LruCache<String, Float>(256)

    @Volatile
    private var verifiedAssetsResult: Result<Boolean>? = null

    fun verifyAssets(context: Context): Result<Boolean> {
        verifiedAssetsResult?.let { return it }
        val result = runCatching {
            val required = listOf(
                "katex/katex.min.js",
                "katex/katex.min.css"
            )
            for (assetPath in required) {
                context.assets.open(assetPath).use { stream ->
                    if (stream.read() == -1) {
                        error("Bundled KaTeX asset is empty: $assetPath")
                    }
                }
            }
            true
        }
        verifiedAssetsResult = result
        return result
    }
}

private class KatexJsBridge(
    private val mainHandler: Handler,
    private val onMeasuredDp: (Float) -> Unit,
    private val onParseError: (String) -> Unit
) {
    @JavascriptInterface
    fun onContentMeasured(cssHeightPx: Float) {
        if (cssHeightPx > 0f && cssHeightPx.isFinite()) {
            mainHandler.post {
                onMeasuredDp(cssHeightPx)
            }
        }
    }

    @JavascriptInterface
    fun onRenderError(errorMessage: String) {
        mainHandler.post {
            onParseError(errorMessage.ifBlank { "KaTeX parse error" })
        }
    }
}

/**
 * Borderless textbook display-math band giving standalone LaTeX equations and multi-line proofs
 * gentle tonal separation, symmetric margins, and horizontal scroll safety.
 */
@Composable
fun EditorialDisplayMathBand(
    latex: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    alignStart: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bandColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.24f else 0.30f)
    Surface(
        color = bandColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        KatexEquationView(
            latex = latex,
            style = style.copy(fontFamily = StixTwoMathFontFamily),
            color = color,
            alignStart = alignStart,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = EditorialSpacing.DisplayMathInnerPaddingH,
                    vertical = EditorialSpacing.DisplayMathInnerPaddingV
                )
        )
    }
}

/**
 * Renders structural LaTeX display math dynamically using the offline KaTeX engine
 * bundled under assets/katex/. Zero network dependency, dynamic Material 3 color &
 * fontScale resolution, cached DOM height measurement, and transparent error reporting.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KatexEquationView(
    latex: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    compact: Boolean = false,
    alignStart: Boolean = false
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val assetCheck = remember(context) { KatexRuntimeCache.verifyAssets(context) }
    val resolvedColor = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    val resolvedFontSizeSp = (if (compact) {
        resolveEquationFontSizeSp(style.fontSize) * 0.92f
    } else {
        resolveEquationFontSizeSp(style.fontSize)
    }) * density.fontScale

    val sanitizedLatex = remember(latex) { sanitizeKatexLatex(latex) }
    val cacheKey = remember(sanitizedLatex, resolvedFontSizeSp, compact) {
        "${sanitizedLatex.hashCode()}_${resolvedFontSizeSp.toInt()}_${if (compact) "c" else "d"}"
    }

    var measuredHeightDp by remember(cacheKey) {
        mutableFloatStateOf(KatexRuntimeCache.heightDpCache.get(cacheKey) ?: if (compact) 30f else 48f)
    }
    var katexError by remember(sanitizedLatex) { mutableStateOf<String?>(null) }

    val assetException = assetCheck.exceptionOrNull()
    if (assetException != null) {
        KatexErrorNotice(
            rawLatex = sanitizedLatex,
            errorMessage = "KaTeX runtime asset check failed: ${assetException.localizedMessage ?: "missing assets"}",
            modifier = modifier
        )
        return
    }

    if (katexError != null) {
        KatexErrorNotice(
            rawLatex = sanitizedLatex,
            errorMessage = "LaTeX parse error: $katexError",
            modifier = modifier
        )
        return
    }

    val cssRgba = remember(resolvedColor) { colorToCssRgba(resolvedColor) }
    val quotedLatex = remember(sanitizedLatex) { JSONObject.quote(sanitizedLatex) }
    val htmlDocument = remember(quotedLatex, cssRgba, resolvedFontSizeSp, compact, alignStart) {
        buildKatexHtml(
            quotedLatex = quotedLatex,
            cssColor = cssRgba,
            fontSizePx = resolvedFontSizeSp,
            compact = compact,
            alignStart = alignStart
        )
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(quotedLatex, cssRgba, resolvedFontSizeSp, pageLoaded) {
        val wv = webViewRef
        if (wv != null && pageLoaded) {
            wv.evaluateJavascript(
                "window.renderCognivaMath($quotedLatex, '$cssRgba', $resolvedFontSizeSp);",
                null
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("CognivaKatexBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("katex_equation_card")
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = true
                    overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS

                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = true
                    settings.domStorageEnabled = false
                    settings.textZoom = 100
                    settings.useWideViewPort = false
                    settings.loadWithOverviewMode = false
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false

                    val bridge = KatexJsBridge(
                        mainHandler = mainHandler,
                        onMeasuredDp = { heightCss ->
                            val clamped = if (compact) {
                                (heightCss + 4f).coerceIn(24f, 360f)
                            } else {
                                (heightCss + 10f).coerceIn(36f, 640f)
                            }
                            measuredHeightDp = clamped
                            KatexRuntimeCache.heightDpCache.put(cacheKey, clamped)
                        },
                        onParseError = { err ->
                            katexError = err
                        }
                    )
                    addJavascriptInterface(bridge, "CognivaKatexBridge")

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageLoaded = true
                        }
                    }

                    loadDataWithBaseURL(
                        "file:///android_asset/katex/",
                        htmlDocument,
                        "text/html",
                        "utf-8",
                        null
                    )
                    webViewRef = this
                }
            },
            update = { view ->
                webViewRef = view
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 0.dp else 4.dp,
                    vertical = if (compact) 0.dp else 2.dp
                )
                .height(measuredHeightDp.dp)
        )
    }
}

@Composable
private fun KatexErrorNotice(
    rawLatex: String,
    errorMessage: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("katex_error_notice")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = rawLatex,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

private val TEXT_MODE_MATH_COMMANDS = listOf(
    "\\rightleftharpoons" to "⇌",
    "\\longrightarrow" to "→",
    "\\Longrightarrow" to "⟹",
    "\\rightarrow" to "→",
    "\\Rightarrow" to "⟹",
    "\\approx" to "≈",
    "\\degree" to "°",
    "\\Omega" to "Ω",
    "\\omega" to "ω",
    "\\Delta" to "Δ",
    "\\delta" to "δ",
    "\\Theta" to "Θ",
    "\\theta" to "θ",
    "\\Sigma" to "Σ",
    "\\sigma" to "σ",
    "\\Lambda" to "Λ",
    "\\lambda" to "λ",
    "\\alpha" to "α",
    "\\beta" to "β",
    "\\gamma" to "γ",
    "\\Gamma" to "Γ",
    "\\varepsilon" to "ε",
    "\\epsilon" to "ε",
    "\\varphi" to "φ",
    "\\phi" to "φ",
    "\\Phi" to "Φ",
    "\\tau" to "τ",
    "\\rho" to "ρ",
    "\\eta" to "η",
    "\\nu" to "ν",
    "\\mu" to "μ",
    "\\pi" to "π",
    "\\Pi" to "Π",
    "\\psi" to "ψ",
    "\\Psi" to "Ψ",
    "\\kappa" to "κ",
    "\\times" to "×",
    "\\cdot" to "·",
    "\\div" to "÷",
    "\\pm" to "±",
    "\\mp" to "∓",
    "\\leq" to "≤",
    "\\le" to "≤",
    "\\geq" to "≥",
    "\\ge" to "≥",
    "\\neq" to "≠",
    "\\ne" to "≠",
    "\\equiv" to "≡",
    "\\infty" to "∞",
    "\\circ" to "°",
    "\\to" to "→"
)

private val TEXT_MODE_COMMANDS = setOf("\\text", "\\textrm", "\\textsf", "\\textbf", "\\textit", "\\mbox")

/**
 * Normalizes math-mode control sequences trapped inside KaTeX text-mode commands
 * (e.g., `\text{ \Omega}` -> `\text{ Ω}`) so KaTeX renders crisp upright symbols
 * instead of failing with `Undefined control sequence`.
 */
internal fun sanitizeKatexLatex(rawLatex: String): String {
    val cleaned = com.example.domain.math.MathDelimiterSanitizer.sanitizeDisplayLatex(rawLatex)
    if (!cleaned.contains('\\')) return cleaned
    val out = StringBuilder(cleaned.length)
    var i = 0
    val len = cleaned.length
    while (i < len) {
        val matchedCmd = if (cleaned[i] == '\\') {
            TEXT_MODE_COMMANDS.firstOrNull { cmd ->
                cleaned.startsWith(cmd, i) &&
                    cleaned.getOrNull(i + cmd.length)?.let { !it.isLetter() } != false
            }
        } else {
            null
        }
        if (matchedCmd != null) {
            var cursor = i + matchedCmd.length
            while (cursor < len && cleaned[cursor] == ' ') cursor++
            if (cursor < len && cleaned[cursor] == '{') {
                val close = findKatexMatchingBrace(cleaned, cursor)
                if (close > cursor) {
                    val inner = cleaned.substring(cursor + 1, close)
                    var sanitizedInner = inner
                    for ((cmd, sym) in TEXT_MODE_MATH_COMMANDS) {
                        sanitizedInner = Regex("""${Regex.escape(cmd)}(?![A-Za-z])""").replace(sanitizedInner, sym)
                    }
                    // Also handle \mathrm{\Omega} nested or plain \text{ }^\circ -> safe
                    out.append(matchedCmd).append('{').append(sanitizedInner).append('}')
                    i = close + 1
                    continue
                }
            }
        }
        out.append(cleaned[i])
        i++
    }
    return out.toString()
}

private fun findKatexMatchingBrace(text: String, openIndex: Int): Int {
    var depth = 0
    var i = openIndex
    while (i < text.length) {
        when (text[i]) {
            '\\' -> i++
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) return i
            }
        }
        i++
    }
    return -1
}

private fun resolveEquationFontSizeSp(fontSize: TextUnit): Float {
    val base = if (fontSize.isSpecified) fontSize.value else 15f
    return (base * 1.12f).coerceIn(14.5f, 24f)
}

private fun colorToCssRgba(color: Color): String {
    val argb = color.toArgb()
    val a = ((argb ushr 24) and 0xFF) / 255f
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return "rgba($r, $g, $b, $a)"
}

private fun buildKatexHtml(
    quotedLatex: String,
    cssColor: String,
    fontSizePx: Float,
    compact: Boolean = false,
    alignStart: Boolean = false
): String = """
<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link rel="stylesheet" href="katex.min.css" />
  <script src="katex.min.js"></script>
  <script src="mhchem.min.js"></script>
  <style>
    * { box-sizing: border-box; }
    html, body {
      margin: 0;
      padding: 0;
      background: transparent;
      overflow: hidden;
    }
    #math-scroll {
      width: 100%;
      overflow-x: auto;
      overflow-y: hidden;
      -webkit-overflow-scrolling: touch;
      padding: ${if (compact) "2px 0" else "6px 4px"};
    }
    #math-root {
      color: $cssColor;
      font-size: ${fontSizePx}px;
      line-height: 1.48;
      text-align: ${if (alignStart) "left" else "center"};
      min-width: min-content;
    }
    .katex-display {
      margin: 0 !important;
      padding: ${if (compact) "0" else "6px 4px"};
      ${if (alignStart) "text-align: left !important;" else ""}
    }
    .katex {
      font-size: ${if (compact) "1.02em" else "1.10em"};
    }
    .katex-display > .katex {
      line-height: 1.5;
    }
    .katex .mtable .mtr > td {
      padding-top: 0.22em;
      padding-bottom: 0.22em;
    }
    .katex .frac-line {
      border-bottom-width: 0.055em;
    }
  </style>
</head>
<body>
  <div id="math-scroll">
    <div id="math-root"></div>
  </div>
  <script>
    function reportMeasuredHeight() {
      var scrollEl = document.getElementById('math-scroll');
      if (!scrollEl || !window.CognivaKatexBridge) return;
      var rect = scrollEl.getBoundingClientRect();
      var h = Math.max(rect.height, scrollEl.scrollHeight);
      if (h > 0) {
        window.CognivaKatexBridge.onContentMeasured(h);
      }
    }

    window.renderCognivaMath = function(latex, colorCss, fontPx) {
      var root = document.getElementById('math-root');
      if (!root) return;
      root.style.color = colorCss;
      root.style.fontSize = fontPx + 'px';
      try {
        katex.render(latex, root, {
          displayMode: ${if (compact) "false" else "true"},
          throwOnError: true,
          strict: 'ignore',
          trust: false
        });
        requestAnimationFrame(function() {
          reportMeasuredHeight();
          setTimeout(reportMeasuredHeight, 60);
        });
      } catch (e) {
        if (window.CognivaKatexBridge) {
          window.CognivaKatexBridge.onRenderError(e && e.message ? e.message : String(e));
        }
      }
    };

    if (typeof ResizeObserver !== 'undefined') {
      var ro = new ResizeObserver(function() { reportMeasuredHeight(); });
      ro.observe(document.getElementById('math-scroll'));
    }

    window.addEventListener('load', function() {
      window.renderCognivaMath($quotedLatex, '$cssColor', $fontSizePx);
    });
  </script>
</body>
</html>
""".trimIndent()
