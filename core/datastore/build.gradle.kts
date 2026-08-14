import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

val localSecrets = Properties().apply {
    val file = rootProject.file("secrets.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun secret(name: String): String =
    localSecrets.getProperty(name, "")
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("$", "\\$")
        .replace("\n", "\\n")
        .replace("\r", "")

android {
    namespace = "com.mytv.core.datastore"
    compileSdk = 34

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "DEFAULT_OPENLIST_URL", "\"${secret("MYTV_OPENLIST_URL")}\"")
        buildConfigField("String", "DEFAULT_OPENLIST_ROOT", "\"${secret("MYTV_OPENLIST_ROOT")}\"")
        buildConfigField("String", "DEFAULT_OPENLIST_USERNAME", "\"${secret("MYTV_OPENLIST_USERNAME")}\"")
        buildConfigField("String", "DEFAULT_OPENLIST_PASSWORD", "\"${secret("MYTV_OPENLIST_PASSWORD")}\"")
        buildConfigField("String", "DEFAULT_TMDB_API_KEY", "\"${secret("MYTV_TMDB_API_KEY")}\"")
        buildConfigField("String", "DEFAULT_MATCHER_URL", "\"${secret("MYTV_MATCHER_URL")}\"")
        buildConfigField("String", "DEFAULT_DANMAKU_URL", "\"${secret("MYTV_DANMAKU_URL")}\"")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

configurations.all {
    exclude(group = "com.intellij", module = "annotations")
}

dependencies {
    implementation(project(":core:model"))

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
