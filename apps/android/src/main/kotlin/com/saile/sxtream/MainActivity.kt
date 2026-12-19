package com.saile.sxtream

import android.Manifest
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.saile.sxtream.core.player.Media3PlayerController
import com.saile.sxtream.feature.settings.UpdateViewModel
import com.saile.sxtream.feature.sync.LanSyncController
import com.saile.sxtream.ui.adaptive.AdaptiveApp
import com.saile.sxtream.ui.adaptive.AdaptiveDependencies
import com.saile.sxtream.ui.tv.TvApp
import com.saile.sxtream.ui.tv.TvDependencies
import com.saile.sxtream.update.UpdateWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** Ponto de entrada Android: escolhe a interface Compose for TV ou a adaptativa (celular/tablet). */
class MainActivity : ComponentActivity() {
    private val tvDependencies: TvDependencies by inject()
    private val adaptiveDependencies: AdaptiveDependencies by inject()
    private val media3Player: Media3PlayerController by inject()
    private val lanSync: LanSyncController by inject()
    private val updates: UpdateViewModel by inject()
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = isTvDevice(this)
        if (!tv) enableEdgeToEdge()
        if (UPDATES_ENABLED) watchUpdates(askForNotifications = !tv && savedInstanceState == null)
        setContent {
            if (tv) {
                TvApp(deps = tvDependencies, versionName = BuildConfig.VERSION_NAME)
            } else {
                AdaptiveApp(
                    deps = adaptiveDependencies,
                    versionName = BuildConfig.VERSION_NAME,
                )
            }
        }
    }

    private fun watchUpdates(askForNotifications: Boolean) {
        UpdateWorker.schedule(this)
        updates.checkOnOpen()
        // Só pede a permissão quando há o que avisar.
        if (askForNotifications && Build.VERSION.SDK_INT >= 33) {
            lifecycleScope.launch {
                updates.available.first { it }
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Servidor de sync em LAN só com o app visível (não fica respondendo na rede em segundo plano).
    override fun onStart() {
        super.onStart()
        lanSync.startListening()
    }

    override fun onStop() {
        super.onStop()
        media3Player.pause()
        lanSync.stop()
    }

    override fun onDestroy() {
        if (isFinishing) {
            media3Player.release()
        }
        super.onDestroy()
    }

    companion object {
        fun isTvDevice(context: Context): Boolean {
            val uiMode = (context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType
            val pm = context.packageManager
            return uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
                pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
                pm.hasSystemFeature("amazon.hardware.fire_tv") ||
                !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        }
    }
}
