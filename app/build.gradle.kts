plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.android); alias(libs.plugins.kotlin.compose) }
android {
    namespace = "com.astra.local.a12"
    compileSdk = 35
    defaultConfig { applicationId = "com.astra.local.a12"; minSdk = 26; targetSdk = 34; versionCode = 17; versionName = "2.0.0-alpha15" }
    buildFeatures { compose = true; aidl = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildTypes { release { isMinifyEnabled = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
}
dependencies {
    implementation(project(":core"))
    implementation(libs.zxing)
    implementation(platform(libs.compose.bom)); implementation(libs.compose.ui); implementation(libs.compose.foundation); implementation(libs.compose.material3)
    implementation(libs.activity.compose); implementation(libs.lifecycle.viewmodel); implementation(libs.lifecycle.runtime.compose)
    implementation(libs.shizuku.api); implementation(libs.shizuku.provider); implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.json.jvm)
}
// Only the new network features require Internet. Never permit cleartext, installs or sensor grants.
androidComponents.onVariants { variant ->
    val cap = variant.name.replaceFirstChar { it.uppercaseChar() }
    val securityCheck = tasks.register("check${cap}SecurityManifest") {
        val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
        inputs.file(manifest)
        doLast {
            val text = manifest.get().asFile.readText()
            check("android.permission.INTERNET" in text && "android:usesCleartextTraffic=\"false\"" in text)
            val denied = listOf("CAMERA","RECORD_AUDIO","REQUEST_INSTALL_PACKAGES","QUERY_ALL_PACKAGES",
                "ACCESS_FINE_LOCATION","ACCESS_COARSE_LOCATION","READ_SMS","SEND_SMS","READ_CONTACTS","ACCESS_NETWORK_STATE")
            check(denied.none { "android.permission.$it\"" in text }) { "Unexpected permission in manifest" }
        }
    }
    tasks.matching { it.name == "assemble$cap" }.configureEach { dependsOn(securityCheck) }
}
