package com.saile.sxtream.core.security

import com.sun.jna.platform.win32.Crypt32Util
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cofre de segredos Desktop:
 * - No Windows: cifra cada valor com Windows DPAPI (`CryptProtectData` / `CryptUnprotectData`),
 *   vinculado ao usuário logado no sistema operacional.
 * - No Linux/outros: usa AES-256-GCM com chave local protegida por permissão POSIX 0600.
 */
class DesktopSecretVault(
    private val storageDir: File = defaultDesktopDataDir(),
) : SecretVault {

    private val vaultFile = File(storageDir, "vault.dat")
    private val keyFile = File(storageDir, ".vault.key")
    private val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
    private val lock = Any()

    override fun get(key: String): String? = synchronized(lock) {
        val props = loadProperties()
        val raw = props.getProperty(key) ?: return null
        return runCatching {
            val plain = when {
                isWindows && raw.startsWith(PREFIX_DPAPI) ->
                    Crypt32Util.cryptUnprotectData(Base64.getDecoder().decode(raw.removePrefix(PREFIX_DPAPI)))
                raw.startsWith(PREFIX_AES) ->
                    decryptAes(Base64.getDecoder().decode(raw.removePrefix(PREFIX_AES)))
                else -> {
                    val bytes = Base64.getDecoder().decode(raw)
                    if (isWindows) Crypt32Util.cryptUnprotectData(bytes) else decryptAes(bytes)
                }
            }
            String(plain, Charsets.UTF_8)
        }.getOrNull()
    }

    override fun put(key: String, value: String): Boolean = synchronized(lock) {
        runCatching {
            storageDir.mkdirs()
            val plain = value.toByteArray(Charsets.UTF_8)
            val encoded = if (isWindows) {
                val protectedBytes = Crypt32Util.cryptProtectData(plain)
                PREFIX_DPAPI + Base64.getEncoder().encodeToString(protectedBytes)
            } else {
                val encrypted = encryptAes(plain)
                PREFIX_AES + Base64.getEncoder().encodeToString(encrypted)
            }
            val props = loadProperties()
            props.setProperty(key, encoded)
            saveProperties(props)
            true
        }.getOrDefault(false)
    }

    override fun remove(key: String) = synchronized(lock) {
        val props = loadProperties()
        if (props.remove(key) != null) {
            saveProperties(props)
        }
    }

    private fun loadProperties(): Properties {
        val props = Properties()
        if (vaultFile.exists()) {
            runCatching { vaultFile.inputStream().use { props.load(it) } }
        }
        return props
    }

    private fun saveProperties(props: Properties) {
        storageDir.mkdirs()
        vaultFile.outputStream().use { props.store(it, "sXtream encrypted vault") }
        applyOwnerOnlyPermissions(vaultFile)
    }

    private fun getOrCreateAesKey(): SecretKey {
        if (keyFile.exists()) {
            val raw = Base64.getDecoder().decode(keyFile.readText(Charsets.UTF_8).trim())
            if (raw.size == 32) return SecretKeySpec(raw, "AES")
        }
        storageDir.mkdirs()
        val gen = KeyGenerator.getInstance("AES").apply { init(256, SecureRandom()) }
        val key = gen.generateKey()
        keyFile.writeText(Base64.getEncoder().encodeToString(key.encoded), Charsets.UTF_8)
        applyOwnerOnlyPermissions(keyFile)
        return key
    }

    private fun encryptAes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val ct = cipher.doFinal(plain)
        val out = ByteArray(cipher.iv.size + ct.size)
        System.arraycopy(cipher.iv, 0, out, 0, cipher.iv.size)
        System.arraycopy(ct, 0, out, cipher.iv.size, ct.size)
        return out
    }

    private fun decryptAes(combined: ByteArray): ByteArray {
        require(combined.size > IV_BYTES) { "Entrada cifrada inválida." }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ct = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    private fun applyOwnerOnlyPermissions(file: File) {
        runCatching {
            Files.setPosixFilePermissions(
                file.toPath(),
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        }
    }

    companion object {
        private const val PREFIX_DPAPI = "dpapi:"
        private const val PREFIX_AES = "aes:"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128

        fun defaultDesktopDataDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            return if (os.contains("win")) {
                val base = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                    ?: System.getProperty("user.home")
                File(base, "sXtream")
            } else {
                val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                if (xdg != null) File(xdg, "sXtream") else File(System.getProperty("user.home"), ".local/share/sXtream")
            }
        }
    }
}
