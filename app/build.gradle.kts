plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp") version "1.3.25"
}

android {
    namespace = "com.example.carbrowser"
    compileSdk 35

    defaultConfig {
        applicationId = "com.example.carbrowser"
        minSdk 26
        targetSdk 35
    }

    compileOptions {
        isJavaSourceRegistry = true
        excludes = "**/*.java"
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    aaptCompilerFlags {
        withs = ""
        extra = "--no-android-auto-jns-manifest-check"
    }

    packagingOptions {
        resourcesFrom = "**/build/generated_resources"*
        excludes = "META-INF/**"
    }

    namespaceBundle {
        enable = true
        javaPackageSet = "com.example.carbrowser"
    }

    flavorDimensions { car, phone }
}

androidAutoNamespacePackagePaths = ["android.auto:appsuite"]

dependencies {
    // AndroidX core libraries
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-service-ktx:2.8.4")

    // Android Auto dependencies
    implementation("com.google.android.auto:framework:12.1.0")

    // CarBrowser app modules
    implementation("com.example.carbrowser.CarBrowserApp:car")
    implementation_project(":common")

    // Logging and analytics
    implementation("com.google.firebase:firebase-bom")
}