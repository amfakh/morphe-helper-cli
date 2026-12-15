plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
}

kotlin {
    jvmToolchain(21)
}

// Upstream sources are compiled in place, never copied, so merging upstream stays clean.
// Android-only files are left out and the android.* surface they need lives in src/shim.
sourceSets.main {
    kotlin.srcDir("src/main/kotlin")
    kotlin.srcDir("src/shim/kotlin")
    kotlin.srcDir("../app/src/main/kotlin/dev/rushi/apkdownloadhelper/download")
    kotlin.srcDir("../app/src/main/kotlin/dev/rushi/apkdownloadhelper/sources")
    kotlin.srcDir("../app/src/main/kotlin/dev/rushi/apkdownloadhelper/ui/model")
    kotlin.srcDir("../app/src/main/kotlin/dev/rushi/apkdownloadhelper/ui/screen/captcha")
    kotlin.exclude(
        "**/CaptchaBrowserScreen.kt",
        "**/CaptchaScripts.kt",
        "**/StoreBrowserScripts.kt",
        "**/TrackingStore.kt",
        "**/FavouriteApps.kt",
        "**/AuroraParser.kt",
        "**/TrackedApps.kt",
    )
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation("com.google.re2j:re2j:1.8")
    implementation("net.dongliu:apk-parser:2.6.10")
    implementation("com.squareup.okhttp3:okhttp:5.3.2")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:5.3.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("org.jsoup:jsoup:1.22.1")
    implementation("org.json:json:20250517")
}
