// A deployable Spring Boot service.
plugins {
    id("hireme.java-conventions")
    id("org.springframework.boot")
}

val libs = the<VersionCatalogsExtension>().named("libs")
fun lib(alias: String) = libs.findLibrary(alias).get()

dependencies {
    implementation(lib("spring-boot-starter"))
    testImplementation(lib("spring-boot-starter-test"))
}
