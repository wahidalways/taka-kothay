import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// Same Java 8 rule as :core (07 section 2).
tasks.named<KotlinCompile>("compileKotlin") {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
        freeCompilerArgs.add("-Xjdk-release=1.8")
    }
}
tasks.named<JavaCompile>("compileJava") { options.release = 8 }

// The app can't list a folder inside its own files, so the build writes senders/index.txt:
// a new sender stays one new file and no code (R6).
val senderIndex = tasks.register("senderIndex") {
    val folder = layout.projectDirectory.dir("src/main/resources/senders")
    val out = layout.buildDirectory.dir("generated/senderIndex")
    inputs.dir(folder)
    outputs.dir(out)
    doLast {
        val names = folder.asFile.list { _, n -> n.endsWith(".toml") }!!.sorted()
        out.get().file("senders/index.txt").asFile.apply { parentFile.mkdirs(); writeText(names.joinToString("\n")) }
    }
}
sourceSets.main { resources.srcDir(senderIndex) }

dependencies {
    implementation(project(":core"))
    implementation(libs.ktoml.core)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test { useJUnitPlatform() }
