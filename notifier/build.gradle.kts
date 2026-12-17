plugins {
    id("hireme.spring-boot-service")
}

description = "Delivers job alerts to users, exactly once."

dependencies {
    implementation(project(":common-schemas"))
}
