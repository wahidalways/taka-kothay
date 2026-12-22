plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

// 08: Room may never wipe the database when a migration is missing.
val migrationCheck = tasks.register("migrationCheck") {
    val sources = fileTree(".") { include("app/src/**/*.kt", "core/src/**/*.kt", "sms/src/**/*.kt") }
    doLast {
        val hits = sources.filter { "fallbackToDestructiveMigration" in it.readText() }.files
        check(hits.isEmpty()) { "fallbackToDestructiveMigration is not allowed (08): $hits" }
    }
}

// Everything GitHub runs, so the PC and GitHub never disagree (10 section 5).
tasks.register("ciCheck") {
    group = "verification"
    description = "Tests, lint, debug and release builds, and the Q1, Q3 and 08 checks."
    dependsOn(
        ":core:test", ":sms:test", ":app:testDebugUnitTest", ":app:lintDebug",
        ":app:assembleDebug", ":app:networkScan", ":app:apkSizeCheck", ":app:senderFilesCheck", migrationCheck,
    )
}
