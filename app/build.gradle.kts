plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
/** O nome que aparece no celular e o repositório de onde vêm as atualizações. Mudam só aqui. */
val nomeDoApp = "Golden Live Island"
val repositorio = "KhauanG/golden-live-island"

/** A chave oficial fica fora do repositório. Sem ela, a versão final sai assinada com a chave de testes. */
val senha = file("senha-da-chave.txt").takeIf { it.exists() && file("release.keystore").exists() }?.readText()?.trim()
android {
    namespace = "com.khauan.ilha"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.khauan.ilha"
        minSdk = 31
        targetSdk = 36
        versionCode = 12
        versionName = "2.2"
        resValue("string", "app_nome", nomeDoApp)
        buildConfigField("String", "NOME", "\"$nomeDoApp\""); buildConfigField("String", "REPO", "\"$repositorio\"")
    }
    signingConfigs { if (senha != null) create("release") {
        storeFile = file("release.keystore"); storePassword = senha; keyAlias = "ilha"; keyPassword = senha
    } }
    buildTypes { release {
        isMinifyEnabled = true; isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        signingConfig = signingConfigs.getByName(if (senha != null) "release" else "debug")
    } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isReturnDefaultValues = true; unitTests.all { it.systemProperty("user.language", "pt"); it.systemProperty("user.country", "BR") } }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
