import java.io.File
import java.util.Properties
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application") version "8.11.1"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.21"
    id("com.google.devtools.ksp") version "2.2.21-2.0.4"
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.conzo.fieldcapture"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.conzo.fieldcapture"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["mwdat_application_id"] =
            localProperties.getProperty("mwdat_application_id", "0")
        manifestPlaceholders["mwdat_client_token"] =
            localProperties.getProperty("mwdat_client_token", "0")
        val extractionUrl = localProperties.getProperty("fieldcapture_backend_url", "")
        require(extractionUrl.isEmpty() || extractionUrl.matches(Regex("https://[a-zA-Z0-9.:/_-]+"))) {
            "fieldcapture_backend_url must be HTTPS."
        }
        buildConfigField("String", "EXTRACTION_URL", "\"$extractionUrl\"")
    }

    buildFeatures { buildConfig = true }
    buildTypes {
        debug {
            val url = localProperties.getProperty("fieldcapture_backend_url", "http://127.0.0.1:8000")
            buildConfigField("String", "EXTRACTION_URL", "\"$url\"")
        }
    }
    androidResources { noCompress += "zip" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

val speechModel = layout.projectDirectory.file("src/main/assets/vosk-model-small-en-us-0.15.zip").asFile
val comparisonModel = layout.projectDirectory.file("src/debug/assets/vosk-model-small-en-in-0.4.zip").asFile
val verifySpeechModel by tasks.registering {
    inputs.files(speechModel, comparisonModel)
    doLast {
        fun verify(archive: File, expected: String) {
            check(archive.isFile) { "Download ${archive.name} using the README setup commands." }
            val digest = MessageDigest.getInstance("SHA-256")
            archive.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    digest.update(buffer, 0, count)
                }
            }
            val checksum = digest.digest().joinToString("") { "%02x".format(it) }
            check(checksum == expected) {
                "The checksum for ${archive.name} differs from the pinned archive. Download it again."
            }
        }
        verify(speechModel, "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498")
        if (comparisonModel.isFile) {
            verify(comparisonModel, "20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7")
        }
    }
}
tasks.named("preBuild") { dependsOn(verifySpeechModel) }

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.work:work-runtime:2.11.2")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("com.alphacephei:vosk-android:0.3.75")
    implementation("com.google.mlkit:text-recognition:16.0.1")

    val dat = "1.0.1"
    implementation("com.meta.wearable:mwdat-core:$dat")
    implementation("com.meta.wearable:mwdat-camera:$dat")
    implementation("com.meta.wearable:mwdat-mockdevice:$dat")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
