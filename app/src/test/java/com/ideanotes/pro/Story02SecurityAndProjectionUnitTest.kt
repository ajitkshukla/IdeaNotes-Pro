package com.ideanotes.pro

import com.ideanotes.pro.cloud.AesGcmApiKeyCipher
import com.ideanotes.pro.cloud.AndroidKeystoreApiKeyCipher
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteSummary
import com.ideanotes.pro.data.PaperTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class Story02SecurityAndProjectionUnitTest {

    private fun testAes256Key(seed: Int): SecretKey {
        val keyBytes = ByteArray(32) { idx -> ((seed * 31 + idx * 17) and 0xFF).toByte() }
        return SecretKeySpec(keyBytes, "AES")
    }

    @Test
    fun aesGcmCipher_roundTripEncryptDecrypt_realisticApiKeysAndUnicode() {
        val cipher = AesGcmApiKeyCipher { testAes256Key(seed = 1) }
        val samples = listOf(
            "dummy-gemini-test-08",
            "gsk_4kL9mN2pQ7rS5tU8vW1xY3zA6bC0dE2fG4hI",
            "key_日本語_émoji🔑_!@#\$%^&*()_+-=[]{}|;':,./<>?",
            ""
        )

        for (plainText in samples) {
            val encrypted = cipher.encrypt(plainText)
            val decrypted = cipher.decrypt(encrypted)
            assertEquals("Round-trip failed for input: $plainText", plainText, decrypted)
        }
    }

    @Test
    fun aesGcmCipher_encryptedOutput_hasVersionPrefixAndDoesNotContainPlaintext() {
        val cipher = AesGcmApiKeyCipher { testAes256Key(seed = 2) }
        val plainText = "dummy-gemini-test-09"

        val encrypted = cipher.encrypt(plainText)

        assertTrue(encrypted.startsWith(AesGcmApiKeyCipher.PREFIX))
        assertTrue(cipher.isEncrypted(encrypted))
        assertFalse("Ciphertext must not contain plaintext", encrypted.contains(plainText))
        assertFalse("Ciphertext must not leak key prefix", encrypted.contains("dummy-gemini"))
    }

    @Test
    fun aesGcmCipher_randomizedIv_samePlaintextProducesDistinctCiphertexts() {
        val cipher = AesGcmApiKeyCipher { testAes256Key(seed = 3) }
        val plainText = "gsk_SamePlaintextEncryptedTwice_0123456789"

        val first = cipher.encrypt(plainText)
        val second = cipher.encrypt(plainText)

        assertNotEquals("Randomized IV should yield distinct ciphertexts", first, second)
        assertTrue(cipher.isEncrypted(first))
        assertTrue(cipher.isEncrypted(second))
        assertEquals(plainText, cipher.decrypt(first))
        assertEquals(plainText, cipher.decrypt(second))
    }

    @Test
    fun aesGcmCipher_tamperedCiphertext_returnsNullSafely() {
        val cipher = AesGcmApiKeyCipher { testAes256Key(seed = 4) }
        val encrypted = cipher.encrypt("dummy-gemini-test-10")
        val payloadBytes = Base64.getDecoder().decode(encrypted.removePrefix(AesGcmApiKeyCipher.PREFIX))

        val tamperedBodyBytes = payloadBytes.copyOf()
        tamperedBodyBytes[tamperedBodyBytes.lastIndex] =
            (tamperedBodyBytes[tamperedBodyBytes.lastIndex].toInt() xor 0xFF).toByte()
        val tamperedBody = AesGcmApiKeyCipher.PREFIX + Base64.getEncoder().encodeToString(tamperedBodyBytes)

        val tamperedIvBytes = payloadBytes.copyOf()
        tamperedIvBytes[0] = (tamperedIvBytes[0].toInt() xor 0x01).toByte()
        val tamperedIv = AesGcmApiKeyCipher.PREFIX + Base64.getEncoder().encodeToString(tamperedIvBytes)

        assertNull("Tampered ciphertext/tag must return null", cipher.decrypt(tamperedBody))
        assertNull("Tampered IV must return null", cipher.decrypt(tamperedIv))
    }

    @Test
    fun aesGcmCipher_truncatedOrMalformedBase64AfterPrefix_returnsNullSafely() {
        val cipher = AesGcmApiKeyCipher { testAes256Key(seed = 5) }
        val malformedInputs = listOf(
            AesGcmApiKeyCipher.PREFIX,
            "${AesGcmApiKeyCipher.PREFIX}!!!not_valid_base64!!!",
            AesGcmApiKeyCipher.PREFIX + Base64.getEncoder().encodeToString(ByteArray(5)),
            AesGcmApiKeyCipher.PREFIX + Base64.getEncoder().encodeToString(ByteArray(12)),
            AesGcmApiKeyCipher.PREFIX + Base64.getEncoder().encodeToString(ByteArray(20))
        )

        for (malformed in malformedInputs) {
            assertNull("Expected null for malformed input: $malformed", cipher.decrypt(malformed))
        }
    }

    @Test
    fun aesGcmCipher_wrongDecryptionKey_returnsNullSafely() {
        val encryptingCipher = AesGcmApiKeyCipher { testAes256Key(seed = 10) }
        val wrongKeyCipher = AesGcmApiKeyCipher { testAes256Key(seed = 99) }
        val plainText = "gsk_WrongKeyDecryptionTest999"

        val encrypted = encryptingCipher.encrypt(plainText)

        assertNull(wrongKeyCipher.decrypt(encrypted))
        assertEquals(plainText, encryptingCipher.decrypt(encrypted))
    }

    @Test
    fun aesGcmCipher_legacyPlaintextPassthrough_returnsPlaintextUnchanged() {
        val cipher = AesGcmApiKeyCipher { testAes256Key(seed = 6) }

        assertFalse(cipher.isEncrypted("dummy-gemini-test-11"))
        assertEquals("dummy-gemini-test-11", cipher.decrypt("dummy-gemini-test-11"))

        assertFalse(cipher.isEncrypted("gsk_legacy_plain_key"))
        assertEquals("gsk_legacy_plain_key", cipher.decrypt("gsk_legacy_plain_key"))

        assertFalse(cipher.isEncrypted(""))
        assertEquals("", cipher.decrypt(""))
    }

    @Test
    fun noteSummary_fromEntity_mapsAllEightFieldsAccurately() {
        val entity = NoteEntity(
            id = 42L,
            title = "Q4 Product Roadmap",
            body = "Security hardening and lean projection",
            inkStrokesJson = """[{"color":-16777216,"points":[[12.5,24.0],[48.0,96.5]]}]""",
            updatedAt = 1_734_138_085_000L,
            folder = "Work",
            isPinned = true,
            paperTemplate = PaperTemplate.CORNELL.name,
            isPaged = true
        )

        val summary = NoteSummary.fromEntity(entity)

        assertEquals(42L, summary.id)
        assertEquals("Q4 Product Roadmap", summary.title)
        assertEquals("Security hardening and lean projection", summary.body)
        assertEquals(1_734_138_085_000L, summary.updatedAt)
        assertEquals("Work", summary.folder)
        assertTrue(summary.isPinned)
        assertEquals(PaperTemplate.CORNELL.name, summary.paperTemplate)
        assertTrue(summary.isPaged)
    }

    @Test
    fun noteSummary_fromEntity_preservesDefaultsAndUnpinnedUnpagedFlags() {
        val entity = NoteEntity(
            id = 7L,
            title = "",
            body = "",
            inkStrokesJson = """[{"points":[[1,2],[3,4],[5,6]]}]""",
            updatedAt = 1000L,
            folder = "General",
            isPinned = false,
            paperTemplate = PaperTemplate.RULED.name,
            isPaged = false
        )

        val summary = NoteSummary.fromEntity(entity)

        assertEquals(7L, summary.id)
        assertEquals("", summary.title)
        assertEquals("", summary.body)
        assertEquals(1000L, summary.updatedAt)
        assertEquals("General", summary.folder)
        assertFalse(summary.isPinned)
        assertEquals(PaperTemplate.RULED.name, summary.paperTemplate)
        assertFalse(summary.isPaged)
    }

    @Test
    fun noteSummary_reflectionCheck_excludesInkStrokesJsonFieldAndGetter() {
        val summaryClass = NoteSummary::class.java
        val instanceFields = summaryClass.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name }
            .toSet()

        assertFalse(
            "NoteSummary must not declare an inkStrokesJson field",
            instanceFields.any { it.equals("inkStrokesJson", ignoreCase = true) || it.contains("inkStrokes", ignoreCase = true) }
        )
        assertFalse(
            "NoteSummary must not expose a getInkStrokesJson getter",
            summaryClass.declaredMethods.any { it.name.equals("getInkStrokesJson", ignoreCase = true) }
        )

        val expectedFields = setOf(
            "id",
            "title",
            "body",
            "updatedAt",
            "folder",
            "isPinned",
            "paperTemplate",
            "isPaged"
        )
        assertEquals(expectedFields, instanceFields)
    }

    @Test
    fun androidKeystoreApiKeyCipher_constructsSafelyOnJvmWithoutThrowing() {
        val defaultCipher = AndroidKeystoreApiKeyCipher()
        val customAliasCipher = AndroidKeystoreApiKeyCipher(keyAlias = "ideanotes_test_alias")

        assertNotNull(defaultCipher)
        assertNotNull(customAliasCipher)
        assertTrue(defaultCipher.isEncrypted("enc:v1:samplePayload"))
        assertFalse(defaultCipher.isEncrypted("dummy-gemini-test-11"))
        assertEquals("dummy-gemini-test-11", defaultCipher.decrypt("dummy-gemini-test-11"))
    }

    @Test
    fun androidKeystoreApiKeyCipher_jvmFallback_handlesEncryptAndEncryptedDecryptSafely() {
        val cipher = AndroidKeystoreApiKeyCipher(keyAlias = "ideanotes_jvm_fallback_test")

        val encryptResult = cipher.encrypt("dummy-gemini-test-12")
        assertNotNull(encryptResult)

        val decryptEncryptedResult = cipher.decrypt("enc:v1:dGVzdA==")
        assertNull(decryptEncryptedResult)
    }
}
