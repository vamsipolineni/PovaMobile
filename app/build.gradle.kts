import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
    id("io.github.takahirom.roborazzi")
}

val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { keystoreProps.load(it) }
}

// Optional: a file "trakt.properties" with id= and secret= builds pova's own Trakt key in. Never commit it.
val traktProps = Properties()
rootProject.file("trakt.properties").takeIf { it.exists() }?.inputStream()?.use { traktProps.load(it) }

// Optional: a file "sync.properties" with simkl= and anilist= (the numbers of pova's own free apps there) builds them in. Never commit it.
val syncProps = Properties()
rootProject.file("sync.properties").takeIf { it.exists() }?.inputStream()?.use { syncProps.load(it) }

// Optional: a file "firebase.properties" with key= and project= turns accounts on, google= adds the Google button, and privacy= is the page about them. See README.md.
val firebaseProps = Properties()
rootProject.file("firebase.properties").takeIf { it.exists() }?.inputStream()?.use { firebaseProps.load(it) }

android {
    namespace = "com.pova.ui"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pova.ui"
        minSdk = 26
        targetSdk = 35
        // Always higher than the one before, also when the name starts again: Android refuses to install an older number over a newer one.
        versionCode = 36
        versionName = "1.0.8"
        buildConfigField("String", "FIREBASE_KEY", "\"${firebaseProps.getProperty("key", "").trim()}\"")
        buildConfigField("String", "FIREBASE_PROJECT", "\"${firebaseProps.getProperty("project", "").trim()}\"")
        buildConfigField("String", "GOOGLE_CLIENT", "\"${firebaseProps.getProperty("google", "").trim()}\"")
        buildConfigField("String", "PRIVACY_URL", "\"${firebaseProps.getProperty("privacy", "").trim()}\"")
        buildConfigField("String", "TRAKT_ID", "\"${traktProps.getProperty("id", "").trim()}\"")
        buildConfigField("String", "TRAKT_SECRET", "\"${traktProps.getProperty("secret", "").trim()}\"")
        buildConfigField("String", "SIMKL_ID", "\"${syncProps.getProperty("simkl", "").trim()}\"")
        buildConfigField("String", "ANILIST_ID", "\"${syncProps.getProperty("anilist", "").trim()}\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Debug and preview builds are separate apps, so they never replace an installed release.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "pova debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without keystore.properties the APK stays unsigned, so a release can't ship with a debug key.
            signingConfig = signingConfigs.findByName("release")
        }
        // Release speed, debug key: for trying a build on a phone next to the real app.
        create("preview") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            manifestPlaceholders["appLabel"] = "pova preview"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            // Data tests change state that no page listens to; a page test after them in the same process would wait for ever.
            it.setForkEvery(1L)
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
        }
    }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val media3 = "1.6.1"
    val room = "2.6.1"
    val coil = "3.1.0"

    implementation(platform("androidx.compose:compose-bom:2025.01.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.materialkolor:material-kolor:2.0.2")

    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Logging in with Google
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Storage, paging and background work
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")
    implementation("androidx.paging:paging-compose:3.3.5")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Networking and images
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")
    implementation("io.coil-kt.coil3:coil-compose:$coil")
    implementation("io.coil-kt.coil3:coil-network-okhttp:$coil")

    // Playback
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-cast:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // Software decoders for DTS, TrueHD, AC-3 and similar tracks. GPL-3.0: see NOTICE.md.
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:$media3+2")

    baselineProfile(project(":benchmark"))

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation("androidx.work:work-testing:2.10.0")
    testImplementation("androidx.paging:paging-testing:3.3.5")
    testImplementation(platform("androidx.compose:compose-bom:2025.01.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.44.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.44.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
