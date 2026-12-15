plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    applicationName = "morphe-helper-cli"
    mainClass.set("dev.fakh.morphehelpercli.MainKt")
}

dependencies {
    implementation(project(":core"))
    implementation("com.google.code.gson:gson:2.13.2")
}
