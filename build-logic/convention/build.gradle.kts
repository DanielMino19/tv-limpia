plugins {
    `kotlin-dsl`
}

group = "ar.tvlimpia.buildlogic"

dependencies {
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.serialization.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("jvm") {
            id = "tvlimpia.jvm"
            implementationClass = "JvmConventionPlugin"
        }
        register("serialization") {
            id = "tvlimpia.serialization"
            implementationClass = "SerializationConventionPlugin"
        }
    }
}
