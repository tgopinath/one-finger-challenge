import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

/** The Android app stays the single source of the game code. */
val sharedGames = tasks.register<Sync>("sharedGames") {
    from("../app/src/main/java") {
        include("com/gopinath/onefinger/core/engine/**", "com/gopinath/onefinger/games/**", "com/gopinath/onefinger/domain/Characters.kt")
    }
    // The web target is single-threaded and has no @Volatile.
    filter { it.replace("@Volatile ", "") }
    into(layout.buildDirectory.dir("shared-games"))
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "onefinger"
        browser { commonWebpackConfig { outputFileName = "onefinger.js" } }
        binaries.executable()
    }
    sourceSets {
        wasmJsMain {
            kotlin.srcDir(sharedGames)
            dependencies {
                implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
                implementation("org.jetbrains.compose.ui:ui:1.13.0")
                implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            }
        }
    }
}
