import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Clave de firma de la versión release: ruta y contraseñas en keystore.properties
// (raíz del proyecto, fuera de git). Si no existe, la release sale sin firmar.
val propiedadesFirma = Properties().apply {
    val archivo = rootProject.file("keystore.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}
val hayFirmaRelease = !propiedadesFirma.isEmpty

android {
    namespace = "com.espirolateros.app"
    // Las librerías de Compose actuales exigen compilar contra la API 37.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.espirolateros.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (hayFirmaRelease) {
            create("release") {
                storeFile = file(propiedadesFirma.getProperty("storeFile"))
                storePassword = propiedadesFirma.getProperty("storePassword")
                keyAlias = propiedadesFirma.getProperty("keyAlias")
                keyPassword = propiedadesFirma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Otra app distinta en el móvil: debug y release conviven sin
            // chocar por la firma. El nombre «Espirolateros Debug» está en
            // src/debug/res/values/strings.xml.
            applicationIdSuffix = ".debug"
        }
        release {
            // R8: quita y optimiza código y recursos sin usar; la app arranca
            // más rápido y pesa menos.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hayFirmaRelease) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.core:core-ktx:1.19.1")
    // Pantalla de carga: la misma en Android 8-11 que la del sistema en 12+.
    implementation("androidx.core:core-splashscreen:1.2.0")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    // Supabase (misma base de datos y cuentas que la versión web).
    implementation(platform("io.github.jan-tennert.supabase:bom:3.9.0"))
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:auth-kt")
    // Misma versión que el ktor-client-core que trae Supabase.
    implementation("io.ktor:ktor-client-okhttp:3.6.1")

    testImplementation("junit:junit:4.13.2")
}
