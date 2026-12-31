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

// 13 section 8: a value is never joined into SQL. Room checks its own queries; this one looks for the rest.
val sqlCheck = tasks.register("sqlCheck") {
    val sources = fileTree(".") { include("app/src/main/**/*.kt", "core/src/main/**/*.kt", "sms/src/main/**/*.kt") }
    val root = projectDir
    doLast {
        // A text that starts as SQL, with the texts written after it. Then a value in it, or one after it
        val text = """"(?:""\s*+)?(?:SELECT|INSERT|UPDATE|DELETE|REPLACE|CREATE|DROP|ALTER|WITH|PRAGMA)\b[^"\\]*+(?:\\.[^"\\]*+)*+"+(?:\s*\+\s*"[^"\\]*+(?:\\.[^"\\]*+)*+")*"""
        val joined = Regex("$text(\\s*\\+)?")
        val unknown = Regex("""\b(?:execSQL|rawQuery|compileStatement|SimpleSQLiteQuery)\s*\(\s*+(?!")""")
        val hits = sources.files.sorted().flatMap { f ->
            val code = f.readText()
            val bad = joined.findAll(code).filter { '$' in it.value || it.groupValues[1].isNotEmpty() } + unknown.findAll(code)
            bad.map { "${f.relativeTo(root)}:${code.take(it.range.first).count { c -> c == '\n' } + 1}" }
        }
        check(hits.isEmpty()) { "SQL with a value joined into it, or made elsewhere; bind it with ? (13): $hits" }
    }
}

// Everything GitHub runs, so the PC and GitHub never disagree (10 section 5).
tasks.register("ciCheck") {
    group = "verification"
    description = "Tests, lint, debug and release builds, and the Q1, Q3, 08 and SQL checks."
    dependsOn(
        ":core:test", ":sms:test", ":app:testDebugUnitTest", ":app:lintDebug",
        ":app:assembleDebug", ":app:networkScan", ":app:apkSizeCheck", ":app:senderFilesCheck", migrationCheck, sqlCheck,
    )
}
