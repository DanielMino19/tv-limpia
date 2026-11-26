plugins { id("tvlimpia.jvm") }

dependencies {
    api(project(":core:model"))
    api(project(":core:ops"))
    api(project(":core:spec"))
    api(project(":core:probe"))
    api(project(":core:planner"))
    api(project(":adb:wire"))
    testImplementation(libs.kotlinx.coroutines.test)
}
