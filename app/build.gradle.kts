plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
  namespace = "dev.cheetah"; compileSdk = 35
  defaultConfig { applicationId = "dev.cheetah"; minSdk = 33; targetSdk = 35; versionCode = 2; versionName = "0.2-dev" }
  buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  buildFeatures { compose = true }
}
dependencies {
  implementation("androidx.compose.material:material-icons-extended")
  implementation(platform("androidx.compose:compose-bom:2025.05.00"))
  implementation("androidx.compose.material3:material3:1.4.0-alpha14")
  implementation("androidx.activity:activity-compose:1.10.1")
}
