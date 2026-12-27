import java.io.ByteArrayOutputStream
import java.util.zip.ZipFile
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Q6 (08): every database version's schema is kept in the repo, so each change shows up in review.
room { schemaDirectory("$projectDir/schemas") }

android {
    namespace = "io.github.wahidalways.takakothay"
    compileSdk { version = release(37) { minorApiLevel = 2 } }  // Compose 1.13 needs 37.1 or newer

    defaultConfig {
        applicationId = "io.github.wahidalways.takakothay"
        minSdk { version = release(26) }
        // 36, not 37: Android 17 holds back SMS with codes from apps that target it (07 section 11).
        targetSdk { version = release(36) }
        // Plain values, never worked out by code, so F-Droid's update check can read them (11 section 2).
        versionCode = 10000
        versionName = "1.0.0"
    }

    signingConfigs {
        // Committed on purpose: every build installs over the last one. Signs only the test app (10 section 4).
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // As fast as the release, over the test app with its data: to measure, and to try on a phone.
        create("quick") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    // Its name too, or a phone with both shows two apps called the same.
    sourceSets.getByName("quick").res.srcDir("src/debug/res")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }
    androidResources {
        generateLocaleConfig = true
        // The app's own two languages: the libraries bring their words in about 80 more, a fifth of the APK
        localeFilters += listOf("en", "bn")
    }

    // Copies of the Apache licence, which About shows whole, and lists only kotlin-reflect reads
    packaging.resources.excludes += setOf("META-INF/**/LICENSE.txt", "META-INF/*.version", "META-INF/**/*.kotlin_module", "**/*.kotlin_builtins")

    // F-Droid's scanner rejects an APK carrying Google's dependency block (11 section 7).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Room's tests, and those that read the app's words, run on the PC with Robolectric as Android 8.0, the oldest phone (Q7); 8.0 runs on JDK 17.
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all { it.jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED", "--add-opens=java.base/java.util=ALL-UNNAMED") }

    lint {
        // Missing Bangla, Android 8.0 gaps and broken placeholders fail the build (07 section 5, 09 section 4).
        fatal += setOf(
            "MissingTranslation", "NewApi",
            "StringFormatInvalid", "StringFormatMatches", "StringFormatCount",
            "MissingQuantity", "ImpliedQuantity",
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":sms"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.appcompat)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.core.ktx)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.biometric)
    implementation(libs.work.runtime)
    ksp(libs.room.compiler)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.ui.tooling.preview)
}

val releaseApk = layout.buildDirectory.file("outputs/apk/release/app-release-unsigned.apk")

// Q1 (07 section 8): only the classes on the allow-list may go online. dexdump lists every class in the shrunk release
// app; the build fails, naming the class, if any other one touches URL connections, sockets, TLS or WebView.
abstract class NetworkScan : DefaultTask() {
    @get:InputFile abstract val apk: RegularFileProperty
    @get:InputFile abstract val mapping: RegularFileProperty
    @get:InputFile abstract val allowList: RegularFileProperty
    @get:InputFile abstract val dexdump: RegularFileProperty
    @get:Inject abstract val exec: ExecOperations

    @TaskAction
    fun scan() {
        val network = listOf(
            "Ljava/net/URL;", "Ljava/net/URLConnection;", "Ljava/net/HttpURLConnection;",
            "Ljava/net/Socket;", "Ljava/net/ServerSocket;", "Ljava/net/DatagramSocket;",
            "Ljava/nio/channels/SocketChannel;", "Ljava/nio/channels/DatagramChannel;",
            "Ljavax/net/", "Landroid/net/http/", "Landroid/webkit/WebView;",
        )
        // dexdump.exe on Windows can't read inside an APK, so each classes*.dex is copied out first.
        val dump = ByteArrayOutputStream()
        ZipFile(apk.get().asFile).use { zip ->
            zip.entries().asSequence().filter { Regex("classes\\d*\\.dex").matches(it.name) }.forEach { entry ->
                val dex = File(temporaryDir, entry.name)
                zip.getInputStream(entry).use { input -> dex.outputStream().use { input.copyTo(it) } }
                exec.exec { commandLine(dexdump.get().asFile, "-d", dex); standardOutput = dump }
            }
        }
        check(dump.size() > 0) { "Q1: no classes.dex found in ${apk.get().asFile.name}" }
        // R8 renames classes; its mapping file turns them back into real names for the report and the allow-list.
        val realName = mapping.get().asFile.readLines()
            .filter { !it.startsWith(" ") && !it.startsWith("#") && " -> " in it }
            .associate { it.removeSuffix(":").split(" -> ").let { (real, short) -> short to real } }
        val allowed = allowList.get().asFile.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        val offenders = sortedSetOf<String>()
        var cls = ""
        dump.toString().lineSequence().forEach { line ->
            if (line.trimStart().startsWith("Class descriptor")) {
                cls = line.substringAfter('\'').removeSuffix("'").removePrefix("L").removeSuffix(";").replace('/', '.')
            } else if (network.any { it in line }) {
                val name = realName[cls] ?: cls
                if (allowed.none { name == it || name.startsWith("$it$") }) offenders += name
            }
        }
        if (offenders.isNotEmpty()) throw GradleException(
            "Q1: only the update check may go online. These classes use the network and aren't in " +
                "${allowList.get().asFile.name}:\n  " + offenders.joinToString("\n  "),
        )
    }
}

val buildTools = android.buildToolsVersion
val exe = if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""
tasks.register<NetworkScan>("networkScan") {
    group = "verification"
    dependsOn("assembleRelease")
    apk = releaseApk
    mapping = layout.buildDirectory.file("outputs/mapping/release/mapping.txt")
    allowList = layout.projectDirectory.file("network-allowlist.txt")
    dexdump = androidComponents.sdkComponents.sdkDirectory.map { it.file("build-tools/$buildTools/dexdump$exe") }
}

// Q3: the APK stays under 10 MB.
tasks.register("apkSizeCheck") {
    group = "verification"
    dependsOn("assembleRelease")
    val apk = releaseApk
    doLast {
        val size = apk.get().asFile.length()
        check(size < 10_000_000) { "Q3: the release APK is $size bytes, over 10 MB" }
        println("Release APK: ${"%.2f".format(size / 1_000_000.0)} MB")
    }
}

// Android's packaging silently drops some file names (a leading _ or .), which the PC tests can't see.
tasks.register("senderFilesCheck") {
    group = "verification"
    dependsOn("assembleRelease")
    val apk = releaseApk
    doLast {
        ZipFile(apk.get().asFile).use { zip ->
            val names = zip.getInputStream(zip.getEntry("senders/index.txt")).reader().readLines().filter { it.isNotBlank() }
            val missing = names.filter { zip.getEntry("senders/$it") == null }
            check(names.isNotEmpty() && missing.isEmpty()) { "R6: rule files missing from the release APK: $missing" }
        }
    }
}
