package com.saile.sxtream.core.security

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class Pbkdf2Test {
    @Test
    fun `a conta feita à mão dá o mesmo resultado da nativa`() {
        val salt = ByteArray(16) { it.toByte() }
        assertContentEquals(Pbkdf2.sha256("2580", salt, 5_000), Pbkdf2.manual("2580", salt, 5_000))
    }

    @Test
    fun `PIN gravado pelas versões anteriores continua abrindo`() {
        val salt = ByteArray(16) { (it * 7).toByte() }
        val old = java.util.Base64.getEncoder()
        val hash = "pbkdf2_sha256\$150000\$${old.encodeToString(salt)}\$${old.encodeToString(Pbkdf2.sha256("2580", salt, 150_000))}"
        assertTrue(PinHasher.verify("2580", hash))
    }
}
