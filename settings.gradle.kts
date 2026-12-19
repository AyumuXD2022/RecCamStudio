pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Repositorio de RootEncoder (librería de streaming RTMP, código abierto).
        // exclusiveContent: JitPack SOLO sirve RootEncoder, y RootEncoder SOLO se
        // descarga de JitPack. Así nadie puede colar otra librería por ahí.
        exclusiveContent {
            forRepository { maven { url = uri("https://jitpack.io") } }
            filter { includeGroup("com.github.pedroSG94.RootEncoder") }
        }
    }
}

rootProject.name = "CamRecStudio"
include(":app")
