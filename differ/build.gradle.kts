plugins {
    id("hireme.spring-boot-service")
}

description = "Compares each poll with the last one and emits new and closed job events."

dependencies {
    implementation(project(":common-schemas"))
}
