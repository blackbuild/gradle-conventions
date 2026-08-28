package com.blackbuild.gradle.conventions.tracer;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public abstract class ConventionTracerTask extends DefaultTask {

    @OutputFile
    public abstract RegularFileProperty getMarkerFile();

    @TaskAction
    void writeMarker() throws IOException {
        Path marker = getMarkerFile().get().getAsFile().toPath();
        Files.createDirectories(marker.getParent());
        Files.writeString(marker, "gradle-conventions tracer\n", StandardCharsets.UTF_8);
    }
}
