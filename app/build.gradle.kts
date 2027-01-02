// Modified for the Himangshu fork on 2026-11-18: Last.fm secrets are supplied locally, not committed.
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")

if (localPropertiesFile.exists()) {
  localProperties.load(localPropertiesFile.inputStream())
}

plugins {
  id("com.android.application")
  alias(libs.plugins.hilt)
  alias(libs.plugins.kotlin.ksp)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.protobufPlugin)
}

// Releases also build a plain universal APK for legacy updaters (see build-release-apk.yml);
// "-PnoSplits" disables config splitting for that compatibility build only.
val splitsDisabled = project.hasProperty("noSplits")

// vivo OriginOS Atomic Island only shows apps whose package name is on a list hardcoded in
// com.vivo.musicwidgetmix. Build with -PvivoIslandPackage=<listed package> (for example
// com.spotify.music, tested on OriginOS 7 / India) to install under that package.
// Opt-in only: the default below stays RajTune's own applicationId.
val vivoIslandPackage = project.findProperty("vivoIslandPackage")?.toString()?.takeIf { it.isNotBlank() }

// google-services.json only matches the default package, so skip Firebase for vivo builds.
val hasGoogleServicesConfig = file("google-services.json").exists() && vivoIslandPackage == null

if (hasGoogleServicesConfig) {
  apply(plugin = "com.google.gms.google-services")
  apply(plugin = "com.google.firebase.crashlytics")
  // Firebase configuration and Crashlytics are only valid for GMS release
  // variants. Keep every FOSS variant and every debug variant independent of
  // Google services, even when google-services.json is present locally.
  tasks.configureEach {
    val taskName = name
    val isFossVariant = taskName.contains("Foss", ignoreCase = true)
    val isDebugVariant = taskName.contains("Debug", ignoreCase = true)
    val isFirebaseTask =
      taskName.contains("GoogleServices", ignoreCase = true) ||
        taskName.contains("Crashlytics", ignoreCase = true)
    if (isFirebaseTask && (isFossVariant || isDebugVariant)) {
      enabled = false
    }
  }
}

