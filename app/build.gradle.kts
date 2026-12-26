import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Minutes since the end of 2023: a newer build always has a higher number, wherever it is made, so a new APK installs over the old one and keeps your data.
val buildNumber = ((System.currentTimeMillis() / 1000 - 1_700_000_000L) / 60).toInt()

// -Pgame builds the version for Google Play: only the game, without the daily practice, under its own name
val game = project.hasProperty("game")

android {
    namespace = "app.steady"
    compileSdk = 36

    defaultConfig {
        // a stand-in, as long as the real name, which is written into the finished bundle when it gets its key: tools/bundle.sh
        applicationId = if (game) "app.steady.game" else "app.steady.personal"
        buildConfigField("boolean", "GAME_ONLY", "$game")
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "${if (game) "1.0" else "2.0"}.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
    }

    // One permanent key, so every new version installs as an update and keeps your data. Without the key here (it is never published),
    // the APK gets the temporary key of the machine and is signed again later: tools/sign.sh
    val signingProps = Properties().apply {
        val f = file("signing/signing.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    val own = file("signing/steady.jks").exists()
    signingConfigs {
        if (own) create("steady") {
            storeFile = file("signing/steady.jks")
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            // Signed for real afterwards, away from here: tools/sign.sh (the private app), tools/bundle.sh (Google Play).
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (own) "steady" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    if (game) {
        sourceSets["main"].manifest.srcFile("src/game/AndroidManifest.xml")
        androidResources.ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~:!cards.json"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
}
