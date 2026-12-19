package com.saile.sxtream.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.saile.sxtream.core.update.InstallResult
import java.io.File
import java.io.IOException

/** Entrega o APK baixado ao instalador do Android, que pede a confirmação. */
internal class ApkInstaller(private val context: Context) {

    fun install(apk: File): InstallResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            openPermissionScreen()
            return InstallResult.NEEDS_PERMISSION
        }
        val uri = try {
            uriFor(apk)
        } catch (_: IOException) {
            return InstallResult.UNAVAILABLE
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return if (start(intent)) InstallResult.STARTED else InstallResult.UNAVAILABLE
    }

    /** O instalador do Android 6 não lê `content://`: recebe uma cópia na pasta externa do app. */
    private fun uriFor(apk: File): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return FileProvider.getUriForFile(context, context.packageName + ".files", apk)
        }
        val dir = context.externalCacheDir ?: throw IOException("sem armazenamento externo")
        return Uri.fromFile(apk.copyTo(File(dir, "sXtream.apk"), overwrite = true))
    }

    /** Fire TV e algumas TV boxes não têm a tela por app: cai na de segurança e depois nas configurações gerais. */
    private fun openPermissionScreen() {
        val perApp = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
        start(perApp) || start(Intent(Settings.ACTION_SECURITY_SETTINGS)) || start(Intent(Settings.ACTION_SETTINGS))
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
