plugins {
    id("com.android.application") version "8.13.1" apply false
    kotlin("android") version "2.2.21" apply false
    kotlin("jvm") version "2.2.21" apply false
    kotlin("plugin.serialization") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
}

val formatter by configurations.creating

dependencies { formatter("com.facebook:ktfmt:0.58:with-dependencies@jar") }

fun JavaExec.kotlinFormat(checkOnly: Boolean) {
    group = "verification"
    classpath = formatter
    mainClass.set("com.facebook.ktfmt.cli.Main")
    args("--kotlinlang-style")
    if (checkOnly) args("--dry-run", "--set-exit-if-changed")
    args("core/src", "app/src")
}

tasks.register<JavaExec>("formatKotlin") { kotlinFormat(false) }

tasks.register<JavaExec>("checkKotlinFormat") { kotlinFormat(true) }
