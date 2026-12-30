package com.example.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class VaultEntry(
    val id: String,
    val title: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAtMillis: Long
)

data class UnlockedVaultDoc(
    val entry: VaultEntry,
    val bytes: ByteArray
)

/**
 * Local Encrypted PIN Vault using AES-256-GCM + PBKDF2WithHmacSHA256 (100,000 iterations).
 * Encrypted files stay in private app storage; the user's PIN is never written to disk.
 */
class LocalSecureVault(context: Context) {

    private val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
    private val indexFile = File(vaultDir, "index.json")
    private val random = SecureRandom()

    private fun deriveKey(pin: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 100_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    suspend fun saveDocument(title: String, plainBytes: ByteArray, mimeType: String, pin: String): VaultEntry =
        withContext(Dispatchers.IO) {
            require(pin.length >= 4) { "PIN must be at least 4 digits." }
            val id = UUID.randomUUID().toString()
            val salt = ByteArray(16).also { random.nextBytes(it) }
            val iv = ByteArray(12).also { random.nextBytes(it) }
            val key = deriveKey(pin, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val ciphertext = cipher.doFinal(plainBytes)

            // File format: [16 bytes salt][12 bytes iv][ciphertext + GCM tag]
            val blobFile = File(vaultDir, "$id.enc")
            blobFile.outputStream().use { out ->
                out.write(salt)
                out.write(iv)
                out.write(ciphertext)
            }

            val entry = VaultEntry(
                id = id,
                title = title.trim().ifEmpty { "Protected Scan" },
                mimeType = mimeType,
                sizeBytes = plainBytes.size.toLong(),
                createdAtMillis = System.currentTimeMillis()
            )
            val entries = readIndex().toMutableList().apply { add(0, entry) }
            writeIndex(entries)
            entry
        }

    suspend fun unlockDocument(entry: VaultEntry, pin: String): Result<UnlockedVaultDoc> =
        withContext(Dispatchers.IO) {
            runCatching {
                val blobFile = File(vaultDir, "${entry.id}.enc")
                require(blobFile.exists()) { "Encrypted file not found." }
                val raw = blobFile.readBytes()
                require(raw.size > 28) { "Corrupted vault entry." }

                val salt = raw.copyOfRange(0, 16)
                val iv = raw.copyOfRange(16, 28)
                val ciphertext = raw.copyOfRange(28, raw.size)
                val key = deriveKey(pin, salt)

                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                val plain = try {
                    cipher.doFinal(ciphertext)
                } catch (_: Exception) {
                    error("Incorrect PIN. Unable to decrypt document.")
                }
                UnlockedVaultDoc(entry, plain)
            }
        }

    suspend fun listDocuments(): List<VaultEntry> = withContext(Dispatchers.IO) {
        readIndex().filter { File(vaultDir, "${it.id}.enc").exists() }
    }

    suspend fun deleteDocument(id: String) = withContext(Dispatchers.IO) {
        File(vaultDir, "$id.enc").delete()
        writeIndex(readIndex().filterNot { it.id == id })
    }

    private fun readIndex(): List<VaultEntry> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                VaultEntry(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    mimeType = obj.optString("mimeType", "image/jpeg"),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    createdAtMillis = obj.optLong("createdAtMillis", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeIndex(entries: List<VaultEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("mimeType", e.mimeType)
                    put("sizeBytes", e.sizeBytes)
                    put("createdAtMillis", e.createdAtMillis)
                }
            )
        }
        indexFile.writeText(arr.toString())
    }
}
