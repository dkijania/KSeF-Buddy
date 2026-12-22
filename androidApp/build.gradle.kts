// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.
import java.util.Properties
import kotlin.apply

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.baselineprofile)
}

val buddyRelease =
    Properties().apply {
        file("buddy-release.properties").reader(Charsets.UTF_8).use { load(it) }
    }

android {
    namespace = "com.kgurgul.openksef"
    compileSdk {
        version =
            release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
    }

    defaultConfig {
        // KSeF Buddy: identyfikator i wersja w buddy-release.properties (jedno miejsce na wydanie).
        // Zmienne VERSION_CODE / VERSION_NAME z CI upstreamu nadal mają pierwszeństwo.
        applicationId = buddyRelease.getProperty("applicationId")
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode =
            System.getenv("VERSION_CODE")?.toIntOrNull()
                ?: buddyRelease.getProperty("versionCode").toInt()
        versionName = System.getenv("VERSION_NAME") ?: buddyRelease.getProperty("versionName")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        getByName("debug") {
            val debugSigningConfig = AndroidSigningConfig.getDebugProperties(rootProject.rootDir)
            storeFile = file(debugSigningConfig.getProperty(AndroidSigningConfig.KEY_PATH))
            keyAlias = debugSigningConfig.getProperty(AndroidSigningConfig.KEY_ALIAS)
            keyPassword = debugSigningConfig.getProperty(AndroidSigningConfig.KEY_PASS)
            storePassword = debugSigningConfig.getProperty(AndroidSigningConfig.KEY_PASS)
        }
    }
    buildTypes {
        release {
            // KSeF Buddy: release powstaje bez podpisu (app-release-unsigned.apk). Właściciel
            // podpisuje APK lokalnie, poza buildem; Gradle nie czyta żadnych danych klucza release.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            enableUnitTestCoverage = true
            applicationIdSuffix = ".debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

baselineProfile {
    saveInSrc = true
}

dependencies {
    implementation(projects.shared)
    // KSeF Buddy: daty faktur w kodzie aplikacji (demo w debug).
    implementation(libs.kotlinx.datetime)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
    testImplementation(libs.kotlin.testJunit)
    testImplementation(libs.kotlinx.coroutines.test)
    "baselineProfile"(projects.androidApp.baselineprofile)
}

object AndroidSigningConfig {

    const val KEY_PATH = "KEYSTORE_PATH"
    const val KEY_PASS = "KEYSTORE_PASS"
    const val KEY_ALIAS = "KEYSTORE_ALIAS"

    fun getDebugProperties(rootDir: File) =
        Properties().apply {
            setProperty(KEY_PATH, "${rootDir.path}/androidApp/debug.keystore")
            setProperty(KEY_PASS, "android")
            setProperty(KEY_ALIAS, "androiddebugkey")
            setProperty(KEY_PASS, "android")
        }
}
