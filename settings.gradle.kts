plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "hcdom"

include(
    "api",
    "core",
    "versions:v26_2"
)
