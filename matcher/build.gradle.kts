plugins {
    id("hireme.spring-boot-service")
}

description = "Matches new jobs against user subscriptions."

dependencies {
    implementation(project(":common-schemas"))
}
