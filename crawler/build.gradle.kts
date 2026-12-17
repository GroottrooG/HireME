plugins {
    id("hireme.spring-boot-service")
}

description = "Polls company job boards and publishes board.polled events."

dependencies {
    implementation(project(":common-schemas"))
}
