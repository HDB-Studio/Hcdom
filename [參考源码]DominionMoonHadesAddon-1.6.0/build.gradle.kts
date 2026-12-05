plugins {
    java
}

group = "cn.moonhades"
version = "1.6.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.2.build.116-stable")
    // Maven Central's DominionAPI 4.9.4 artifact predates the API bundled in
    // Dominion-4.9.4-release-full.jar. Compile against the exact official JAR
    // used by the target test server; compileOnly keeps it out of this addon.
    compileOnly(files("Dominion-4.9.4-release-full.jar"))
    testImplementation("io.papermc.paper:paper-api:26.2.build.116-stable")
    testImplementation(files("Dominion-4.9.4-release-full.jar"))
    testImplementation("org.mockito:mockito-core:5.20.0")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    inputs.property("version", project.version)
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveFileName.set("[领地附属]DominionMoonHadesAddon-${project.version}.jar")
}

tasks.register<JavaExec>("regressionTest") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("cn.moonhades.dominionaddon.ReleaseRegressionTest")
    doFirst {
        val mockito = configurations.testRuntimeClasspath.get().single {
            it.name == "mockito-core-5.20.0.jar"
        }
        jvmArgs("-javaagent:${mockito.absolutePath}")
    }
}

tasks.check { dependsOn("regressionTest") }