android {
  namespace = "echo.music.iad1tya"
  compileSdk = 37
  ndkVersion = "28.2.13676358"

  defaultConfig {
    applicationId = vivoIslandPackage ?: "com.himangshu.rajgogoi.music"
    minSdk = 26
    targetSdk = 36
    versionCode = 218
    versionName = "1.4.57"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables.useSupportLibrary = true

    // Credentials are supplied locally or through CI secrets; never commit them.
    val lastFmKey =
      localProperties.getProperty("LASTFM_API_KEY") ?: System.getenv("LASTFM_API_KEY") ?: ""
    val lastFmSecret =
      localProperties.getProperty("LASTFM_SECRET") ?: System.getenv("LASTFM_SECRET") ?: ""

    buildConfigField("String", "LASTFM_API_KEY", "\"$lastFmKey\"")
    buildConfigField("String", "LASTFM_SECRET", "\"$lastFmSecret\"")

    // GitHub OAuth keys
    val githubClientId =
      localProperties.getProperty("GH_CLIENT_ID") ?: System.getenv("GH_CLIENT_ID") ?: ""
    val githubClientSecret =
      localProperties.getProperty("GH_CLIENT_SECRET") ?: System.getenv("GH_CLIENT_SECRET") ?: ""
    buildConfigField("String", "GH_CLIENT_ID", "\"$githubClientId\"")
    buildConfigField("String", "GH_CLIENT_SECRET", "\"$githubClientSecret\"")

    buildConfigField(
      "String",
      "FLOW_NEURO_BASE_URL",
      project.findProperty("FLOW_NEURO_BASE_URL")?.toString()?.let { "\"$it\"" }
        ?: "\"https://api.flowneuroengine.com\"",
    )
    buildConfigField(
      "String",
      "FLOW_NEURO_API_KEY",
      project.findProperty("FLOW_NEURO_API_KEY")?.toString()?.let { "\"$it\"" } ?: "\"\"",
    )

    // add nightly build label support
    val isNightly = project.hasProperty("nightly") && project.property("nightly") == "true"
    buildConfigField("Boolean", "IS_NIGHTLY", isNightly.toString())

    val discordApplicationId = "1518210534070292541"
    val discordApplicationIdLong = 1518210534070292541L
    val discordRedirectScheme = "discord-$discordApplicationId"

    buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
    buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
    buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
    manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme
  }

  flavorDimensions += listOf("abi", "variant")
  productFlavors {
    // FOSS variant (default) - F-Droid compatible, no Google Play Services
    create("foss") {
      dimension = "variant"
      isDefault = true
      buildConfigField("Boolean", "CAST_AVAILABLE", "false")
    }

    // GMS variant - with Google Cast support (requires Google Play Services)
    create("gms") {
      dimension = "variant"
      buildConfigField("Boolean", "CAST_AVAILABLE", "true")
    }

    create("universal") {
      dimension = "abi"
      buildConfigField("String", "ARCHITECTURE", "\"universal\"")
    }
    // NOTE: no ndk abiFilters here on purpose — AGP forbids ndk abiFilters
    // together with ABI splits (see the splits block below). Per-ABI native
    // separation now happens at packaging time via config splits, which carry
    // the same signing key, so the flavors' BuildConfig values stay for any
    // tooling that still selects these variants.
    create("arm64") {
      dimension = "abi"
      buildConfigField("String", "ARCHITECTURE", "\"arm64\"")
    }
    create("armeabi") {
      dimension = "abi"
      buildConfigField("String", "ARCHITECTURE", "\"armeabi\"")
    }
    create("x86") {
      dimension = "abi"
      buildConfigField("String", "ARCHITECTURE", "\"x86\"")
    }
    create("x86_64") {
      dimension = "abi"
      buildConfigField("String", "ARCHITECTURE", "\"x86_64\"")
    }
  }

  signingConfigs {
    create("persistentDebug") {
      storeFile = file("persistent-debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
    create("release") {
      val keystoreFile = rootProject.file("keystore.jks")
      if (keystoreFile.exists()) {
        storeFile = keystoreFile
      } else {
        val localKeystore = file("keystore/release.keystore")
        if (localKeystore.exists()) storeFile = localKeystore
      }
      // Prefer CI environment variables, with optional local.properties fallbacks.
      storePassword =
        localProperties.getProperty("STORE_PASSWORD") ?: System.getenv("STORE_PASSWORD")
      keyAlias = localProperties.getProperty("KEY_ALIAS") ?: System.getenv("KEY_ALIAS")
      keyPassword =
        localProperties.getProperty("KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD")
    }
    getByName("debug") {
      keyAlias = "androiddebugkey"
      keyPassword = "android"
      storePassword = "android"
      storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      isCrunchPngs = false
      isDebuggable = false
      val releaseKeystoreExists =
        rootProject.file("keystore.jks").exists() || file("keystore/release.keystore").exists()
      val releaseCredentialsPresent =
        !signingConfigs.getByName("release").storePassword.isNullOrBlank() &&
          !signingConfigs.getByName("release").keyAlias.isNullOrBlank() &&
          !signingConfigs.getByName("release").keyPassword.isNullOrBlank()
      if (releaseKeystoreExists && releaseCredentialsPresent) {
        signingConfig = signingConfigs.getByName("release")
      } else {
        logger.warn(
          "Release APK will be unsigned: provide keystore.jks (or app/keystore/release.keystore) " +
            "and STORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD via local.properties or environment."
        )
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")

    }
    debug {
      // The island matches the exact package name, so no suffix for vivo builds.
      applicationIdSuffix = if (vivoIslandPackage == null) ".debug" else null
      isDebuggable = true
      signingConfig = signingConfigs.getByName("debug")

    }
  }

  compileOptions {
    isCoreLibraryDesugaringEnabled = true
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }

  kotlin {
    jvmToolchain(21)
    compilerOptions {
      freeCompilerArgs.add("-Xannotation-default-target=param-property")
      jvmTarget.set(JvmTarget.JVM_21)
    }
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }

  lint {
    lintConfig = file("lint.xml")
    warningsAsErrors = false
    abortOnError = false
    checkDependencies = false
  }

  androidResources { generateLocaleConfig = true }

  packaging {
    jniLibs {
      useLegacyPackaging = true
      keepDebugSymbols +=
        listOf("**/libandroidx.graphics.path.so", "**/libdatastore_shared_counter.so")
    }
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "META-INF/NOTICE.md"
      excludes += "META-INF/CONTRIBUTORS.md"
      excludes += "META-INF/LICENSE.md"
      excludes += "META-INF/INDEX.LIST"
      excludes += "META-INF/io.netty.versions.properties"
      excludes += "META-INF/DEPENDENCIES"
    }
  }

  // Split release: a base APK (code/resources/assets, no native libs) plus one
  // config split per ABI holding that ABI's native libraries. Installing an
  // update with PackageInstaller.MODE_INHERIT_EXISTING only needs the splits
  // whose sha256 changed, so most users download dramatically less per update
  // while every split keeps the same applicationId, version and release
  // signature. The legacy single-APK flow is kept for older releases and is
  // the fallback when a split install fails.
  splits {
    abi {
      isEnable = !splitsDisabled
      reset()
      include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
      isUniversalApk = false
    }
  }

  // The release workflow turns the AAB into true config splits with
  // bundletool (see build-release-apk.yml): Gradle's splits.abi block only
  // produces standalone per-ABI APKs, which PackageInstaller cannot merge.
  // Only ABI config splits are wanted, so language/density resources stay in
  // the base APK instead of getting their own splits.
  bundle {
    language {
      enableSplit = false
    }
    density {
      enableSplit = false
    }
  }
}


protobuf {
  protoc { artifact = "com.google.protobuf:protoc:${libs.versions.protobuf.get()}" }
  generateProtoTasks {
    all().forEach { task ->
      task.builtins {
        create("java") { option("lite") }
        create("kotlin") { option("lite") }
      }
    }
  }
}

ksp {}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
  compilerOptions {
    freeCompilerArgs.addAll("-opt-in=kotlin.RequiresOptIn")
    suppressWarnings.set(false)
  }
}

dependencies {
  implementation("nl.dionsegijn:konfetti-compose:2.2.0")

  implementation(project(":core"))
  implementation(project(":playback"))
  implementation(project(":audio-dsp"))
  implementation(project(":dsp-core"))
  implementation(project(":usbaudio"))

  // Firebase - GMS flavor only (excluded from F-Droid / FOSS builds)
  "gmsImplementation"(platform("com.google.firebase:firebase-bom:35.3.0"))
  "gmsImplementation"("com.google.firebase:firebase-analytics")
  "gmsImplementation"("com.google.firebase:firebase-crashlytics")

  // GMS Location Services for high-accuracy weather AI context
  "gmsImplementation"(libs.play.services.location)

  implementation(libs.haze)
  implementation(libs.guava)
  implementation(libs.coroutines.guava)
  implementation(libs.concurrent.futures)

  implementation(libs.activity)
  implementation(libs.hilt.navigation)
  implementation(libs.datastore)

  implementation(libs.compose.runtime)
  implementation(libs.compose.foundation)
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.util)
  implementation(libs.compose.ui.tooling)
  implementation(libs.compose.animation)
  implementation(libs.compose.reorderable)

  implementation(libs.viewmodel)
  implementation(libs.viewmodel.compose)
  implementation(libs.lifecycle.process)

  implementation(libs.material3)
  implementation(libs.androidx.adaptive)
  implementation(libs.androidx.adaptive.layout)
  implementation(libs.androidx.adaptive.navigation)
  implementation(libs.palette)
  implementation(libs.materialKolor)

  implementation(libs.appcompat)
  implementation(libs.webkit)

  implementation(libs.coil)
  implementation(libs.coil.network.okhttp)

  implementation(libs.ucrop)

  implementation(libs.shimmer)

  implementation(libs.media3)
  implementation(libs.media3.session)
  implementation(libs.media3.hls)
  implementation(libs.media3.ui)
  implementation(libs.media3.okhttp)
  implementation(libs.media3.cronet)
  "gmsImplementation"("com.google.android.gms:play-services-cronet:18.0.1")

  // Google Cast - only included in GMS flavor (not available in F-Droid/FOSS builds)
  "gmsImplementation"(libs.mediarouter)
  "gmsImplementation"(libs.cast.framework)

  implementation(libs.room.runtime)
  implementation(libs.kuromoji.ipadic)
  implementation(libs.tinypinyin)

  implementation(libs.room.ktx)

  implementation(libs.apache.lang3)

  implementation(libs.hilt)
  ksp(libs.hilt.compiler)

  implementation(project(":innertube"))
  implementation("com.github.MetrolistGroup.innertubex:innertubex-android:v0.7.0")

  implementation(project(":lyrics"))
  implementation(project(":kugou"))
  implementation(project(":lrclib"))
  implementation(project(":betterlyrics"))
  implementation(project(":simpmusic"))
  implementation(project(":youlyplus"))
  implementation(project(":canvas"))
  implementation(project(":shazamkit"))
  implementation(project(":artistvideo"))
  implementation(project(":applecanvas"))
  implementation(project(":echomusiccanvas"))
  implementation(project(":paxsenixlyrics"))
  implementation(project(":unison"))
  implementation(project(":lastfm"))
  implementation(project(":spotifycore"))

  implementation(libs.ktor.client.core)
  implementation(libs.retrofit)
  implementation(libs.retrofit.gson)
  implementation(libs.ktor.client.okhttp)
  implementation(libs.ktor.client.content.negotiation)
  implementation(libs.ktor.serialization.json)

  // Protobuf for message serialization (lite version for Android)
  implementation(libs.protobuf.javalite)
  implementation(libs.protobuf.kotlin.lite)

  coreLibraryDesugaring(libs.desugaring)
  implementation(libs.timber)
  implementation(libs.smoothCorner)
  implementation(libs.lottie.compose)
  implementation("androidx.compose.material:material-icons-extended:1.7.8")
  implementation(libs.work.runtime.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.ffmpeg.kit.audio)
  implementation("io.github.dokar3:quickjs-kt-android:1.0.14")
  implementation("com.microsoft.onnxruntime:onnxruntime-android:1.28.0")
  implementation("com.github.wendykierp:JTransforms:3.1")

  testImplementation(libs.junit)
  testImplementation(libs.json)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
}
