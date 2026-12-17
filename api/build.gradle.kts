plugins {
    id("hireme.spring-boot-service")
}

description = "Public API for sign-up, subscriptions and the web app."

dependencies {
    implementation(project(":common-schemas"))
}
