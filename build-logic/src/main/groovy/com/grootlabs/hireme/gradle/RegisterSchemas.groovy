package com.grootlabs.hireme.gradle

import groovy.json.JsonOutput
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Sets each subject's compatibility mode, then registers its schema. Safe to run repeatedly. */
@DisableCachingByDefault(because = 'Talks to Schema Registry')
abstract class RegisterSchemas extends DefaultTask {

    @Input
    abstract Property<String> getRegistryUrl()

    @Input
    abstract Property<String> getCompatibility()

    /** Subject name to schema file name. */
    @Input
    abstract MapProperty<String, String> getSubjects()

    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getSchemaDir()

    private final HttpClient http = HttpClient.newHttpClient()

    @TaskAction
    void register() {
        for (entry in subjects.get().entrySet()) {
            def subject = entry.key
            def fileName = entry.value
            send('PUT', "/config/$subject", [compatibility: compatibility.get()])
            def schema = schemaDir.file(fileName).get().asFile.getText('UTF-8')
            def response = send('POST', "/subjects/$subject/versions", [schema: schema])
            logger.lifecycle("$subject: registered $fileName $response")
        }
    }

    private String send(String method, String path, Map body) {
        def request = HttpRequest.newBuilder(URI.create(registryUrl.get() + path))
                .header('Content-Type', 'application/vnd.schemaregistry.v1+json')
                .method(method, HttpRequest.BodyPublishers.ofString(JsonOutput.toJson(body)))
                .build()
        def response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) {
            throw new GradleException("$method $path failed with ${response.statusCode()}: ${response.body()}")
        }
        response.body()
    }
}
