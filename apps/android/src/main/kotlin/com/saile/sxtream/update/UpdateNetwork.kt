package com.saile.sxtream.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.saile.sxtream.core.update.NoNetworkException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Rede da atualização: a automática só em Wi-Fi ou cabo (TV box) sem cobrança; a que a pessoa pede usa qualquer
 * internet validada, inclusive dados móveis.
 */
internal class UpdateNetwork(context: Context) {
    private val connectivity = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun open(url: String, automatic: Boolean): HttpURLConnection {
        val network = pick(automatic) ?: throw NoNetworkException("sem rede permitida")
        return (network.openConnection(URL(url)) as HttpURLConnection).apply { setRequestProperty("User-Agent", "sXtream-Android") }
    }

    @Suppress("DEPRECATION") // allNetworks: sem callback, é o jeito de achar o Wi-Fi quando a rede ativa é outra.
    private fun pick(automatic: Boolean): Network? =
        connectivity.activeNetwork?.takeIf { allowed(it, automatic) }
            ?: connectivity.allNetworks.firstOrNull { allowed(it, automatic) }

    private fun allowed(network: Network, automatic: Boolean): Boolean {
        val caps = connectivity.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
        if (!automatic) return true
        val home = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return home && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
