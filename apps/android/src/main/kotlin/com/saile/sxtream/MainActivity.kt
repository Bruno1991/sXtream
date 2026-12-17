package com.saile.sxtream

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.saile.sxtream.ui.adaptive.AdaptiveApp
import com.saile.sxtream.ui.tv.TvApp

/** Ponto de entrada Android: escolhe a interface Compose for TV ou a adaptativa (celular/tablet). */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = isTvDevice(this)
        setContent {
            if (tv) {
                TvApp(versionName = BuildConfig.VERSION_NAME)
            } else {
                AdaptiveApp(platformLabel = "Android", versionName = BuildConfig.VERSION_NAME)
            }
        }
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
