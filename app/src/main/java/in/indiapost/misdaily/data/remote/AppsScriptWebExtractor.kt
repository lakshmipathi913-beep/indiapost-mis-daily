package `in`.indiapost.misdaily.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import `in`.indiapost.misdaily.data.model.PliPortalSnapshot
import `in`.indiapost.misdaily.data.model.ReferenceSources
import `in`.indiapost.misdaily.data.model.TdPortalSnapshot
import `in`.indiapost.misdaily.data.model.TdTopBo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.time.Instant
import kotlin.coroutines.resume

/**
 * Automated offscreen WebView + JS DOM/Apps Script extractor for Google Apps Script web apps
 * that use google.script.run inside the sandboxed userCodeAppPanel iframe.
 */
class AppsScriptWebExtractor(private val context: Context) {

    suspend fun extractTdPortal(): TdPortalSnapshot? =
        withTimeoutOrNull(25_000L) {
            extractFromUrl(
                url = ReferenceSources.TD_INCENTIVE_EXEC,
                probeScript = TD_EXTRACTION_JS
            )?.let(::parseTdJson)
        }

    suspend fun extractPliPortal(): PliPortalSnapshot? =
        withTimeoutOrNull(25_000L) {
            extractFromUrl(
                url = ReferenceSources.PLI_RPLI_EXEC,
                probeScript = PLI_EXTRACTION_JS
            )?.let(::parsePliJson)
        }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun extractFromUrl(url: String, probeScript: String): String? =
        suspendCancellableCoroutine { cont ->
            val mainHandler = Handler(Looper.getMainLooper())
            mainHandler.post {
                val webView = WebView(context.applicationContext)
                var finished = false
                fun complete(result: String?) {
                    if (finished) return
                    finished = true
                    mainHandler.post {
                        webView.stopLoading()
                        webView.destroy()
                    }
                    if (cont.isActive) cont.resume(result)
                }

                webView.settings.javaScriptEnabled = true
                webView.settings.domStorageEnabled = true

                webView.addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onExtracted(jsonPayload: String) {
                        complete(jsonPayload)
                    }
                }, "AndroidBridge")

                val pollRunnable = object : Runnable {
                    var attempts = 0
                    override fun run() {
                        if (finished) return
                        attempts++
                        webView.evaluateJavascript(probeScript, null)
                        if (attempts < 18) {
                            mainHandler.postDelayed(this, 1_100L)
                        } else {
                            complete(null)
                        }
                    }
                }

                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                        super.onPageFinished(view, loadedUrl)
                        mainHandler.postDelayed(pollRunnable, 1_500L)
                    }
                }

                cont.invokeOnCancellation {
                    finished = true
                    mainHandler.post {
                        webView.stopLoading()
                        webView.destroy()
                    }
                }

                webView.loadUrl(url)
            }
        }

    private fun parseTdJson(raw: String): TdPortalSnapshot? = runCatching {
        val obj = JSONObject(raw)
        val topArr = obj.optJSONArray("topBos")
        val topBos = buildList {
            if (topArr != null) {
                for (i in 0 until topArr.length()) {
                    val item = topArr.optJSONObject(i) ?: continue
                    add(
                        TdTopBo(
                            rank = i + 1,
                            boName = item.optString("boName"),
                            soName = item.optString("soName"),
                            accounts = item.optInt("accounts"),
                            incentiveAmount = item.optDouble("incentive", 0.0)
                        )
                    )
                }
            }
        }
        TdPortalSnapshot(
            monthLabel = obj.optString("monthLabel"),
            statusText = obj.optString("statusText"),
            topBos = topBos,
            extractedAtIso = Instant.now().toString()
        )
    }.getOrNull()

    private fun parsePliJson(raw: String): PliPortalSnapshot? = runCatching {
        val obj = JSONObject(raw)
        val topArr = obj.optJSONArray("topBos")
        val topList = buildList {
            if (topArr != null) {
                for (i in 0 until topArr.length()) {
                    add(topArr.optString(i))
                }
            }
        }
        val soArr = obj.optJSONArray("soList")
        val soList = buildList {
            if (soArr != null) {
                for (i in 0 until soArr.length()) {
                    val v = soArr.optString(i)
                    if (v.isNotBlank() && v != "ALL") add(v)
                }
            }
        }
        PliPortalSnapshot(
            availableRange = obj.optString("availableRange"),
            metaStatus = obj.optString("metaStatus"),
            dueHeadline = obj.optString("dueHeadline"),
            topBos = topList,
            soList = soList,
            extractedAtIso = Instant.now().toString()
        )
    }.getOrNull()

    companion object {
        private val TD_EXTRACTION_JS = """
            (function() {
              try {
                function findDoc(w) {
                  if (w.document && w.document.getElementById('boTrack')) return w.document;
                  for (var i = 0; i < w.frames.length; i++) {
                    try {
                      var d = findDoc(w.frames[i]);
                      if (d) return d;
                    } catch(e) {}
                  }
                  return null;
                }
                var d = findDoc(window);
                if (!d) return;
                var st = (d.getElementById('status') || {}).innerText || '';
                var track = d.getElementById('boTrack');
                var items = track ? Array.from(track.querySelectorAll('.item')) : [];
                if (!items.length && (!st || st.indexOf('Loading') !== -1)) return;
                var topBos = items.map(function(el) {
                  var txt = el.innerText || '';
                  return { boName: txt, soName: '', accounts: 0, incentive: 0 };
                });
                var lbl = (d.getElementById('boTickerLbl') || {}).innerText || '';
                AndroidBridge.onExtracted(JSON.stringify({
                  monthLabel: lbl,
                  statusText: st,
                  topBos: topBos
                }));
              } catch (e) {}
            })();
        """.trimIndent()

        private val PLI_EXTRACTION_JS = """
            (function() {
              try {
                function findDoc(w) {
                  if (w.document && w.document.getElementById('metaBadge')) return w.document;
                  for (var i = 0; i < w.frames.length; i++) {
                    try {
                      var d = findDoc(w.frames[i]);
                      if (d) return d;
                    } catch(e) {}
                  }
                  return null;
                }
                var d = findDoc(window);
                if (!d) return;
                var meta = (d.getElementById('metaBadge') || {}).innerText || '';
                if (!meta || meta.indexOf('Loading') !== -1) return;
                var range = (d.getElementById('rangeBadge') || {}).innerText || '';
                var due = (d.getElementById('dueAlertHeadline') || {}).innerText || '';
                var ticker = d.getElementById('tickerTrack');
                var topBos = ticker ? Array.from(ticker.children).map(function(c){ return (c.innerText || '').trim(); }).filter(Boolean) : [];
                var soSel = d.getElementById('soSelect');
                var soList = soSel ? Array.from(soSel.options).map(function(o){ return o.value; }) : [];
                AndroidBridge.onExtracted(JSON.stringify({
                  availableRange: range,
                  metaStatus: meta,
                  dueHeadline: due,
                  topBos: topBos.slice(0, 10),
                  soList: soList
                }));
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
