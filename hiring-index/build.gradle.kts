plugins {
    id("hireme.spring-boot-service")
}

description = "Kafka Streams app that computes the hiring index."

dependencies {
    implementation(project(":common-schemas"))
}
