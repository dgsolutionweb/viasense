package com.scanner.obd.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import java.net.URL
import kotlin.concurrent.thread

data class WebPlayback(
    val site: String,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val artUrl: String,
    val art: Bitmap?,
)

// Android's WebView tells the system nothing about what a page plays, so the page is asked directly.
private const val WATCH_MEDIA = """
(function () {
  if (window.__scannerCommand) return;
  var handlers = {};
  if (!('mediaSession' in navigator)) {
    window.MediaMetadata = function (init) { Object.assign(this, init); };
    Object.defineProperty(navigator, 'mediaSession', { value: {
      metadata: null, playbackState: 'none',
      setActionHandler: function (name, run) { handlers[name] = run; },
      setPositionState: function () {}
    } });
  } else {
    var original = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
    navigator.mediaSession.setActionHandler = function (name, run) { handlers[name] = run; original(name, run); };
  }
  var current = null;
  function find() {
    var all = Array.prototype.slice.call(document.querySelectorAll('video,audio'));
    var sounding = all.filter(function (m) { return !m.paused && !m.muted; })[0];
    if (sounding) current = sounding;
    if (current && !current.isConnected) current = null;
    return current;
  }
  var buttons = {
    nexttrack: ['.ytp-next-button', '.next-button', '[data-testid="control-button-skip-forward"]'],
    previoustrack: ['.ytp-prev-button', '.previous-button', '[data-testid="control-button-skip-back"]']
  };
  function skip(name) {
    if (handlers[name]) return handlers[name]({ action: name });
    for (var i = 0; i < buttons[name].length; i++) {
      var button = document.querySelector(buttons[name][i]);
      if (button) return button.click();
    }
  }
  window.__scannerCommand = function (action) {
    var media = find();
    if (action === 'next') return skip('nexttrack');
    if (action === 'previous') return skip('previoustrack');
    if (media) media.paused ? media.play() : media.pause();
  };
  setInterval(function () {
    var media = find();
    var meta = navigator.mediaSession.metadata || {};
    var art = meta.artwork && meta.artwork.length ? meta.artwork[meta.artwork.length - 1].src : '';
    ScannerMedia.report(JSON.stringify({
      has: !!media, playing: !!media && !media.paused,
      title: meta.title || document.title, artist: meta.artist || location.hostname.replace(/^(www|m|open|music)\./, ''), art: art
    }));
  }, 1000);
})();
"""

/**
 * Streaming sites opened inside the app. Android does not let one app draw another app inside it, so
 * the web versions are what can live here. Each site keeps its own WebView, so playback survives tab
 * changes.
 */
class WebTabs(private val context: Context) {
    private val views = mutableMapOf<String, WebView>()

    /** a page that asked for full screen (a video) */
    var fullscreen by mutableStateOf<View?>(null)
        private set
    private var fullscreenDone: WebChromeClient.CustomViewCallback? = null

    private val reports = mutableMapOf<String, WebPlayback>()
    private var lastHeard: String? = null
    private val main = Handler(Looper.getMainLooper())

    /** what a site is playing (or has paused), for the home screen */
    var nowPlaying by mutableStateOf<WebPlayback?>(null)
        private set

    @SuppressLint("SetJavaScriptEnabled")
    fun view(url: String): WebView = views.getOrPut(url) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            CookieManager.getInstance().setAcceptCookie(true)
            addJavascriptInterface(Reporter(url), "ScannerMedia")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, page: String) {
                    view.evaluateJavascript(WATCH_MEDIA, null)
                }

                // links that ask for another app (intent://, market://) stay where they are
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.scheme !in setOf("http", "https")
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    fullscreen = view
                    fullscreenDone = callback
                }

                override fun onHideCustomView() {
                    fullscreen = null
                    fullscreenDone = null
                }

                // protected (DRM) playback is all a site gets; camera and microphone are refused
                override fun onPermissionRequest(request: PermissionRequest) {
                    val drm = request.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
                    if (drm.isEmpty()) request.deny() else request.grant(drm.toTypedArray())
                }
            }
            loadUrl(url)
        }
    }

    /** Receives the page's state once a second. It can only describe a track, nothing else. */
    private inner class Reporter(private val site: String) {
        @JavascriptInterface
        fun report(json: String) {
            val data = runCatching { JSONObject(json) }.getOrNull() ?: return
            main.post { onReport(site, data) }
        }
    }

    private fun onReport(site: String, data: JSONObject) {
        if (site !in views) return
        val title = cleanWebTitle(data.optString("title").take(200))
        if (!data.optBoolean("has") || title.isEmpty()) {
            reports.remove(site)
        } else {
            val playing = data.optBoolean("playing")
            val art = data.optString("art")
            val previous = reports[site]
            reports[site] = WebPlayback(
                site = site,
                title = title,
                artist = data.optString("artist").take(200),
                isPlaying = playing,
                artUrl = art,
                art = previous?.art?.takeIf { previous.artUrl == art },
            )
            if (playing) lastHeard = site
            if (previous?.artUrl != art) loadArt(site, art)
        }
        publish()
    }

    private fun publish() {
        nowPlaying = reports.values.firstOrNull { it.isPlaying } ?: reports[lastHeard]
    }

    private fun loadArt(site: String, url: String) {
        if (!url.startsWith("https://")) return
        thread {
            val bitmap = runCatching {
                URL(url).openStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull() ?: return@thread
            main.post {
                reports[site]?.takeIf { it.artUrl == url }?.let {
                    reports[site] = it.copy(art = bitmap)
                    publish()
                }
            }
        }
    }

    private fun command(action: String) {
        val site = nowPlaying?.site ?: return
        views[site]?.evaluateJavascript("window.__scannerCommand && window.__scannerCommand('$action')", null)
    }

    fun toggle() = command("toggle")
    fun next() = command("next")
    fun previous() = command("previous")

    fun exitFullscreen() {
        fullscreenDone?.onCustomViewHidden()
        fullscreen = null
        fullscreenDone = null
    }

    /** Stops picture and sound of every open site. */
    fun pauseAll() {
        views.values.forEach {
            it.evaluateJavascript("document.querySelectorAll('video,audio').forEach(m=>m.pause())", null)
        }
    }

    fun release() {
        views.values.forEach {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        views.clear()
        reports.clear()
        nowPlaying = null
    }
}

@Composable
fun WebTab(tabs: WebTabs, url: String, modifier: Modifier = Modifier) {
    val web = tabs.view(url)
    BackHandler(enabled = tabs.fullscreen == null && web.canGoBack()) { web.goBack() }
    androidx.compose.runtime.key(url) {
        AndroidView(
            factory = { web.also { (it.parent as? ViewGroup)?.removeView(it) } },
            modifier = modifier,
        )
    }
}
