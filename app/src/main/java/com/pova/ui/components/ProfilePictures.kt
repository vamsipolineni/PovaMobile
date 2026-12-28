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

enum class PictureKind(val label: String) { LETTER("Letter"), ANIMALS("Animals"), CHARACTERS("Characters"), THINGS("Things") }

/**
 * The pictures a profile can have, from Microsoft's Fluent Emoji (see NOTICE.md). The key is what gets saved, so it must never change:
 * that is why the boat is still called "harbour".
 */
enum class ProfilePicture(val key: String, val label: String, val kind: PictureKind, @DrawableRes val image: Int, val colour: Color) {
    FOX("fox", "Fox", PictureKind.ANIMALS, R.drawable.toy_fox, Color(0xFF2F7D6B)),
    CAT("cat", "Cat", PictureKind.ANIMALS, R.drawable.toy_cat, Color(0xFFB5638A)),
    OWL("owl", "Owl", PictureKind.ANIMALS, R.drawable.toy_owl, Color(0xFF464CA0)),
    BEAR("bear", "Bear", PictureKind.ANIMALS, R.drawable.toy_bear, Color(0xFFD9964A)),
    PANDA("panda", "Panda", PictureKind.ANIMALS, R.drawable.toy_panda, Color(0xFF5DA562)),
    RABBIT("rabbit", "Rabbit", PictureKind.ANIMALS, R.drawable.toy_rabbit, Color(0xFF6A97D6)),
    PENGUIN("penguin", "Penguin", PictureKind.ANIMALS, R.drawable.toy_penguin, Color(0xFF6FAFD6)),
    LION("lion", "Lion", PictureKind.ANIMALS, R.drawable.toy_lion, Color(0xFFB94F5E)),
    TIGER("tiger", "Tiger", PictureKind.ANIMALS, R.drawable.toy_tiger, Color(0xFF7452C8)),
    FROG("frog", "Frog", PictureKind.ANIMALS, R.drawable.toy_frog, Color(0xFFCB5584)),
    MONKEY("monkey", "Monkey", PictureKind.ANIMALS, R.drawable.toy_monkey, Color(0xFF4A67B4)),
    UNICORN("unicorn", "Unicorn", PictureKind.ANIMALS, R.drawable.toy_unicorn, Color(0xFF2F9692)),
    KOALA("koala", "Koala", PictureKind.ANIMALS, R.drawable.toy_koala, Color(0xFFD37844)),
    DRAGON("dragon", "Dragon", PictureKind.ANIMALS, R.drawable.toy_dragon, Color(0xFF39407F)),
    OCTOPUS("octopus", "Octopus", PictureKind.ANIMALS, R.drawable.toy_octopus, Color(0xFF2C8FB5)),
    DOG("dog", "Dog", PictureKind.ANIMALS, R.drawable.toy_dog, Color(0xFF55A680)),
    ASTRONAUT("astronaut", "Astronaut", PictureKind.CHARACTERS, R.drawable.toy_astronaut, Color(0xFF39407F)),
    DETECTIVE("detective", "Detective", PictureKind.CHARACTERS, R.drawable.toy_detective, Color(0xFF8E6A40)),
    PIRATE("pirate", "Pirate", PictureKind.CHARACTERS, R.drawable.toy_pirate, Color(0xFF2F9692)),
    ROBOT("robot", "Robot", PictureKind.CHARACTERS, R.drawable.toy_robot, Color(0xFFE88A45)),
    WIZARD("wizard", "Wizard", PictureKind.CHARACTERS, R.drawable.toy_wizard, Color(0xFF7452C8)),
    QUEEN("queen", "Queen", PictureKind.CHARACTERS, R.drawable.toy_queen, Color(0xFFCB5584)),
    GHOST("ghost", "Ghost", PictureKind.CHARACTERS, R.drawable.toy_ghost, Color(0xFF4A67B4)),
    COWBOY("cowboy", "Cowboy", PictureKind.CHARACTERS, R.drawable.toy_cowboy, Color(0xFFA8553A)),
    ALIEN("alien", "Alien", PictureKind.CHARACTERS, R.drawable.toy_alien, Color(0xFF5B3A86)),
    NINJA("ninja", "Ninja", PictureKind.CHARACTERS, R.drawable.toy_ninja, Color(0xFFB8475F)),
    VAMPIRE("vampire", "Vampire", PictureKind.CHARACTERS, R.drawable.toy_vampire, Color(0xFF3D5A9E)),
    PUMPKIN("pumpkin", "Pumpkin", PictureKind.CHARACTERS, R.drawable.toy_pumpkin, Color(0xFF3A7D68)),
    DINOSAUR("dinosaur", "Dinosaur", PictureKind.CHARACTERS, R.drawable.toy_dinosaur, Color(0xFFC9743A)),
    SNOWMAN("snowman", "Snowman", PictureKind.CHARACTERS, R.drawable.toy_snowman, Color(0xFF4B84C4)),
    GENIE("genie", "Genie", PictureKind.CHARACTERS, R.drawable.toy_genie, Color(0xFFA2508F)),
    SUPERHERO("superhero", "Superhero", PictureKind.CHARACTERS, R.drawable.toy_superhero, Color(0xFFD9A23B)),
    HARBOUR("harbour", "Boat", PictureKind.THINGS, R.drawable.toy_harbour, Color(0xFF3F8A6C)),
    DESERT("desert", "Desert", PictureKind.THINGS, R.drawable.toy_desert, Color(0xFFC65A41)),
    SEA("sea", "Wave", PictureKind.THINGS, R.drawable.toy_sea, Color(0xFF274B8F)),
    SPACE("space", "Planet", PictureKind.THINGS, R.drawable.toy_space, Color(0xFF5B3A86)),
    FOREST("forest", "Tree", PictureKind.THINGS, R.drawable.toy_forest, Color(0xFF6E8F4F)),
    CITY("city", "City", PictureKind.THINGS, R.drawable.toy_city, Color(0xFF4B2C8C)),
    ROAD("road", "Car", PictureKind.THINGS, R.drawable.toy_road, Color(0xFF3C7FA8)),
    ROSE("rose", "Rose", PictureKind.THINGS, R.drawable.toy_rose, Color(0xFFD98AA8)),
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
