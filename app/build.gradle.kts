plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.android); alias(libs.plugins.kotlin.compose) }
android {
    namespace = "com.astra.local.a12"
    compileSdk = 35
    defaultConfig { applicationId = "com.astra.local.a12"; minSdk = 26; targetSdk = 34; versionCode = 13; versionName = "2.0.0-alpha11" }
    buildFeatures { compose = true; aidl = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildTypes { release { isMinifyEnabled = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
}
dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom)); implementation(libs.compose.ui); implementation(libs.compose.foundation); implementation(libs.compose.material3)
    implementation(libs.activity.compose); implementation(libs.lifecycle.viewmodel); implementation(libs.lifecycle.runtime.compose)
    implementation(libs.shizuku.api); implementation(libs.shizuku.provider); implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.json.jvm)
}
// Fail the build if a dependency introduces either prohibited network permission.
androidComponents.onVariants { variant ->
    val cap = variant.name.replaceFirstChar { it.uppercaseChar() }
    val offlineCheck = tasks.register("check${cap}OfflineManifest") {
        val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
        inputs.file(manifest)
        doLast {
            val text = manifest.get().asFile.readText()
            check(!text.contains("android.permission.INTERNET") && !text.contains("android.permission.ACCESS_NETWORK_STATE")) { "Network permission found in merged manifest" }
        }
    }
    tasks.matching { it.name == "assemble$cap" }.configureEach { dependsOn(offlineCheck) }
}
