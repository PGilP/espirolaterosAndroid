plugins {
    id("com.android.application") version "9.5.1" apply false
    // AGP 9 ya trae Kotlin integrado (sin plugin kotlin.android). Los plugins
    // de compilador de Kotlin van en la misma versión que el Kotlin de AGP.
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
}
