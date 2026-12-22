plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
// A stable signing identity is required for in-place updates that keep user data.
// Supply it through environment variables/CI secrets; never commit the keystore.
val arkKeystore=System.getenv("ARK_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
android {
 namespace = "org.dialectik.ark"
 compileSdk = 35
 defaultConfig { applicationId = "org.dialectik.ark"; minSdk = 26; targetSdk = 35; versionCode = 12; versionName = "0.4.1-phase1d" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
 buildFeatures { buildConfig = true }
 signingConfigs {
  if (arkKeystore != null) create("ark") {
   storeFile = file(arkKeystore)
   storePassword = System.getenv("ARK_KEYSTORE_PASSWORD")
   keyAlias = System.getenv("ARK_KEY_ALIAS")
   keyPassword = System.getenv("ARK_KEY_PASSWORD")
  }
 }
 buildTypes {
  getByName("debug") { if (arkKeystore != null) signingConfig = signingConfigs.getByName("ark") }
  getByName("release") { if (arkKeystore != null) signingConfig = signingConfigs.getByName("ark") }
 }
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
