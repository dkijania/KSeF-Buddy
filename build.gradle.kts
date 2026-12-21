// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.
import com.diffplug.gradle.spotless.KotlinExtension
import com.diffplug.gradle.spotless.SpotlessExtension

plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.androidKotlinMultiplatformLibrary) apply false
    alias(libs.plugins.androidTest) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidxRoom) apply false
    alias(libs.plugins.spotless)
}

configure<SpotlessExtension> {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**/*.kt", "spotless/**/*.kt", BUDDY_SOURCES)
        ktfmt(libs.ktfmt.get().version).kotlinlangStyle()
        licenseHeaderFile(rootProject.file("spotless/copyright.kt"))
    }
    // Nowe pliki KSeF Buddy (pakiety `buddy`) mają własny nagłówek; pliki upstreamu zachowują
    // nagłówek KG Soft. Zob. NOTICE.
    format("kotlinBuddy", KotlinExtension::class.java) {
        target(BUDDY_SOURCES)
        targetExclude("**/build/**/*.kt")
        ktfmt(libs.ktfmt.get().version).kotlinlangStyle()
        licenseHeaderFile(rootProject.file("spotless/copyright-buddy.kt"))
    }
}

val BUDDY_SOURCES = "**/buddy/**/*.kt"
