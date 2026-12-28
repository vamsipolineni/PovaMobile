package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pova.ui.components.ProfilePhoto
import com.pova.ui.data.AccountError
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.GoogleLogin
import com.pova.ui.data.Kept
import com.pova.ui.data.KeptAll
import com.pova.ui.data.PovaAccount
import com.pova.ui.data.OwnLibrary
import com.pova.ui.data.PER_PERSON
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.kept
import com.pova.ui.data.toItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.IOException

/** Signing up, logging in, and keeping profiles, saved titles, lists and progress the same on all of somebody's devices. */
class AccountViewModel(
    private val storage: PovaStorage, private val library: LibraryViewModel, private val profiles: ProfilesViewModel, private val session: AppSession,
    private val account: PovaAccount = PovaAccount(storage.privateFolder),
) : ViewModel() {
    var isReady by mutableStateOf(account.isReady)
        private set
    var email by mutableStateOf(account.email)
        private set
    var isGoogle by mutableStateOf(account.isGoogle)
        private set
    var lastSync by mutableStateOf(account.lastSync)
        private set
    var isBusy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)

    /** The pages open by themselves once. After that they are in Settings. */
    val shouldAsk get() = isReady && email == null && !storage.getBool(ASKED, false)
    fun wasAsked() = storage.saveBool(ASKED, true)

    fun signUp(address: String, password: String, done: () -> Unit) = enter(address, password, isNew = true, done)
    fun logIn(address: String, password: String, done: () -> Unit) = enter(address, password, isNew = false, done)

    private fun enter(address: String, password: String, isNew: Boolean, done: () -> Unit) {
        problem = when {
            !address.trim().matches(Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""")) -> "Check your email address"
            isNew && password.length < 8 -> "The password needs at least 8 characters"
            password.isEmpty() -> "Type your password"
            else -> null
        }
        if (problem != null) return
        work {
            if (isNew) account.signUp(address, password) else account.logIn(address, password)
            entered(done)
        }
    }

    /** [ask] opens Google's window. Nothing happens when it is closed. */
    fun logInWithGoogle(ask: suspend () -> GoogleLogin?, done: () -> Unit) = work {
        account.logInWithGoogle(ask() ?: return@work)
        entered(done)
    }

    private suspend fun entered(done: () -> Unit) {
        email = account.email
        isGoogle = account.isGoogle
        wasAsked()
        // The account is there now, also when the first sync has to wait for a better connection.
        try { bringTogether() } catch (e: IOException) { session.toastMessage = "You are logged in. Your lists follow later." }
        done()
    }

    fun sendPasswordEmail(address: String, done: () -> Unit) {
        problem = if ('@' in address) null else "Check your email address"
        if (problem != null) return
        work {
            account.sendPasswordEmail(address, storage.getString("language", "").ifBlank { "en" })
            session.toastMessage = "If this email has an account, a link is on its way"
            done()
        }
    }

    fun logOut() {
        account.logOut()
        refresh()
        session.toastMessage = "You are logged out"
    }

    fun delete(password: String, done: () -> Unit) = work { account.delete(password); deleted(done) }
    fun deleteWithGoogle(ask: suspend () -> GoogleLogin?, done: () -> Unit) = work { account.delete(ask() ?: return@work); deleted(done) }

    private fun deleted(done: () -> Unit) {
        refresh()
        session.toastMessage = "Your account is deleted"
        done()
    }

    private fun refresh() {
        email = account.email
        isGoogle = account.isGoogle
        lastSync = account.lastSync
        problem = null
    }

    fun syncNow() = work { bringTogether(); session.toastMessage = "Everything is up to date" }

    /** At the start and when the app is left. Nobody is told when it does not work: the next time will do. */
    fun syncQuietly() {
        if (!account.isReady || !account.isLoggedIn || isBusy) return
        viewModelScope.launch { quietly() }
    }

    /** Call on the main thread: the lists on screen change. */
    suspend fun quietly() {
        if (!account.isReady || !account.isLoggedIn) return
        try {
            bringTogether()
        } catch (e: AccountError) {
            if (e.isLoggedOut) endLogin()
        } catch (_: IOException) {
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("Account", "Unreadable answer", e)
        }
    }

    private fun endLogin() {
        account.logOut()
        refresh()
        session.toastMessage = "Please log in again"
    }

    private fun work(block: suspend () -> Unit) {
        if (isBusy) return
        isBusy = true
        problem = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AccountError) {
                if (e.isLoggedOut && account.isLoggedIn) endLogin() else problem = words(e)
            } catch (e: Exception) {
                problem = "No connection. Try again later."
            } finally {
                isBusy = false
            }
        }
    }

    private fun words(e: AccountError) = when (e.reason) {
        "EMAIL_EXISTS" -> "This email already has an account. Log in instead."
        "EMAIL_NOT_FOUND", "INVALID_PASSWORD", "INVALID_LOGIN_CREDENTIALS" -> "The email or password is not right"
        "INVALID_EMAIL", "MISSING_EMAIL" -> "Check your email address"
        "WEAK_PASSWORD", "PASSWORD_DOES_NOT_MEET_REQUIREMENTS" -> "Choose a stronger password"
        "NO_GOOGLE_ACCOUNT" -> "There is no Google account on this phone"
        "GOOGLE_FAILED", "INVALID_IDP_RESPONSE", "OPERATION_NOT_ALLOWED" -> "Logging in with Google doesn't work right now"
        "OTHER_ACCOUNT" -> "Choose the Google account you are logged in with"
        "TOO_MUCH" -> "Your lists are too long for the account. They stay on this device."
        "USER_DISABLED" -> "This account was switched off"
        else -> if (e.code == 429 || e.reason.startsWith("TOO_MANY_ATTEMPTS")) "Too many tries for now. Try again later." else "This doesn't work right now. Try again later."
    }

    private suspend fun bringTogether() {
        account.sync(::read, ::write)
        lastSync = account.lastSync
    }

    private fun items(list: List<CatalogItem>) = Kept().apply { list.forEach { putIfAbsent(it.type + ":" + it.id, it.kept()) } }

    internal fun read(): KeptAll = buildMap {
        put("profiles", Kept().apply {
            profiles.profiles.forEach { person ->
                put(person.id, buildMap {
                    put("name", person.name)
                    put("colour", person.color.toArgb().toString())
                    if (person.kids) put("kids", "1")
                    if (person.id == storage.owner) put(OWNER, "1")
                    // The photo itself never leaves the phone.
                    if (person.picture.isNotEmpty()) put("picture", if (ProfilePhoto.isPhoto(person.picture)) PHOTO else person.picture)
                })
            }
        })
        put(PER_PERSON, Kept().apply { put("1", emptyMap()) })
        profiles.profiles.forEach { person ->
            val own = library.of(person.id)
            put(storage.ownKey("saved", person.id), items(own.saved))
            put(storage.ownKey("progress", person.id), items(own.progress))
            put(storage.ownKey("watched", person.id), Kept().apply { own.watched.forEach { put(it, emptyMap()) } })
            put(storage.ownKey("lists", person.id), Kept().apply { own.lists.forEach { put(it.id, mapOf("name" to it.name)) } })
            own.lists.forEach { put(storage.ownKey("list:" + it.id, person.id), items(own.titles[it.id].orEmpty())) }
        }
    }

    private fun write(all: KeptAll) {
        val now = read()
        val people = all["profiles"].orEmpty().map { (id, facts) ->
            val name = facts["name"].orEmpty().ifBlank { "Profile" }
            val picture = facts["picture"].orEmpty()
            val here = profiles.profiles.firstOrNull { it.id == id }
            UserProfile(
                id, name, name.first().uppercase(), Color(facts["colour"]?.toIntOrNull() ?: 0xFF1A6ED8.toInt()), facts["kids"] == "1",
                if (picture == PHOTO && here != null && ProfilePhoto.isPhoto(here.picture)) here.picture else picture,
            )
        }
        // There is always somebody, and always a grown-up.
        if (people.any { !it.kids } && all["profiles"] != now["profiles"]) {
            // The account's own comes first in the list. A new device brings its first profile along, which had the plain names there.
            profiles.replace(people, all["profiles"].orEmpty().entries.firstOrNull { it.value[OWNER] == "1" }?.key)
        }
        for (person in profiles.profiles.toList()) {
            val here = library.of(person.id)
            // Whoever just got the plain names may have things under their own as well.
            fun rows(kind: String) = (if (person.id == storage.owner) all["$kind@${person.id}"].orEmpty() else emptyMap()) + all[storage.ownKey(kind, person.id)].orEmpty()
            fun titles(kind: String, known: List<CatalogItem>): List<CatalogItem> {
                // What is the same stays as it is: only this device knows its add-ons.
                if (rows(kind).entries.toList() == items(known).entries.toList()) return known
                val own = known.associateBy { it.type + ":" + it.id }
                return rows(kind).mapNotNull { (key, facts) -> facts.toItem(own[key]) }
            }
            val lists = rows("lists").map { (id, facts) -> OwnList(id, facts["name"].orEmpty().ifBlank { "List" }) }
            val next = OwnLibrary(
                titles("saved", here.saved), titles("progress", here.progress), rows("watched").keys.toList(), lists,
                lists.associate { it.id to titles("list:" + it.id, here.titles[it.id].orEmpty()) },
            )
            if (next != here) library.replace(person.id, next)
        }
    }

    private companion object {
        const val ASKED = "account_asked"
        const val PHOTO = "photo"
        const val OWNER = "main"
    }
}
