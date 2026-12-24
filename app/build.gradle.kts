plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.meuapp.escurototal"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.meuapp.escurototal"
        minSdk = 30
        targetSdk = 33
        versionCode = 1
        versionName = "1.0"
    }

    // Chave fixa, para cada versão nova instalar por cima da anterior.
    val chave = rootProject.file("chave.keystore")
    signingConfigs {
        create("fixa") {
            storeFile = chave
            storePassword = System.getenv("CHAVE_SENHA") ?: "android"
            keyAlias = "escurototal"
            keyPassword = System.getenv("CHAVE_SENHA") ?: "android"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixa")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
}
