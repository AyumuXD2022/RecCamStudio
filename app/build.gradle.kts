plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.free.camrecstudio"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.free.camrecstudio"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                // Optimiza TODO el código (sin packageScope): con un packageScope parcial,
                // R8 renombraba clases de Kotlin y la app se cerraba al abrir
                // (IllegalAccessError). Además así R8 quita los Log.v/d/i de RootEncoder,
                // que escribían la clave en Logcat (regla en src/main/keepRules/rules.keep).
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.rootencoder)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Seguridad: RootEncoder 2.8.2 trae Bouncy Castle 1.84, con fallos conocidos
    // (CVE-2026-8763, CVE-2026-13506). Esto solo sube su versión a la corregida
    // (ver libs.versions.toml); no añade dependencias nuevas. Quitar cuando
    // RootEncoder traiga una versión corregida por su cuenta.
    constraints {
        val reason = "CVE-2026-8763 y CVE-2026-13506 (corregidos desde Bouncy Castle 1.85)"
        implementation(libs.bouncycastle.bcprov) { because(reason) }
        implementation(libs.bouncycastle.bcpkix) { because(reason) }
        implementation(libs.bouncycastle.bctls) { because(reason) }
        implementation(libs.bouncycastle.bcutil) { because(reason) }
    }
}