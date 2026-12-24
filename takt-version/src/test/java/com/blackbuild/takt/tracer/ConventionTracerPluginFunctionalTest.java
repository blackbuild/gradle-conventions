// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.tracer;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConventionTracerPluginFunctionalTest {

    @TempDir
    Path projectDirectory;

    @Test
    void appliesByIdAndProducesAnIncrementalConfigurationCacheSafeMarker() throws IOException {
        Files.writeString(projectDirectory.resolve("settings.gradle"), "rootProject.name = 'fixture'\n");
        Files.writeString(
            projectDirectory.resolve("build.gradle"),
            "plugins { id 'com.blackbuild.takt.tracer' }\n"
        );

        BuildResult firstRun = runner().build();

        assertEquals(TaskOutcome.SUCCESS, firstRun.task(":verifyConventionTracer").getOutcome());
        Path marker = projectDirectory.resolve("build/conventions-tracer/marker.txt");
        assertEquals("takt tracer\n", Files.readString(marker));

        BuildResult secondRun = runner().build();

        assertEquals(TaskOutcome.UP_TO_DATE, secondRun.task(":verifyConventionTracer").getOutcome());
        assertTrue(secondRun.getOutput().contains("Reusing configuration cache."));
    }

    private GradleRunner runner() {
        return GradleRunner.create()
            .withProjectDir(projectDirectory.toFile())
            .withPluginClasspath()
            .withArguments("verifyConventionTracer", "--configuration-cache", "--offline");
    }
}
