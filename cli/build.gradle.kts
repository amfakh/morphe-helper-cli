plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("dev.fakh.dl.MainKt")
}

dependencies {
    implementation(project(":core"))
    implementation("com.google.code.gson:gson:2.13.2")
}
