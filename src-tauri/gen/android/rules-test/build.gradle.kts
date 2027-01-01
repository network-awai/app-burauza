// The app's Kotlin rules and their tests alone, without Tauri, Rust and the Android SDK, so that the repository's check can
// run them (.awai/ci.json). The same tests run in the app's own build: ./gradlew :app:testUniversalDebugUnitTest
buildscript {
    repositories { mavenCentral() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.2.10") }
}
apply(plugin = "org.jetbrains.kotlin.jvm")

repositories { mavenCentral() }
dependencies { "testImplementation"("junit:junit:4.13.2") }

val app = file("../app/src")
// A rule that needs Android does not compile here. Test it in the app's build, or keep Android out of it.
val needAndroid = listOf("**/MainActivity.kt", "**/PageView.kt", "**/PageMessage.kt", "**/AddressBar.kt", "**/AwaiShellPlugin.kt", "**/generated/**")
extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
    sourceSets.getByName("main").kotlin.apply { setSrcDirs(listOf(app.resolve("main/java/network/awai/burauza"))); exclude(needAndroid) }
    sourceSets.getByName("test").kotlin.setSrcDirs(listOf(app.resolve("test/java")))
}

tasks.named<Test>("test") {
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    addTestListener(object : TestListener {
        override fun beforeSuite(suite: TestDescriptor) {}
        override fun beforeTest(test: TestDescriptor) {}
        override fun afterTest(test: TestDescriptor, result: TestResult) {}
        override fun afterSuite(suite: TestDescriptor, result: TestResult) {
            if (suite.parent != null) return
            println("Kotlin tests: ${result.testCount}, failed: ${result.failedTestCount}")
            check(result.testCount > 0) { "no test ran" }
        }
    })
}

// What the check downloads before it runs the tests without network.
tasks.register("fetch") {
    val files = configurations.named("testRuntimeClasspath")
    dependsOn("testClasses")
    doLast { files.get().files }
}
