plugins {
    id("worday.android.library")
}

android {
    namespace = "com.wordayapp.worday.domain"

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }
}

dependencies {
    // Unit test — JUnit5 + MockK + Coroutines Test
    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.junit5.jupiter)
    testRuntimeOnly(libs.junit5.platform.launcher)
    testImplementation(libs.mockk)
    testImplementation(libs.coroutines.test)
}
