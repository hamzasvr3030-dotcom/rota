plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.rota.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.rota.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "3.2.1"
    }

    buildTypes {
        release {
            // Kişisel kullanım: diğer uygulamalar gibi hata ayıklama anahtarıyla imzalanır.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }

    buildFeatures { compose = true }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf("META-INF/*.md", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/*.kotlin_module")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.03.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("io.coil-kt.coil3:coil-compose:3.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

/** veri/okul.json tek kaynaktır: derlemede pakete kopyalanır, telefonda depodan tazelenir. */
val okulVeri = tasks.register<Copy>("okulVeri") { from(rootProject.file("veri/okul.json")); into(layout.projectDirectory.dir("src/main/assets")) }
tasks.named("preBuild") { dependsOn(okulVeri) }
