import com.android.build.api.artifact.SingleArtifact
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    // No org.jetbrains.kotlin.android: AGP 9 compiles Kotlin itself ("built-in Kotlin").
    alias(libs.plugins.kotlin.compose)
}

// The Seidl signing key (the same one as every Seidl app: ~/keys/seidlgames-upload.jks). The
// credentials live in keystore.properties in the project root, gitignored and never committed
// (template: keystore.properties.example). Without it `assembleRelease` builds an unsigned APK
// and tool/publish.py signs it afterwards with apksigner; the certificate is the same either way.
val keystoreProperties = Properties()
val keystorePropertiesFile: File = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.reader(Charsets.UTF_8).use { keystoreProperties.load(it) }
}
// A file still holding the template's placeholders counts as absent, so a prepared but unfilled
// keystore.properties never breaks the build (or signs with a wrong password).
val hasReleaseKey = keystoreProperties.getProperty("storePassword")
    ?.let { it.isNotBlank() && !it.startsWith("THE_") } == true

// Where the store reads its catalogue and where tool/publish.py puts the APKs. One place for both
// values; WORKFLOW.md explains them. Change the repository here and in tool/publish.py (GITHUB_REPO).
val storeRepo = "SeidlGames/SeidlStore"
val catalogUrl = "https://raw.githubusercontent.com/$storeRepo/main/catalog/apps.json"

android {
    namespace = "eu.seidl.store"
    // Android 17, what the Galaxy Z Fold 8 ships with (the same toolchain as Seidl Health).
    compileSdk = 37

    defaultConfig {
        // Next to eu.seidl.games, eu.seidl.habits, eu.seidl.health and eu.seidl.clock. Debug
        // adds ".debug" so a development build can sit next to the installed store.
        applicationId = "eu.seidl.store"
        minSdk = 33
        targetSdk = 37
        // Raise both for every publish (tool/publish.py refuses an APK whose versionCode is not
        // higher than the one in the catalogue).
        versionCode = 3
        versionName = "0.1.2"

        buildConfigField("String", "CATALOG_URL", "\"$catalogUrl\"")
        buildConfigField("String", "STORE_REPO", "\"$storeRepo\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                val store = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias") ?: "upload"
                // The Seidl keystore has one password: a missing or placeholder keyPassword is the store's.
                keyPassword = keystoreProperties.getProperty("keyPassword")
                    ?.takeIf { it.isNotBlank() && !it.startsWith("THE_") } ?: store
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = store
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        // The app's languages; without this the libraries' translations would mix in others.
        localeFilters += listOf("en", "de")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Every assembled APK is also copied to <project>/apk/ as
// "<yyyy-MM-dd_HH-mm>_SeidlStore_<variant>.apk" (local build time), as in the other Seidl apps.
// The folder is gitignored and survives `clean`.
abstract class CopyNamedApk : DefaultTask() {
    @get:InputFiles
    abstract val apkDir: DirectoryProperty

    @get:Input
    abstract val variantName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm"))
        val target = outputDir.get().asFile.apply { mkdirs() }
        apkDir.get().asFile.listFiles { f -> f.extension == "apk" }.orEmpty().forEach { apk ->
            val named = target.resolve("${stamp}_SeidlStore_${variantName.get()}.apk")
            apk.copyTo(named, overwrite = true)
            logger.lifecycle("APK: ${named.absolutePath}")
        }
    }
}

androidComponents {
    onVariants { variant ->
        val suffix = variant.name.replaceFirstChar { it.uppercase() }
        val copyApk = tasks.register<CopyNamedApk>("copy${suffix}NamedApk") {
            apkDir.set(variant.artifacts.get(SingleArtifact.APK))
            variantName.set(variant.name)
            outputDir.set(rootProject.layout.projectDirectory.dir("apk"))
        }
        tasks.matching { it.name == "assemble$suffix" }.configureEach { finalizedBy(copyApk) }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    // Catalog.parse uses org.json; the SDK stub returns nothing, so the tests need the real one.
    testImplementation(libs.json)
}
