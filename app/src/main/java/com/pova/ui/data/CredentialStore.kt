package com.pova.ui.data

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal val credentialNames = setOf("daily_token", "mdblist_api_key", Omdb.KEY, OptionalMedia.KEY,
    "opensubtitles_key", "opensubtitles_password", "opensubtitles_token")

internal const val PLAYLISTS_KEY = "live_playlists"
private val siteLogins = setOf("trakt_access", "trakt_refresh", "trakt_secret", "simkl_access", "simkl_refresh", "anilist_access")

/** Whether [name] is kept encrypted: keys, playlists with their passwords, and the logins of each profile, such as "trakt_access@p2". */
internal fun isCredential(name: String) = name in credentialNames || name == PLAYLISTS_KEY || name.substringBefore('@') in siteLogins

private fun deviceKey(name: String, create: Boolean): SecretKey {
    val alias = "com.pova.ui.credentials.v1.$name"
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias,null) as? SecretKey)?.let { return it }
    if (!create) throw UnrecoverableKeyException()
    val spec = KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256).build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run { init(spec); generateKey() }
}

/** Read once on startup. Serialize durable writes through PovaStorage's existing IO queue. */
internal class CredentialStore(
    private val folder: File,
    private val prefs: SharedPreferences,
    private val key: (String,Boolean) -> SecretKey = ::deviceKey,
) {
    private val values = ConcurrentHashMap<String,String>()
    private val failures = ConcurrentHashMap.newKeySet<String>()
    val notice = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    @Volatile private var loaded = false

    // The name of a profile can hold any letter, a file name cannot.
    private fun file(name: String) = AtomicFile(File(folder,PREFIX + java.net.URLEncoder.encode(name,"UTF-8") + SUFFIX))
    private fun written(): List<String> = folder.list().orEmpty().filter { it.startsWith(PREFIX) && it.endsWith(SUFFIX) }
        .mapNotNull { runCatching { java.net.URLDecoder.decode(it.removePrefix(PREFIX).removeSuffix(SUFFIX),"UTF-8") }.getOrNull() }
    private fun read(name: String): String {
        val bytes = file(name).readFully()
        require(bytes.size >= 29 && bytes[0].toInt() == 1)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(name,false),GCMParameterSpec(128,bytes.copyOfRange(1,13)))
        cipher.updateAAD(name.toByteArray())
        return cipher.doFinal(bytes,13,bytes.size-13).decodeToString()
    }
    private fun write(name: String, value: String) {
        val target = file(name)
        if (value.isEmpty()) {
            target.delete()
            check(!target.baseFile.exists())
        } else {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,key(name,true))
            cipher.updateAAD(name.toByteArray())
            require(cipher.iv.size == 12)
            val payload = byteArrayOf(1) + cipher.iv + cipher.doFinal(value.toByteArray())
            val stream = target.startWrite()
            try {
                stream.write(payload)
                target.finishWrite(stream)
            } catch (e: Exception) {
                target.failWrite(stream)
                throw e
            }
            check(read(name) == value)
        }
        if (prefs.contains(name)) check(prefs.edit().remove(name).commit())
        failures.remove(name)
    }
    private fun problem(name: String, e: Exception) {
        failures.add(name)
        val service = when(name) {
            "daily_token" -> "TMDB"
            "mdblist_api_key" -> "MDBList"
            Omdb.KEY -> "OMDb"
            OptionalMedia.KEY -> "Fanart.tv"
            PLAYLISTS_KEY -> "Live TV"
            else -> null
        } ?: when(name.substringBefore('_')) {
            "trakt" -> "Trakt"
            "simkl" -> "SIMKL"
            "anilist" -> "AniList"
            else -> "OpenSubtitles"
        }
        notice.value = when(e) {
            is UnrecoverableKeyException, is javax.crypto.AEADBadTagException,
            is android.security.keystore.KeyPermanentlyInvalidatedException, is IllegalArgumentException ->
                "Re-enter your $service credentials in Integrations"
            else -> "Secure storage unavailable for $service. Please retry."
        }
    }
    @Synchronized fun load() {
        if (loaded) return
        for (name in credentialNames + (written() + prefs.all.keys).filter(::isCredential)) {
            val old = prefs.all[name] as? String
            try {
                val current = try { read(name) } catch (_: java.io.FileNotFoundException) { null }
                if (current != null) {
                    values[name] = current
                    if (old != null) check(prefs.edit().remove(name).commit())
                } else if (old != null) {
                    values[name] = old
                    write(name,old)
                }
            } catch (e: Exception) {
                if (old != null) values.putIfAbsent(name,old)
                problem(name,e)
            }
        }
        loaded = true
    }
    fun get(name: String, default: String) = values[name] ?: (if (loaded) null else runCatching { prefs.getString(name,null) }.getOrNull()) ?: default

    @Synchronized fun save(name: String, value: String, enqueue: (suspend () -> Unit) -> Unit) {
        require(isCredential(name))
        // Settings persists unchanged fields too. Never erase unreadable ciphertext on an unrelated save.
        if ((values[name].orEmpty() == value && name !in failures) ||
            (value.isEmpty() && name in failures && !values.containsKey(name))) return
        values[name] = value
        enqueue {
            try { write(name,value) } catch (e: Exception) { problem(name,e) }
        }
    }

    private companion object {
        const val PREFIX = "credential-"
        const val SUFFIX = ".bin"
    }
}
