package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import com.pova.ui.components.ProfilePhoto
import com.pova.ui.data.PinLock
import com.pova.ui.data.PovaStorage

/** The people using this app. */
class ProfilesViewModel(private val storage: PovaStorage, session: AppSession) : ViewModel() {
    private var toastMessage by session::toastMessage
    private fun kidsIds() = storage.getString(KIDS, "").split(',').toSet()
    private val pictures get() = storage.getString(PICTURES, "").lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    // Profiles (single default profile initially — shows "Who's watching?" automatically when 2+ profiles exist!)
    val profiles = mutableStateListOf<UserProfile>().apply {
        val loaded = storage.loadProfiles()
        val kids = kidsIds()
        if (loaded.isNotEmpty()) {
            loaded.forEach { (id, nc) ->
                add(UserProfile(id, nc.first, nc.first.firstOrNull()?.uppercase() ?: "U", Color(nc.second.toInt()), id in kids, pictures[id].orEmpty()))
            }
        } else {
            add(UserProfile("p1", "Profile 1", "P", Color(0xFF1A6ED8)))
        }
    }
    /** Who used pova last, or the first one. */
    private var active by mutableStateOf(profiles.firstOrNull { it.id == storage.lastPerson } ?: profiles.first())
    var activeProfile: UserProfile
        get() = active
        set(value) {
            val other = value.id != active.id
            active = value
            storage.lastPerson = value.id
            if (other) onSwitch()
        }
    /** Those who have their own PIN. It stays on this device. */
    private val locked = mutableStateListOf<String>().apply { addAll(lockedIds()) }
    private fun lockedIds() = profiles.map { it.id }.filter { PinLock(storage, it).isSet }
    fun isLocked(profile: UserProfile) = profile.id in locked
    /** With null the profile opens for everybody again. */
    fun lock(profile: UserProfile, pin: String?) {
        PinLock(storage, profile.id).run { if (pin == null) remove() else set(pin) }
        relock()
    }
    private fun relock() {
        locked.clear()
        locked.addAll(lockedIds())
    }
    /** Somebody with a PIN would be watching although nobody entered it. */
    var onLocked: () -> Unit = {}
    private fun arriveAt(profile: UserProfile) {
        activeProfile = profile
        if (isLocked(profile)) onLocked()
    }

    /** Whether the last one goes in by itself when pova starts. */
    private var opens by mutableStateOf(storage.getBool(OPENS, true))
    var opensItself: Boolean
        get() = opens
        set(value) { opens = value; storage.saveBool(OPENS, value) }

    /** Somebody else is watching now. */
    var onSwitch: () -> Unit = {}

    private fun grownUp() = profiles.firstOrNull { !it.kids && !isLocked(it) } ?: profiles.firstOrNull { !it.kids } ?: profiles.first()

    init {
        settleOwner()
        storage.lastPerson = active.id
    }

    /** Until 1.0.1 there was one library for everybody. The first profile keeps it, and others who are there already go on with a copy. */
    private fun settleOwner() {
        val before = storage.owner
        if (profiles.any { it.id == before }) return
        storage.owner = grownUp().id
        if (before.isEmpty()) profiles.forEach { storage.shareLibrary(it.id) }
    }

    fun persistProfiles() {
        storage.saveProfiles(profiles.map { it.id to (it.name to (it.color.toArgb().toLong() and 0xFFFFFFFFL)) })
        storage.saveString(PICTURES, profiles.filter { it.picture.isNotEmpty() }.joinToString("\n") { it.id + "=" + it.picture })
        storage.saveString(KIDS, profiles.filter { it.kids }.joinToString(",") { it.id })
    }

    fun deleteProfile(profile: UserProfile) {
        if (profiles.size <= 1) {
            toastMessage = "You need at least one profile"
            return
        }
        if (!profile.kids && profiles.none { !it.kids && it.id != profile.id }) {
            toastMessage = "Keep at least one profile for grown-ups"
            return
        }
        val removed = profiles.removeAll { it.id == profile.id }
        if (!removed) return
        storage.forgetLibrary(profile.id, next = grownUp().id)
        PinLock(storage, profile.id).remove()
        com.pova.ui.data.SyncKeys.forget(storage, profile.id)
        relock()
        if (activeProfile.id == profile.id) arriveAt(grownUp())
        ProfilePhoto.delete(storage.photoFolder, profile.id)
        persistProfiles()
        toastMessage = "Deleted ${profile.name}"
    }

