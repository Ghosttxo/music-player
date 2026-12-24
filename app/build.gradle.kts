import java.util.Base64
import java.util.zip.GZIPInputStream
import java.io.ByteArrayInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.offlinemp3"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.offlinemp3"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "4.0"
    }

    // Release key comes from environment variables, never from the repository.
    signingConfigs {
        create("release") {
            System.getenv("KEYSTORE_FILE")?.let { storeFile = file(it) }
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "origin"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}


// The bundled Outfit font is kept compressed in source control and unpacked
// into generated Android resources before resource processing.
val outfitFontSource = layout.projectDirectory.file("src/main/font-assets/outfit-ascii-min.otf.gz.b64")
val generatedOutfitRes = layout.buildDirectory.dir("generated/res/outfitFont")
android.sourceSets.getByName("main").res.srcDir(generatedOutfitRes)

val extractOutfitFont by tasks.registering {
    inputs.file(outfitFontSource)
    outputs.file(generatedOutfitRes.map { it.file("font/outfit.otf") })

    doLast {
        val compressed = Base64.getDecoder().decode(outfitFontSource.asFile.readText().trim())
        val output = generatedOutfitRes.get().file("font/outfit.otf").asFile
        output.parentFile.mkdirs()
        GZIPInputStream(ByteArrayInputStream(compressed)).use { input ->
            output.outputStream().use { target -> input.copyTo(target) }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(extractOutfitFont)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Offline audio playback (Media3 / ExoPlayer)
    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-session:1.5.0")
    implementation("androidx.media3:media3-common:1.5.0")

    // Album art loading & color extraction
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
}
