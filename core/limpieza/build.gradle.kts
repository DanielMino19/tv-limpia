plugins {
    id("tvlimpia.jvm")
    id("tvlimpia.serialization")
}

// La lógica de la app de TV: analizar, armar el plan, limpiar y restaurar. Kotlin puro, para
// probarla en la PC contra el adbd falso.
dependencies {
    api(project(":core:planner"))
    api(project(":core:probe"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(project(":testing:fixtures"))
    testImplementation(project(":testing:fake-adbd"))
    testImplementation(project(":adb:session"))
    testImplementation(libs.kotlinx.coroutines.test)
}
