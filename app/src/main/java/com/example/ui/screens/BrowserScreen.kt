package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.util.openExternalUrl
import com.example.util.resolveOmniboxUrl
import org.json.JSONTokener

private const val EXTRACT_PAGE_JS = """
(function() {
  try {
    var titleEl = document.getElementById('productTitle') || document.querySelector('h1');
    var title = titleEl ? titleEl.innerText.trim() : document.title;
    var priceEl = document.querySelector('.a-price .a-offscreen') || document.getElementById('priceblock_ourprice') || document.getElementById('priceblock_dealprice');
    var price = priceEl ? priceEl.innerText.trim() : '';
    var ratingEl = document.querySelector('[data-hook="rating-out-of-text"]') || document.querySelector('.a-icon-alt');
    var rating = ratingEl ? ratingEl.innerText.trim() : '';
    var reviewsEl = document.getElementById('acrCustomerReviewText');
    var reviews = reviewsEl ? reviewsEl.innerText.trim() : '';
    var bulletsEl = document.getElementById('feature-bullets');
    var bullets = bulletsEl ? bulletsEl.innerText.trim().slice(0, 1800) : '';
    var bodyText = document.body ? document.body.innerText.replace(/\s+/g, ' ').trim().slice(0, 3800) : '';
    return JSON.stringify({
      title: title || '',
      url: location.href || '',
      excerpt: [
        price ? ('Detected Price: ' + price) : '',
        (rating || reviews) ? ('Rating: ' + rating + ' ' + reviews) : '',
        bullets ? ('Highlights: ' + bullets) : '',
        bodyText
      ].filter(Boolean).join('\n')
    });
  } catch (e) {
    return JSON.stringify({ title: document.title || '', url: location.href || '', excerpt: '' });
  }
})();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    marketplace: String,
    targetUrl: String?,
    onTargetUrlConsumed: () -> Unit,
    onAnalyzePage: (title: String, url: String, excerpt: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val homeUrl = remember(marketplace) { "https://www.${marketplace.ifBlank { "amazon.com" }}" }

    var addressText by remember(homeUrl) { mutableStateOf(homeUrl) }
    var currentUrl by remember(homeUrl) { mutableStateOf(homeUrl) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(targetUrl, webViewRef) {
        if (!targetUrl.isNullOrBlank() && webViewRef != null) {
            webViewRef?.loadUrl(targetUrl)
            addressText = targetUrl
            onTargetUrlConsumed()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Omnibox & Controls
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            placeholder = { Text("Search Amazon, paste URL or ASIN") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    val resolved = resolveOmniboxUrl(addressText, marketplace)
                                    webViewRef?.loadUrl(resolved)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_omnibox_input")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = { webViewRef?.reload() },
                            modifier = Modifier.testTag("browser_reload_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reload page")
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { webViewRef?.goBack() },
                                enabled = canGoBack
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Browser back"
                                )
                            }
                            IconButton(
                                onClick = { webViewRef?.goForward() },
                                enabled = canGoForward
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Browser forward"
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "On-demand capture only",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { openExternalUrl(context, currentUrl) },
                            modifier = Modifier.testTag("browser_open_external_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open current page in Amazon app or external browser"
                            )
                        }
                    }
                }
            }

            if (isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }

            // Embedded Android WebView for browsing Amazon web pages
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                isLoading = newProgress < 100
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val reqUri = request?.url ?: return false
                                val scheme = reqUri.scheme?.lowercase()
                                return if (scheme == "http" || scheme == "https") {
                                    false
                                } else {
                                    // Safely hand off amazon:// or intent:// links to external apps
                                    openExternalUrl(ctx, reqUri.toString())
                                    true
                                }
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressText = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    addressText = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }
                        }

                        loadUrl(targetUrl ?: homeUrl)
                        webViewRef = this
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }

        ExtendedFloatingActionButton(
            onClick = {
                val wv = webViewRef
                if (wv == null) {
                    onAnalyzePage("", currentUrl, "")
                } else {
                    wv.evaluateJavascript(EXTRACT_PAGE_JS) { raw ->
                        val parsedJson = try {
                            val unquoted = JSONTokener(raw ?: "{}").nextValue() as? String ?: "{}"
                            org.json.JSONObject(unquoted)
                        } catch (_: Exception) {
                            org.json.JSONObject()
                        }
                        onAnalyzePage(
                            parsedJson.optString("title", wv.title.orEmpty()),
                            parsedJson.optString("url", wv.url.orEmpty()),
                            parsedJson.optString("excerpt", "")
                        )
                    }
                }
            },
            icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
            text = { Text("Analyze Page with AI") },
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 18.dp)
                .testTag("analyze_page_ai_fab")
        )
    }
}
