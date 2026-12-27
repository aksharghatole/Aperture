import java.net.URL as JvmURL
import java.security.MessageDigest as JvmMessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val includePlaces365Model = providers.gradleProperty("includePlaces365Model")
    .map(String::toBoolean).getOrElse(false)
val includeSubjectDetectorModel = providers.gradleProperty("includeSubjectDetectorModel")
    .map(String::toBoolean).getOrElse(false)
val subjectDetectorModel = providers.gradleProperty("subjectDetectorModel")
    .orElse("int8")
    .get()
    .lowercase()
require(subjectDetectorModel in setOf("int8", "float16")) {
    "subjectDetectorModel must be either 'int8' or 'float16'."
}
require(includeSubjectDetectorModel || subjectDetectorModel == "int8") {
    "Selecting the float16 subject detector requires -PincludeSubjectDetectorModel=true."
}

android {
    namespace = "com.aperture.photo"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.aperture.photo"
        minSdk = 29
        targetSdk = 35
        versionCode = 33
        versionName = "0.3.30"
        buildConfigField("boolean", "PLACES365_ENABLED", includePlaces365Model.toString())
        buildConfigField("boolean", "SUBJECT_DETECTOR_ENABLED", includeSubjectDetectorModel.toString())
        buildConfigField("String", "SUBJECT_DETECTOR_MODEL", "\"$subjectDetectorModel\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release builds use a persistent signing key supplied by the release environment.
    // Keep local builds usable without placing signing credentials in the repository.
    val releaseStoreFile = System.getenv("APERTURE_RELEASE_STORE_FILE")
    val releaseStorePassword = System.getenv("APERTURE_RELEASE_STORE_PASSWORD")
    val releaseKeyAlias = System.getenv("APERTURE_RELEASE_KEY_ALIAS")
    val releaseKeyPassword = System.getenv("APERTURE_RELEASE_KEY_PASSWORD")
    val hasReleaseSigning = listOf(
        releaseStoreFile,
        releaseStorePassword,
        releaseKeyAlias,
        releaseKeyPassword,
    ).all { !it.isNullOrBlank() }

    signingConfigs {
        create("apertureRelease") {
            if (hasReleaseSigning) {
                storeFile = file(requireNotNull(releaseStoreFile))
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    androidResources { noCompress += "tflite" }
    if (includeSubjectDetectorModel) {
        // Keep the MediaPipe native runtime and adapter out of normal APKs until the feature is opted in.
        sourceSets.getByName("main").java.srcDir("src/subjectDetector/java")
        sourceSets.getByName("androidTest").java.srcDir("src/subjectDetectorAndroidTest/java")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildTypes {
        getByName("release") {
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("apertureRelease")
            } else {
                null
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.camera:camera-camera2:1.5.3")
    implementation("androidx.camera:camera-extensions:1.5.3")
    implementation("androidx.camera:camera-lifecycle:1.5.3")
    implementation("androidx.camera:camera-view:1.5.3")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // Stable Java Interpreter API avoids raising the app Kotlin compiler requirement.
    implementation("org.tensorflow:tensorflow-lite:2.17.0")
    if (includeSubjectDetectorModel) {
        // Pin the pre-LiteRT-v2 Tasks runtime to stay compatible with the repo's Kotlin 2.0 toolchain.
        implementation("com.google.mediapipe:tasks-vision:0.10.35")
        // Override vulnerable transitive versions from the pinned Tasks 0.10.35 POM.
        implementation("com.google.guava:guava:33.8.0-android")
        implementation("com.google.protobuf:protobuf-javalite:4.27.5")
    }
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    testImplementation("junit:junit:4.13.2")
}

val downloadPlaces365Model by tasks.registering {
    val modelFile = layout.projectDirectory.file("src/main/assets/places_fp16.tflite")
    outputs.file(modelFile)
    onlyIf { includePlaces365Model }
    doLast {
        val destination = modelFile.asFile
        if (!destination.exists() || destination.length() != 22_775_088L) {
            destination.parentFile.mkdirs()
            val source = JvmURL(
                "https://huggingface.co/litert-community/Places365-ResNet18-LiteRT/resolve/84c7567db15cf832bbeae925a0e53ddc3df9008a/places_fp16.tflite"
            )
            source.openStream().use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        }
        val digest = JvmMessageDigest.getInstance("SHA-256")
            .digest(destination.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(digest == "8eb6c7ee5ec21be435d6d11f24bd68e13199bb457ff4c01fb07bde213f289d39") {
            "Places365 model checksum mismatch; refusing to package an unverified model."
        }
    }
}


val downloadSubjectDetectorModel by tasks.registering {
    val modelFile = layout.projectDirectory.file("src/main/assets/efficientdet_lite0_int8.tflite")
    outputs.file(modelFile)
    onlyIf { includeSubjectDetectorModel }
    doLast {
        val destination = modelFile.asFile
        if (!destination.exists() || destination.length() != 4_602_795L) {
            destination.parentFile.mkdirs()
            val source = JvmURL(
                "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/latest/efficientdet_lite0.tflite"
            )
            source.openStream().use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        }
        val digest = JvmMessageDigest.getInstance("SHA-256")
            .digest(destination.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(digest == "0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb") {
            "EfficientDet-Lite0 INT8 model checksum mismatch; refusing to package an unverified model."
        }
    }
}


val downloadSubjectDetectorFloat16Model by tasks.registering {
    val modelFile = layout.projectDirectory.file("src/main/assets/efficientdet_lite0_float16.tflite")
    outputs.file(modelFile)
    onlyIf { includeSubjectDetectorModel }
    doLast {
        val destination = modelFile.asFile
        if (!destination.exists() || destination.length() != 7_254_339L) {
            destination.parentFile.mkdirs()
            val source = JvmURL(
                "https://huggingface.co/litert-community/MediaPipe-ObjectDetector-EfficientDet-Lite0/resolve/main/efficientdet_lite0_float16.tflite"
            )
            source.openStream().use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        }
        val digest = JvmMessageDigest.getInstance("SHA-256")
            .digest(destination.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(digest == "4b59100025bea1235a84c1038879a6cccc9f6c49f5e41144e91e74d99e780993") {
            "EfficientDet-Lite0 float16 model checksum mismatch; refusing to package an unverified model."
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(
        downloadPlaces365Model,
        downloadSubjectDetectorModel,
        downloadSubjectDetectorFloat16Model
    )
}
