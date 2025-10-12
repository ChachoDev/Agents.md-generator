import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.0.20"
    id("org.jetbrains.intellij") version "1.17.4"
    kotlin("plugin.serialization") version "1.9.0"
}

group = "com.tuempresa.agents"
version = "1.0.0"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks {
    compileKotlin {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }
    compileTestKotlin {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    buildSearchableOptions {
        enabled = false
    }

    buildPlugin {
        archiveBaseName.set("agents-generator")
        archiveVersion.set(version.toString())
    }

    patchPluginXml {
        sinceBuild.set("251.0")
    }
}

intellij {
    localPath.set("/Applications/Android Studio.app/Contents")
    type.set("AI")
}
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0") // Última versión estable
}
