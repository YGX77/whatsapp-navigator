package com.pocketbrowser.web

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.pocketbrowser.data.repo.SitePermission
import com.pocketbrowser.data.repo.SitePermissionRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A site asking for camera / microphone / location, waiting for the user's answer. */
data class SitePrompt(
    val id: Long,
    val origin: String,
    val types: List<SitePermission>,
    internal val answer: CompletableDeferred<Boolean>,
)

/**
 * Connects the process-scoped browser engine to whichever Activity is currently shown:
 * runtime permission requests, the file picker, external-app launches and the site
 * permission prompt.
 */
class ActivityBridge(
    private val app: Application,
    private val sitePermissions: SitePermissionRepository,
) {
    /** Set by MainActivity while it exists. */
    var runtimePermissionRequester: (suspend (Array<String>) -> Map<String, Boolean>)? = null
    var fileChooserLauncher: ((Intent, (Int, Intent?) -> Unit) -> Boolean)? = null
    var activityStarter: ((Intent) -> Unit)? = null

    private val _prompt = MutableStateFlow<SitePrompt?>(null)
    val prompt: StateFlow<SitePrompt?> = _prompt.asStateFlow()
    private var nextId = 1L

    fun answerPrompt(id: Long, allow: Boolean) {
        val p = _prompt.value ?: return
        if (p.id != id) return
        _prompt.value = null
        p.answer.complete(allow)
    }

    fun cancelPrompt(origin: String) {
        val p = _prompt.value ?: return
        if (p.origin == origin) {
            _prompt.value = null
            p.answer.complete(false)
        }
    }

    /**
     * Resolves a site's request: remembered decision, else ask the user; then makes sure the
     * app itself holds the matching Android runtime permission.
     */
    suspend fun requestSitePermissions(origin: String, types: List<SitePermission>, remember: Boolean): Boolean {
        val decisions = types.map { sitePermissions.decision(origin, it) }
        val siteAllowed = when {
            decisions.any { it == false } -> false
            decisions.all { it == true } -> true
            else -> {
                _prompt.value?.answer?.complete(false)
                val p = SitePrompt(nextId++, origin, types, CompletableDeferred())
                _prompt.value = p
                val allow = p.answer.await()
                if (remember) types.forEach { sitePermissions.set(origin, it, allow) }
                allow
            }
        }
        if (!siteAllowed) return false
        return ensureRuntime(types)
    }

    private suspend fun ensureRuntime(types: List<SitePermission>): Boolean {
        val needed = buildList {
            types.forEach {
                when (it) {
                    SitePermission.CAMERA -> add(Manifest.permission.CAMERA)
                    SitePermission.MICROPHONE -> add(Manifest.permission.RECORD_AUDIO)
                    SitePermission.LOCATION -> {
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                    SitePermission.PROTECTED_MEDIA -> Unit
                }
            }
        }
        val missing = needed.filter { !isGranted(it) }
        if (missing.isEmpty()) return true
        val requester = runtimePermissionRequester ?: return false
        val result = requester(missing.toTypedArray())
        return types.all { t ->
            when (t) {
                SitePermission.CAMERA -> isGranted(Manifest.permission.CAMERA) || result[Manifest.permission.CAMERA] == true
                SitePermission.MICROPHONE -> isGranted(Manifest.permission.RECORD_AUDIO) || result[Manifest.permission.RECORD_AUDIO] == true
                SitePermission.LOCATION -> isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
                    isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
                SitePermission.PROTECTED_MEDIA -> true
            }
        }
    }

    suspend fun requestNotificationPermission(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 33) return true
        val p = Manifest.permission.POST_NOTIFICATIONS
        if (isGranted(p)) return true
        val requester = runtimePermissionRequester ?: return false
        return requester(arrayOf(p))[p] == true
    }

    fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED

    fun launchFileChooser(intent: Intent, onResult: (Int, Intent?) -> Unit): Boolean =
        fileChooserLauncher?.invoke(intent, onResult) ?: false

    /** Starts another app (tel:, mailto:, intent:// links). Returns false if nothing handles it. */
    fun startExternal(intent: Intent): Boolean {
        return try {
            val starter = activityStarter
            if (starter != null) starter(intent) else app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
