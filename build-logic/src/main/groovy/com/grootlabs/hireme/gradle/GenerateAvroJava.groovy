package com.grootlabs.hireme.gradle

import javax.inject.Inject
import org.apache.avro.Schema
import org.apache.avro.compiler.specific.SpecificCompiler
import org.apache.avro.generic.GenericData.StringType
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** Generates a Java class for every Avro schema. Each .avsc file must be self-contained. */
@CacheableTask
abstract class GenerateAvroJava extends DefaultTask {

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getSchemas()

    @OutputDirectory
    abstract DirectoryProperty getOutputDir()

    @Inject
    abstract FileSystemOperations getFileSystem()

    @TaskAction
    void generate() {
        def output = outputDir.get().asFile
        // Start clean, so a deleted schema does not leave its old class behind.
        fileSystem.delete { it.delete(output) }
        schemas.files.each { file ->
            def compiler = new SpecificCompiler(new Schema.Parser().parse(file))
            compiler.stringType = StringType.String
            compiler.fieldVisibility = SpecificCompiler.FieldVisibility.PRIVATE
            compiler.outputCharacterEncoding = 'UTF-8'
            compiler.compileToDestination(null, output)
        }
    }
}
