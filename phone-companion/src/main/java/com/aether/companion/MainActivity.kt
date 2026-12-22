package com.aether.companion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.*
import android.widget.EditText

/** Shows the remote that the TV serves, so the tablet and iPhone look the same. */
class MainActivity : Activity() {
    private lateinit var web: WebView
    private var chosen: ValueCallback<Array<Uri>>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this).apply {
            fitsSystemWindows = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                    if (r.isForMainFrame) ask()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(v: WebView, done: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                    chosen = done
                    startActivityForResult(p.createIntent(), 1)
                    return true
                }
            }
        }
        setContentView(web)
        val host = getPreferences(MODE_PRIVATE).getString("host", "")!!
        if (host.isEmpty()) ask() else web.loadUrl("http://$host:8765/")
    }

    private fun ask() {
        val field = EditText(this).apply { setText(getPreferences(MODE_PRIVATE).getString("host", "")) }
        AlertDialog.Builder(this).setTitle("TV address").setView(field).setCancelable(false)
            .setPositiveButton("Connect") { _, _ ->
                val host = field.text.toString().trim()
                getPreferences(MODE_PRIVATE).edit().putString("host", host).apply()
                web.loadUrl("http://$host:8765/")
            }.show()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        chosen?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data))
        chosen = null
    }
}