    /** Titles a parent allowed although nothing marks them as made for children. */
    val allowedForKids = mutableStateListOf<String>().apply { addAll(storage.getString(ALLOWED, "").lines().filter { it.isNotBlank() }) }

    /** Changes [profile], or makes a new one. False when that cannot be, and then a message says why. */
    fun save(profile: UserProfile?, name: String, color: Color, kids: Boolean, picture: String = "", photo: android.graphics.Bitmap? = null): Boolean {
        val called = name.trim().ifEmpty { profile?.name ?: "User ${profiles.size + 1}" }
        if (kids && profiles.none { !it.kids && it.id != profile?.id }) {
            toastMessage = "Keep at least one profile for grown-ups"
            return false
        }
        val id = profile?.id ?: "p${System.currentTimeMillis()}"
        if (photo != null && !ProfilePhoto.save(storage.photoFolder, id, photo)) {
            toastMessage = "The photo could not be saved"
            return false
        }
        if (!ProfilePhoto.isPhoto(picture)) ProfilePhoto.delete(storage.photoFolder, id)
        val saved = UserProfile(id, called, called.first().uppercase(), color, kids, picture)
        val index = profiles.indexOfFirst { it.id == saved.id }
        if (index >= 0) {
            profiles[index] = saved
            if (activeProfile.id == saved.id) activeProfile = saved
        } else {
            profiles.add(saved)
            if (!kids) activeProfile = saved
        }
        persistProfiles()
        toastMessage = if (profile == null) "Profile \"$called\" created" else "Saved"
        return true
    }

    fun toggleAllowedForKids(item: com.pova.ui.data.CatalogItem) {
        val key = item.type + ":" + item.id
        val allow = key !in allowedForKids
        if (allow) allowedForKids.add(key) else allowedForKids.remove(key)
        storage.saveString(ALLOWED, allowedForKids.joinToString("\n"))
        toastMessage = if (allow) "Kids can watch ${item.title}" else "Kids can no longer watch ${item.title}"
    }

    private companion object {
        const val KIDS = "kids_profiles"
        const val PICTURES = "profile_pictures"
        const val ALLOWED = "kids_allowed"
        const val OPENS = "open_last_profile"
    }

    /** The people as somebody's account has them. */
    fun replace(people: List<UserProfile>, owner: String?) {
        val gone = profiles.filter { old -> people.none { it.id == old.id } }
        gone.forEach { ProfilePhoto.delete(storage.photoFolder, it.id); PinLock(storage, it.id).remove() }
        relock()
        val active = activeProfile.id
        profiles.clear()
        profiles.addAll(people)
        gone.filter { it.id != storage.owner }.forEach { storage.forgetLibrary(it.id, next = grownUp().id) }
        // The account says whose library has the plain names. What is in them comes from the account as well.
        val next = owner?.takeIf { id -> people.any { it.id == id } } ?: storage.owner.takeIf { id -> people.any { it.id == id } } ?: grownUp().id
        if (next != storage.owner) storage.passNames(next)
        people.firstOrNull { it.id == active }?.let { activeProfile = it } ?: arriveAt(grownUp())
        persistProfiles()
    }

    fun reload() {
        allowedForKids.clear()
        allowedForKids.addAll(storage.getString(ALLOWED, "").lines().filter { it.isNotBlank() })
        val loadedProfiles = storage.loadProfiles()
        if (loadedProfiles.isNotEmpty()) {
            profiles.clear()
            val kids = kidsIds()
            loadedProfiles.forEach { (id, nameColor) ->
                profiles.add(UserProfile(id, nameColor.first, nameColor.first.firstOrNull()?.uppercase() ?: "U", Color(nameColor.second.toInt()), id in kids, pictures[id].orEmpty()))
            }
            settleOwner()
            relock()
            opens = storage.getBool(OPENS, true)
            arriveAt(grownUp())
        }
    }
}
