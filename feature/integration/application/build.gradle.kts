plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.test.balloon)

    `java-test-fixtures`
}

group = "network.marsys.smarthome.hub.feature.integration.application"
version = libs.versions.smarthome.hub.get()

kotlin {
    jvmToolchain(libs.versions.jvm.toolchain.get().toInt())
}

dependencies {
    implementation(projects.feature.entity.application)
    implementation(projects.feature.entity.domain)
    implementation(projects.feature.integration.domain)

    implementation(libs.bundles.kotlin.logging)

    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.core)

    implementation(libs.kotlin.coroutines)

    implementation(libs.smarthome.domain)

    testImplementation(libs.kotlin.expect.core)
    testImplementation(libs.test.balloon.core)
    testImplementation(libs.turbine)

    testFixturesImplementation(projects.feature.entity.domain)
    testFixturesImplementation(libs.kotlin.coroutines)
    testFixturesImplementation(libs.smarthome.domain)
}
