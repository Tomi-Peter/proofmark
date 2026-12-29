package com.tomipeter.proofmark

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.*
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    inner class AddressBridge {
        @JavascriptInterface fun getJibun(lat: Double, lng: Double): String {
            return try {
                @Suppress("DEPRECATION") val list = Geocoder(this@MainActivity, Locale.KOREA).getFromLocation(lat, lng, 1)
                val a = list?.firstOrNull() ?: return ""
                var line = a.getAddressLine(0) ?: return ""
                line = line.removePrefix("대한민국 ").removePrefix("경기도 ")
                line
            } catch (e: Exception) { "" }
        }
    }
    inner class Bridge {
        private val saved = mutableListOf<File>()
        @JavascriptInterface fun clearPhotos() { saved.clear() }
        @JavascriptInterface fun addPhoto(dataUrl: String, name: String) {
            try {
                val dir = File(cacheDir, "shared").apply { mkdirs() }
                val f = File(dir, name)
                f.writeBytes(Base64.decode(dataUrl.substringAfter("base64,"), Base64.DEFAULT))
                saved.add(f)
            } catch (e: Exception) { runOnUiThread { Toast.makeText(this@MainActivity, "사진 저장 실패: " + e.message, Toast.LENGTH_LONG).show() } }
        }
        @JavascriptInterface fun shareSaved(text: String) {
            runOnUiThread {
                try {
                    val uris = ArrayList(saved.map { FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", it) })
                    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, uris[0]); putExtra(Intent.EXTRA_TEXT, text)
                    } else Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/jpeg"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris); putExtra(Intent.EXTRA_TEXT, text)
                    }
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(Intent.createChooser(intent, "공유"))
                } catch (e: Exception) { Toast.makeText(this@MainActivity, "공유 실패: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
        @JavascriptInterface fun shareText(text: String) {
            runOnUiThread {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
                }, "공유"))
            }
        }
        @JavascriptInterface fun sharePhotos(json: String, text: String, namesJson: String = "[]") {
            runOnUiThread {
                try {
                    val arr = JSONArray(json); val uris = arrayListOf<Uri>()
                    val dir = File(cacheDir, "shared").apply { mkdirs() }
                    for (i in 0 until arr.length()) {
                        val data = arr.getString(i).substringAfter("base64,")
                        val names = JSONArray(namesJson); val f = File(dir, if (i < names.length()) names.getString(i) else "photo_$i.jpg")
                        f.writeBytes(Base64.decode(data, Base64.DEFAULT))
                        uris.add(FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", f))
                    }
                    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, uris[0]); putExtra(Intent.EXTRA_TEXT, text)
                    } else Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/jpeg"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris); putExtra(Intent.EXTRA_TEXT, text)
                    }
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(Intent.createChooser(intent, "공유"))
                } catch (e: Exception) { Toast.makeText(this@MainActivity, "공유 실패: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (perms.isNotEmpty()) ActivityCompat.requestPermissions(this, perms.toTypedArray(), 1)

        web = WebView(this)
        setContentView(web)
        web.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true; databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false; allowFileAccess = true; allowContentAccess = true
            setGeolocationEnabled(true); loadsImagesAutomatically = true; cacheMode = WebSettings.LOAD_NO_CACHE
        }
        web.addJavascriptInterface(Bridge(), "AndroidShare"); web.addJavascriptInterface(AddressBridge(), "AndroidAddress")
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { request.grant(request.resources) }
            }
            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                callback.invoke(origin, true, false)
            }
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(null); fileCallback = callback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "image/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true); addCategory(Intent.CATEGORY_OPENABLE)
                }
                startActivityForResult(Intent.createChooser(intent, "사진 선택"), 2)
                return true
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (url.startsWith("https://tomi-peter.github.io/proofmark") || url.contains("maps.google.com") || url.contains("google.com/maps")) return false
                return try {
                    val intent = if (url.startsWith("intent://")) Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                        else Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    startActivity(intent); true
                } catch (e: Exception) { Toast.makeText(this@MainActivity, "앱을 열 수 없습니다", Toast.LENGTH_SHORT).show(); true }
            }
            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript("""
                    navigator.canShare=()=>true;navigator.share=async d=>{
                      if(d.files&&d.files.length){
                        let urls=[];for(let f of d.files){urls.push(await new Promise(r=>{let fr=new FileReader();fr.onload=()=>r(fr.result);fr.readAsDataURL(f)}))}
                        AndroidShare.sharePhotos(JSON.stringify(urls),d.text||'',JSON.stringify(d.files.map(f=>f.name)));
                      }else AndroidShare.shareText(d.text||'');
                    };
                """.trimIndent(), null)
            }
        }
        web.setDownloadListener { url, _, contentDisposition, _, _ ->
            if (url.startsWith("data:")) {
                try {
                    val bytes = Base64.decode(url.substringAfter("base64,"), Base64.DEFAULT)
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, Regex("filename=\"?([^\";]+)").find(contentDisposition ?: "")?.groupValues?.get(1) ?: "photo_${System.currentTimeMillis()}.jpg")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BangchiKick")
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                } catch (e: Exception) { }
            }
        }
        web.loadUrl("https://tomi-peter.github.io/proofmark/?app=1&t=" + System.currentTimeMillis())
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 2) {
            val uris = mutableListOf<Uri>()
            if (resultCode == RESULT_OK && data != null) {
                data.clipData?.let { for (i in 0 until it.itemCount) uris.add(it.getItemAt(i).uri) }
                if (uris.isEmpty()) data.data?.let { uris.add(it) }
            }
            fileCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
            fileCallback = null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (web.canGoBack()) web.goBack() else super.onBackPressed() }
}
