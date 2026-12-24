// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.tracer;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@DisableCachingByDefault(because = "Writing the constant test marker is cheaper than loading it from the build cache")
public abstract class ConventionTracerTask extends DefaultTask {

    @OutputFile
    public abstract RegularFileProperty getMarkerFile();

    @TaskAction
    void writeMarker() throws IOException {
        Path marker = getMarkerFile().get().getAsFile().toPath();
        Files.createDirectories(marker.getParent());
        Files.writeString(marker, "takt tracer\n", StandardCharsets.UTF_8);
    }
}
