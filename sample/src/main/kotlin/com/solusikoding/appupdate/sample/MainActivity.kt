package com.solusikoding.appupdate.sample

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.solusikoding.appupdate.ApkUpdater
import com.solusikoding.appupdate.JsonReleaseSource
import com.solusikoding.appupdate.PreferencesSkipStore
import com.solusikoding.appupdate.UpdateRequiredScreen
import com.solusikoding.appupdate.UpdateSheet
import com.solusikoding.appupdate.Updates
import com.solusikoding.glassui.component.LargeTitleScreen
import com.solusikoding.glassui.component.LocalOverlay
import com.solusikoding.glassui.component.OverlayHost
import com.solusikoding.glassui.component.UiButton
import com.solusikoding.glassui.theme.UiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SampleApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val updates by lazy { Updates(ApkUpdater(this, scope), JsonReleaseSource(BuildConfig.RELEASE_URL), PreferencesSkipStore(this)) }
}

class MainActivity : ComponentActivity() {
    private val updates get() = (application as SampleApp).updates

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { updates.checkQuietly() } }
        setContent {
            UiTheme {
                val state by updates.updater.state.collectAsState()
                val required = state.release?.takeIf { it.requiredFor(updates.updater.versionCode) }
                if (required != null) UpdateRequiredScreen(updates, required) else OverlayHost { Home() }
            }
        }
    }

    @Composable
    private fun Home() {
        val overlay = LocalOverlay.current
        val scope = rememberCoroutineScope()
        LargeTitleScreen("Version ${updates.updater.versionName}") {
            item {
                UiButton("Check for updates", { scope.launch { updates.check()?.let { overlay.toast(it) } } }, Modifier.fillMaxWidth().padding(16.dp))
            }
        }
        UpdateSheet(updates)
    }

    override fun onResume() {
        super.onResume()
        updates.updater.resumed()
    }
}
