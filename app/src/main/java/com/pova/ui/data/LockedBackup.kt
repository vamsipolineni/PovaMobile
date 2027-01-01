package com.pova.ui.data

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** A backup only its password opens: AES-256-GCM, with a key made slowly from the password so that guessing takes long. */
internal object LockedBackup {
    const val SHORTEST = 8
    private const val ROUNDS = 300_000
    private const val KIND = "PBKDF2WithHmacSHA256"

    class WrongPassword : Exception()

    fun isLocked(raw: String) = runCatching { JSONObject(raw).run { optString("app") == "pova" && has("locked") } }.getOrDefault(false)

    private fun cipher(mode: Int, password: String, salt: ByteArray, rounds: Int, iv: ByteArray): Cipher {
        val spec = PBEKeySpec(password.toCharArray(), salt, rounds, 256)
        val key = try { SecretKeyFactory.getInstance(KIND).generateSecret(spec).encoded } finally { spec.clearPassword() }
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); key.fill(0) }
    }
    private fun ByteArray.text() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun JSONObject.bytes(name: String) = Base64.decode(getString(name), Base64.DEFAULT)

    fun lock(backup: String, password: String, rounds: Int = ROUNDS): String {
        require(password.length >= SHORTEST)
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val data = cipher(Cipher.ENCRYPT_MODE, password, salt, rounds, iv).doFinal(backup.toByteArray(Charsets.UTF_8))
        return JSONObject().put("app", "pova").put("version", 2).put("locked", JSONObject().put("kdf", KIND).put("rounds", rounds)
            .put("salt", salt.text()).put("iv", iv.text()).put("data", data.text())).toString(2)
    }

    fun open(raw: String, password: String): String {
        val box = JSONObject(raw).getJSONObject("locked")
        require(box.getString("kdf") == KIND)
        val rounds = box.getInt("rounds")
        // A made-up file must not keep the phone busy for hours.
        require(rounds in 1..5_000_000)
        return try {
            String(cipher(Cipher.DECRYPT_MODE, password, box.bytes("salt"), rounds, box.bytes("iv")).doFinal(box.bytes("data")), Charsets.UTF_8)
        } catch (_: AEADBadTagException) { throw WrongPassword() }
    }
}

/** The keys a locked backup can carry. Logins, passwords, PINs and playlists never leave the phone. */
internal val backupKeys = listOf("daily_token", "mdblist_api_key", Omdb.KEY, OptionalMedia.KEY, "opensubtitles_key")
