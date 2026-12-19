package com.saile.sxtream

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.saile.sxtream.core.player.Media3PlayerController
import com.saile.sxtream.feature.sync.LanSyncController
import com.saile.sxtream.ui.adaptive.AdaptiveApp
import com.saile.sxtream.ui.adaptive.AdaptiveDependencies
import com.saile.sxtream.ui.tv.TvApp
import com.saile.sxtream.ui.tv.TvDependencies
import org.koin.android.ext.android.inject

/** Ponto de entrada Android: escolhe a interface Compose for TV ou a adaptativa (celular/tablet). */
class MainActivity : ComponentActivity() {
    private val tvDependencies: TvDependencies by inject()
    private val adaptiveDependencies: AdaptiveDependencies by inject()
    private val media3Player: Media3PlayerController by inject()
    private val lanSync: LanSyncController by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = isTvDevice(this)
        if (!tv) enableEdgeToEdge()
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
