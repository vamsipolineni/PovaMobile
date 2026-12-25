package com.pova.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.asDrawable
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import com.pova.ui.R
import com.pova.ui.model.UserProfile
import com.pova.ui.theme.PovaDisplayFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class PictureKind(val label: String) { LETTER("Letter"), CHARACTERS("Characters"), ANIMALS("Animals"), SCENES("Scenes") }

/** The pictures a profile can have. All of them were drawn for pova. The key is what gets saved, so it must never change. */
enum class ProfilePicture(val key: String, val label: String, val kind: PictureKind, @DrawableRes val image: Int, val colour: Color) {
    ASTRONAUT("astronaut", "Astronaut", PictureKind.CHARACTERS, R.drawable.face_astronaut, Color(0xFF39407F)),
    DETECTIVE("detective", "Detective", PictureKind.CHARACTERS, R.drawable.face_detective, Color(0xFFA67A4A)),
    PIRATE("pirate", "Pirate", PictureKind.CHARACTERS, R.drawable.face_pirate, Color(0xFF2F9692)),
    ROBOT("robot", "Robot", PictureKind.CHARACTERS, R.drawable.face_robot, Color(0xFFE88A45)),
    WIZARD("wizard", "Wizard", PictureKind.CHARACTERS, R.drawable.face_wizard, Color(0xFF7452C8)),
    QUEEN("queen", "Queen", PictureKind.CHARACTERS, R.drawable.face_queen, Color(0xFFCB5584)),
    GHOST("ghost", "Ghost", PictureKind.CHARACTERS, R.drawable.face_ghost, Color(0xFF4A67B4)),
    COWBOY("cowboy", "Cowboy", PictureKind.CHARACTERS, R.drawable.face_cowboy, Color(0xFFD37844)),
    FOX("fox", "Fox", PictureKind.ANIMALS, R.drawable.face_fox, Color(0xFF55A680)),
    CAT("cat", "Cat", PictureKind.ANIMALS, R.drawable.face_cat, Color(0xFFD587A2)),
    OWL("owl", "Owl", PictureKind.ANIMALS, R.drawable.face_owl, Color(0xFF464CA0)),
    BEAR("bear", "Bear", PictureKind.ANIMALS, R.drawable.face_bear, Color(0xFFE6A854)),
    PANDA("panda", "Panda", PictureKind.ANIMALS, R.drawable.face_panda, Color(0xFF6BB56E)),
    RABBIT("rabbit", "Rabbit", PictureKind.ANIMALS, R.drawable.face_rabbit, Color(0xFF7BAAE6)),
    PENGUIN("penguin", "Penguin", PictureKind.ANIMALS, R.drawable.face_penguin, Color(0xFF7CBDE2)),
    LION("lion", "Lion", PictureKind.ANIMALS, R.drawable.face_lion, Color(0xFFD67268)),
    HARBOUR("harbour", "Harbour", PictureKind.SCENES, R.drawable.scene_harbour, Color(0xFF3F8A6C)),
    DESERT("desert", "Desert", PictureKind.SCENES, R.drawable.scene_dunes, Color(0xFFC65A41)),
    SEA("sea", "Sea", PictureKind.SCENES, R.drawable.scene_reef, Color(0xFF1C8CB0)),
    SPACE("space", "Space", PictureKind.SCENES, R.drawable.scene_space, Color(0xFF5B3A86)),
    FOREST("forest", "Forest", PictureKind.SCENES, R.drawable.scene_forest, Color(0xFF4F7F8E)),
    CITY("city", "City", PictureKind.SCENES, R.drawable.scene_city, Color(0xFF4B2C8C)),
    ROAD("road", "Road", PictureKind.SCENES, R.drawable.scene_road, Color(0xFFD98058)),
    ROSE("rose", "Rose", PictureKind.SCENES, R.drawable.scene_rose, Color(0xFFB0527A)),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

/** The colour that goes with somebody: of their picture, or the one they chose. */
val UserProfile.look: Color get() = ProfilePicture.of(picture)?.colour ?: color

/** Somebody's own photo. It stays in a place that is never part of a phone backup, and is not in pova's backup file either. */
object ProfilePhoto {
    private const val MARK = "photo:"

    /** What a profile remembers. The time makes a new photo appear at once. */
    fun mark() = MARK + System.currentTimeMillis()
    fun isPhoto(picture: String) = picture.startsWith(MARK)

    fun folder(context: Context) = File(context.noBackupFilesDir, "profile_photos")

    // The name comes from a backup file too, so nothing but letters and numbers may be in it.
    fun file(folder: File, profileId: String) = File(folder, profileId.filter { it.isLetterOrDigit() } + ".jpg")

    /** The middle of a chosen photo as a square, turned the right way up. Null when it cannot be read. */
    suspend fun read(context: Context, from: android.net.Uri): Bitmap? = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context).data(from).size(512, 512).scale(Scale.FILL).allowHardware(false).build()
        val image = (context.imageLoader.execute(request) as? SuccessResult)?.image ?: return@withContext null
        val whole = (image.asDrawable(context.resources) as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@withContext null
        val side = minOf(whole.width, whole.height)
        Bitmap.createBitmap(whole, (whole.width - side) / 2, (whole.height - side) / 2, side, side)
    }

    fun save(folder: File, profileId: String, photo: Bitmap): Boolean = runCatching {
        val file = file(folder, profileId)
        file.parentFile?.mkdirs()
        file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }.getOrDefault(false)

    fun delete(folder: File, profileId: String) { file(folder, profileId).delete() }
}

/** Somebody's picture in a circle. Without one, or when a photo is not on this device, their letter. */
@Composable
fun ProfileCircle(profile: UserProfile, size: Dp, modifier: Modifier = Modifier, justPicked: Bitmap? = null) {
    val drawn = ProfilePicture.of(profile.picture)
    Box(modifier.size(size).clip(CircleShape).background(profile.color.profileFill()).border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape), Alignment.Center) {
        if (drawn == null) NameText(profile.initial, color = Color.White, fontSize = (size.value * 0.42f).sp, fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold)
        val whole = Modifier.fillMaxSize()
        when {
            drawn != null -> Image(painterResource(drawn.image), null, whole, contentScale = ContentScale.Crop)
            justPicked != null -> Image(remember(justPicked) { justPicked.asImageBitmap() }, null, whole, contentScale = ContentScale.Crop)
            ProfilePhoto.isPhoto(profile.picture) -> {
                val context = LocalContext.current
                AsyncImage(
                    remember(profile.id, profile.picture) { ImageRequest.Builder(context).data(ProfilePhoto.file(ProfilePhoto.folder(context), profile.id)).memoryCacheKey(profile.id + profile.picture).build() },
                    null, whole, contentScale = ContentScale.Crop,
                )
            }
        }
    }
}
