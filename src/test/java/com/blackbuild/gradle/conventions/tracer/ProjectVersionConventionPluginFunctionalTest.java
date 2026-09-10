package com.blackbuild.gradle.conventions.tracer;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectVersionConventionPluginFunctionalTest {

    @TempDir
    Path projectDirectory;

    @Test
    void assignsInitialDevelopmentVersionToRootAndSubproject() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Initial fixture");
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "0.1.0-dev.1+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    @Test
    void assignsNextMinorDevelopmentVersionAfterFinalTagOnMain() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Tagged fixture");
        git("tag", "v1.2.3");
        Files.writeString(projectDirectory.resolve("first-change.txt"), "first\n");
        git("add", "first-change.txt");
        git("commit", "--message", "First development commit");
        Files.writeString(projectDirectory.resolve("second-change.txt"), "second\n");
        git("add", "second-change.txt");
        git("commit", "--message", "Second development commit");
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "1.3.0-dev.2+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    private void writeMultiProjectFixture() throws IOException {
        Files.writeString(
            projectDirectory.resolve("settings.gradle"),
            "rootProject.name = 'fixture'\ninclude 'child'\n"
        );
        Files.createDirectory(projectDirectory.resolve("child"));
        Files.writeString(
            projectDirectory.resolve("build.gradle"),
            """
                plugins {
                    id 'com.blackbuild.gradle-conventions.test.project-version'
                }

                tasks.register('printProjectVersions') {
                    doLast {
                        println "root=${project.version}"
                        println "child=${project(':child').version}"
                    }
                }
                """
        );
    }

    private BuildResult runVersionTask() {
        return GradleRunner.create()
            .withProjectDir(projectDirectory.toFile())
            .withPluginClasspath()
            .withArguments("printProjectVersions", "--quiet")
            .build();
    }

    private String reportedVersion(BuildResult result, String project) {
        String prefix = project + "=";
        return result.getOutput().lines()
            .filter(line -> line.startsWith(prefix))
            .map(line -> line.substring(prefix.length()))
            .findFirst()
            .orElseThrow(() -> new AssertionError("Missing version output for " + project));
    }

    private String git(String... arguments) throws IOException, InterruptedException {
        String[] command = new String[arguments.length + 1];
        command[0] = "git";
        System.arraycopy(arguments, 0, command, 1, arguments.length);

        Process process = new ProcessBuilder(command)
            .directory(projectDirectory.toFile())
            .redirectErrorStream(true)
            .start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IllegalStateException("git command failed (" + exitCode + "): " + output);
        }
        return output;
    }
}
