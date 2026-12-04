package com.pocketbrowser

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketbrowser.data.settings.ThemeMode
import com.pocketbrowser.ui.BrowserViewModel
import com.pocketbrowser.ui.PocketRoot
import com.pocketbrowser.ui.theme.PocketTheme
import kotlinx.coroutines.CompletableDeferred

class MainActivity : ComponentActivity() {

    private val container get() = (application as PocketApp).container
    private val vm: BrowserViewModel by viewModels { BrowserViewModel.factory(container) }

    private var pendingPermissions: CompletableDeferred<Map<String, Boolean>>? = null
    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            pendingPermissions?.complete(result)
            pendingPermissions = null
        }

    private var pendingFileResult: ((Int, Intent?) -> Unit)? = null
    private val fileLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            pendingFileResult?.invoke(result.resultCode, result.data)
            pendingFileResult = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container.tabManager.attachActivity(this)
        connectBridge()

        if (savedInstanceState == null) vm.start(intent) else vm.start(null)

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            PocketTheme(dark = dark) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    PocketRoot(vm = vm, onExit = { moveTaskToBack(true) })
                }
            }
        }
    }

    private fun connectBridge() {
        val bridge = container.bridge
        bridge.runtimePermissionRequester = { perms ->
            val deferred = CompletableDeferred<Map<String, Boolean>>()
            pendingPermissions?.complete(emptyMap())
            pendingPermissions = deferred
            permissionLauncher.launch(perms)
            deferred.await()
        }
        bridge.fileChooserLauncher = { intent, onResult ->
            pendingFileResult?.invoke(RESULT_CANCELED, null)
            pendingFileResult = onResult
            try {
                fileLauncher.launch(intent)
                true
            } catch (_: Exception) {
                pendingFileResult = null
                false
            }
        }
        bridge.activityStarter = { startActivity(it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.handleIntent(intent)
    }

    override fun onDestroy() {
        val bridge = container.bridge
        bridge.runtimePermissionRequester = null
        bridge.fileChooserLauncher = null
        bridge.activityStarter = null
        pendingPermissions?.complete(emptyMap())
        pendingFileResult?.invoke(RESULT_CANCELED, null)
        container.tabManager.detachActivity(this)
        super.onDestroy()
    }

    companion object {
        const val ACTION_OPEN_WHATSAPP = "com.pocketbrowser.action.OPEN_WHATSAPP"
        const val ACTION_NEW_TAB = "com.pocketbrowser.action.NEW_TAB"
        const val ACTION_NEW_PRIVATE_TAB = "com.pocketbrowser.action.NEW_PRIVATE_TAB"
    }
}
