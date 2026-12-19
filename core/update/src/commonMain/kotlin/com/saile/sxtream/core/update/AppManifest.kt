package com.saile.sxtream.core.update

import java.io.IOException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** O que a Release publicou: o APK de [versionCode]/[versionName], com [size] bytes e o [sha256] dele. */
data class AppManifest(val versionCode: Long, val versionName: String, val size: Long, val sha256: String) {
    companion object {
        const val PACKAGE = "com.saile.sxtream"
        private val SHA256 = Regex("[0-9a-f]{64}")
        private val VERSION = Regex("[0-9A-Za-z.\\-]+")

        fun parse(raw: ByteArray): AppManifest {
            val root = Json.parseToJsonElement(raw.decodeToString()).jsonObject
            require(root.text("package") == PACKAGE) { "manifesto de outro app" }
            val manifest = AppManifest(
                versionCode = root.getValue("versionCode").jsonPrimitive.long,
                versionName = root.text("versionName"),
                size = root.getValue("size").jsonPrimitive.long,
                sha256 = root.text("sha256").lowercase(),
            )
            require(manifest.size > 0 && manifest.sha256.matches(SHA256)) { "manifesto inválido" }
            require(manifest.versionName.matches(VERSION)) { "versão inválida" }
            return manifest
        }

        private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content
    }
}

/** Manifesto com assinatura que não confere com nenhuma chave embutida no app. */
class ManifestRejectedException : IOException("Manifesto com assinatura inválida")

/**
 * Verifica a assinatura ECDSA P-256 (DER em Base64) do manifesto com as chaves públicas embutidas no app.
 * Aceita mais de uma chave (separadas por vírgula): vale se qualquer uma conferir, o que permite trocar a chave de
 * publicação sem deixar os aparelhos sem atualização.
 */
class ManifestVerifier(publicKeysSpkiBase64: String) {
    private val keys = publicKeysSpkiBase64.split(',').map(String::trim).filter(String::isNotEmpty)
        .map { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(it))) }
        .also { require(it.isNotEmpty()) { "nenhuma chave pública de manifesto" } }

    fun verify(raw: ByteArray, signatureBase64: String): Boolean {
        val signature = runCatching { Base64.decode(signatureBase64.trim()) }.getOrNull() ?: return false
        return keys.any { key ->
            runCatching {
                Signature.getInstance("SHA256withECDSA").run {
                    initVerify(key)
                    update(raw)
                    verify(signature)
                }
            }.getOrDefault(false)
        }
    }
}
