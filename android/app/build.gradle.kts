import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.reelwrapped.app"
    compileSdk = 36

    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties().apply {
        if (keystorePropertiesFile.exists()) {
            keystorePropertiesFile.inputStream().use { stream -> load(stream) }
        }
    }
    fun resolveSigningValue(envName: String, propName: String): String? {
        val envVal = System.getenv(envName)
        if (!envVal.isNullOrBlank()) return envVal
        val propVal = keystoreProps.getProperty(propName)
        return if (!propVal.isNullOrBlank()) propVal else null
    }

    defaultConfig {
        applicationId = "com.reelwrapped.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0-wrappiz"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val supabaseUrlProp = (project.findProperty("SUPABASE_URL") as? String)
            ?: System.getenv("SUPABASE_URL")
            ?: ""
        val supabaseAnonProp = (project.findProperty("SUPABASE_ANON_KEY") as? String)
            ?: System.getenv("SUPABASE_ANON_KEY")
            ?: ""
        buildConfigField("String", "SUPABASE_URL", "\"${supabaseUrlProp.replace("\"", "\\\"")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${supabaseAnonProp.replace("\"", "\\\"")}\"")
    }

    signingConfigs {
        create("release") {
            val ksPath = resolveSigningValue("KEYSTORE_PATH", "storeFile")
            if (!ksPath.isNullOrBlank()) {
                storeFile = file(ksPath)
                storePassword = resolveSigningValue("KEYSTORE_PASSWORD", "storePassword")
                keyAlias = resolveSigningValue("KEY_ALIAS", "keyAlias")
                keyPassword = resolveSigningValue("KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isJniDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            val ksPath = resolveSigningValue("KEYSTORE_PATH", "storeFile")
            if (!ksPath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.truth)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
