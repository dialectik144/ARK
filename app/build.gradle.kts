plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "org.dialectik.ark"
 compileSdk = 35
 defaultConfig { applicationId = "org.dialectik.ark"; minSdk = 26; targetSdk = 35; versionCode = 8; versionName = "0.3.5-phase1d-archive-model-integration" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
 buildFeatures { buildConfig = true }
}
dependencies {
 testImplementation("junit:junit:4.13.2")
 implementation("androidx.appcompat:appcompat:1.7.0")
 implementation("org.tukaani:xz:1.13")
 implementation("com.github.luben:zstd-jni:1.5.7-4@aar")
 testImplementation("com.github.luben:zstd-jni:1.5.7-4")
 implementation("com.google.android.material:material:1.12.0")
 implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.1")
}
