// Shared setup for every module: Java 21, versions from the Spring Boot BOM, Lombok, JUnit 5 and formatting.
plugins {
    java
    id("com.diffplug.spotless")
}

val libs = the<VersionCatalogsExtension>().named("libs")
fun lib(alias: String) = libs.findLibrary(alias).get()

group = "com.grootlabs.hireme"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencies {
    val bom = platform(lib("spring-boot-dependencies"))
    implementation(bom)
    annotationProcessor(bom)
    testImplementation(bom)
    testAnnotationProcessor(bom)

    compileOnly(lib("lombok"))
    annotationProcessor(lib("lombok"))
    testCompileOnly(lib("lombok"))
    testAnnotationProcessor(lib("lombok"))

    testRuntimeOnly(lib("junit-platform-launcher"))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

spotless {
    lineEndings = com.diffplug.spotless.LineEnding.UNIX
    java {
        palantirJavaFormat(libs.findVersion("palantir-java-format").get().requiredVersion)
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}
