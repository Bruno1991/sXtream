package com.saile.sxtream.core.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateValidatorTest {
    @Test
    fun `aceita apenas assets do repositorio oficial com digest SHA-256 valido`() {
        val validSha = "a".repeat(64)
        val json = """
            {
              "tag_name": "v1.1.0",
              "body": "Melhorias na TV.",
              "published_at": "2026-12-20T12:00:00Z",
              "assets": [
                {
                  "name": "sXtream.apk",
                  "browser_download_url": "https://github.com/Bruno1991/sXtream/releases/download/v1.1.0/sXtream.apk",
                  "size": 2048000,
                  "digest": "sha256:$validSha"
                },
                {
                  "name": "sXtream-pc.msi",
                  "browser_download_url": "https://evil.example/sXtream-pc.msi",
                  "size": 1000,
                  "digest": "sha256:$validSha"
                }
              ]
            }
        """.trimIndent()

        val release = UpdateValidator.parseRelease(json)
        assertNotNull(release)
        assertEquals("1.1.0", release.version)
        assertNotNull(release.apkAsset)
        assertNull(release.msiAsset) // URL fora de github.com/Bruno1991/sXtream/releases/ rejeitada!
        assertTrue(UpdateValidator.isNewerVersion("1.0.0", release.version))
        assertFalse(UpdateValidator.isNewerVersion("1.1.0", release.version))
    }

    @Test
    fun `verifySha256 valida integridade dos bytes baixados`() {
        val payload = "sXtream".toByteArray(Charsets.UTF_8)
        val expected = "9c3d9818f979e54a178f66644a4d608e3564c977cf892f7b12233d73e28c39f2"
        // Verifica contra hash real computado via MessageDigest
        val actual = java.security.MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
        assertTrue(UpdateValidator.verifySha256(payload, "sha256:$actual"))
        assertFalse(UpdateValidator.verifySha256(payload, expected))
    }
}
