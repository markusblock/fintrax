import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    java
    id("org.openjfx.javafxplugin")
}

javafx {
    version = property("javafxVersion") as String
    modules = listOf("javafx.controls", "javafx.fxml", "javafx.graphics")
}

dependencies {
    implementation(project(":model"))
    implementation(project(":service"))
    implementation(project(":store"))
    implementation(project(":config"))
    implementation(project(":fintx"))
    implementation("org.springframework:spring-context:${property("springVersion")}")
    implementation("io.github.mkpaz:atlantafx-base:${property("atlantafxVersion")}")
    implementation("org.kordamp.ikonli:ikonli-javafx:${property("ikonliVersion")}")
    implementation("org.kordamp.ikonli:ikonli-feather-pack:${property("ikonliVersion")}")
    implementation("org.controlsfx:controlsfx:${property("controlsfxVersion")}")

    testImplementation(project(":testkit"))
    testImplementation("org.testfx:testfx-junit5:${property("testfxVersion")}")
    testImplementation("org.hamcrest:hamcrest:2.1")
}

tasks.register<JavaExec>("accountImportPrototype") {
    group = "application"
    description = "Runs the throwaway bank-account import UI prototype."
    dependsOn(tasks.named("classes"))
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("org.fintrax.ui.prototype.AccountImportPrototypeLauncher")
}

tasks.withType<Test> {
    jvmArgs(
        "--add-opens", "javafx.graphics/com.sun.javafx.application=ALL-UNNAMED",
        "--add-exports", "javafx.graphics/com.sun.javafx.application=ALL-UNNAMED"
    )

    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
        exceptionFormat = TestExceptionFormat.FULL
        showCauses = true
        showStackTraces = true
    }

    if (System.getProperty("os.name").startsWith("Mac", ignoreCase = true)) {
        val testDockIcon = rootProject.file("ui/src/test/resources/icons/fintrax-test-256.png")
        jvmArgs("-Xdock:icon=${testDockIcon.absolutePath}")
    }
}
