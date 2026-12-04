package com.pocketbrowser.web

import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.pocketbrowser.browser.TabManager
import com.pocketbrowser.data.repo.SitePermission

/** Page lifecycle and navigation policy for one tab. */
class TabWebViewClient(private val tabId: String, private val manager: TabManager) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        manager.shouldOverride(tabId, request.url, request.isForMainFrame, request.hasGesture(), request.isRedirect)

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        manager.onPageStarted(tabId, url.orEmpty(), favicon)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        manager.onPageFinished(tabId, url.orEmpty())
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        manager.onHistoryUpdated(tabId, url.orEmpty())
    }

    /** Certificate errors are never bypassed: the load is cancelled and the user is told. */
    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        manager.onSslError(tabId, error.url)
    }

    /** Returning true keeps the app alive if the shared WebView renderer dies or is killed. */
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        manager.onRendererGone(tabId)
        return true
    }
}

/** Title, progress, popups, permissions, file chooser and fullscreen for one tab. */
class TabChromeClient(private val tabId: String, private val manager: TabManager) : WebChromeClient() {

    override fun onProgressChanged(view: WebView, newProgress: Int) = manager.onProgress(tabId, newProgress)

    override fun onReceivedTitle(view: WebView, title: String?) = manager.onTitle(tabId, title.orEmpty())

    override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
        if (icon != null) manager.onIcon(tabId, icon)
    }

    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean =
        manager.onCreateWindow(tabId, isUserGesture, resultMsg)

    override fun onCloseWindow(window: WebView) = manager.closeFromPage(tabId)

    override fun onPermissionRequest(request: PermissionRequest) {
        val types = request.resources.mapNotNull {
            when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> SitePermission.CAMERA
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> SitePermission.MICROPHONE
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> SitePermission.PROTECTED_MEDIA
                else -> null
            }
        }
        val grantable = request.resources.filter {
            it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
        }
        if (types.isEmpty()) {
            request.deny()
            return
        }
        val origin = request.origin.toString().trimEnd('/')
        manager.requestSitePermission(tabId, origin, types) { granted ->
            try {
                if (granted) request.grant(grantable.toTypedArray()) else request.deny()
            } catch (_: IllegalStateException) {
                // Request already resolved or cancelled by the page.
            }
        }
    }

    override fun onPermissionRequestCanceled(request: PermissionRequest) {
        manager.cancelSitePermission(request.origin.toString().trimEnd('/'))
    }

    override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
        val o = origin.trimEnd('/')
        manager.requestSitePermission(tabId, o, listOf(SitePermission.LOCATION)) { granted ->
            callback.invoke(origin, granted, false)
        }
    }

    override fun onGeolocationPermissionsHidePrompt() = Unit

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean = manager.showFileChooser(filePathCallback, fileChooserParams)

    override fun onShowCustomView(view: View, callback: CustomViewCallback) = manager.enterFullscreen(view, callback)

    override fun onHideCustomView() = manager.exitFullscreen()

    /** Transparent poster instead of WebView's grey placeholder on audio/video elements. */
    override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
}
