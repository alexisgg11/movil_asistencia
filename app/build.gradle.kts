import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val apiVariable = "ASISTENCIA_API_URL"

fun apiUrlIn(file: String) = providers.fileContents(rootProject.layout.projectDirectory.file(file)).asText
    .map { contents ->
        contents.removePrefix("\uFEFF").lineSequence()
            .map { it.trim().removePrefix("export ").trimStart() }
            .firstOrNull { it.substringBefore('=').trim() == apiVariable }
            ?.substringAfter('=', "")
            ?.trim()
            ?.removeSurrounding("\"")
            ?.removeSurrounding("'")
            .orEmpty()
    }
    .filter { it.isNotBlank() }

val apiUrl = providers.gradleProperty(apiVariable)
    .orElse(providers.environmentVariable(apiVariable))
    .orElse(apiUrlIn(".env"))
    .orElse(apiUrlIn("config/android-public.env"))
    .orNull?.trim()?.trimEnd('/')
    ?: error("Define ASISTENCIA_API_URL en el entorno o en un archivo de configuración de Android.")
val emulatorTest = providers.gradleProperty("ASISTENCIA_EMULATOR_TEST").orElse("false").get().toBoolean()
val apiUri = runCatching { URI(apiUrl) }.getOrNull()
require(apiUri != null && apiUri.scheme in listOf("http", "https") && apiUri.host != null &&
    apiUri.rawUserInfo == null && apiUri.rawFragment == null && apiUri.rawQuery == null) {
    "ASISTENCIA_API_URL debe ser una URL HTTP o HTTPS sin credenciales, consulta ni fragmento."
}

android {
    namespace = "com.example.movil_final"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.movil_final"
        minSdk = 24
        targetSdk = 36
        versionCode = 7
        versionName = "1.3.2"
        buildConfigField("String", "API_BASE_URL", "\"$apiUrl\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            if (emulatorTest) applicationIdSuffix = ".prueba"
        }
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.android.desugar)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
