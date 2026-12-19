package com.blackbuild.takt.ide;

import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.gradle.util.GradleVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrepareIdePluginFunctionalTest {

    private static final String PLUGIN_ID = "com.blackbuild.takt.ide";
    private static final String PLUGIN_REQUEST = "id '" + PLUGIN_ID + "' version '1.0'";

    @TempDir
    static Path testKitDirectory;

    @TempDir
    Path fixtureDirectory;

    private Path projectDirectory;

    @BeforeEach
    void createConsumerBuild() throws IOException {
        projectDirectory = Files.createDirectory(fixtureDirectory.resolve("consumer"));
        Files.createDirectory(projectDirectory.resolve("child"));
        write("settings.gradle", """
            pluginManagement { repositories { maven { url = uri('../plugin-repository') } } }
            rootProject.name = 'fixture'
            include 'child'
            """);
        stageStandalonePlugin();
    }

    @Test
    void standalonePluginRegistersAnActionlessRootTask() throws IOException {
        write("build.gradle", "plugins { " + PLUGIN_REQUEST + " }\n" + """
            assert tasks.names.contains('prepareIde')
            assert tasks.named('prepareIde').get().actions.empty
            assert !pluginManager.hasPlugin('com.blackbuild.takt.version')
            assert extensions.findByName('versionPolicy') == null
            assert !tasks.names.contains('printVersion')
            assert !tasks.names.contains('canRelease')
            assert version == 'unspecified'
            println "fixture-runtime=${gradle.gradleVersion}/Java-${Runtime.version().feature()}"
            """);
        write("child/build.gradle", """
            assert !tasks.names.contains('prepareIde')
            assert version == 'unspecified'
            """);

        Path gitCalls = fixtureDirectory.resolve("git-calls");
        var runner = runner(":prepareIde");
        if (Files.getFileStore(fixtureDirectory).supportsFileAttributeView("posix")) {
            verifyGitSentinel(runner, gitCalls);
        }
        var result = runner.build();

        assertNotNull(result.task(":prepareIde"), result.getOutput());
        String expectedGradle = System.getProperty("takt.ide.gradle8Home") == null
            ? GradleVersion.current().getVersion() : "8.14.4";
        String expectedRuntime = "fixture-runtime=" + expectedGradle + "/Java-" + Runtime.version().feature();
        assertTrue(result.getOutput().lines().anyMatch(expectedRuntime::equals), result.getOutput());
        assertFalse(Files.exists(gitCalls), () -> "Unexpected Git invocation: " + gitCalls);
    }

    @Test
    void executesOnlyTheAttachedProducerAndReusesConfigurationCache() throws IOException {
        write("build.gradle", "plugins { id 'base'; " + PLUGIN_REQUEST + " }\n" + """
            def attached = tasks.register('attachedProducer') {
                println 'realized attachedProducer'
                def marker = layout.buildDirectory.file('attached.txt').get().asFile
                outputs.file(marker)
                doLast { marker.text = 'attached' }
            }
            tasks.register('unattachedProducer') {
                throw new GradleException('unattachedProducer was realized')
            }
            tasks.named('prepareIde') {
                println 'realized prepareIde'
                dependsOn(attached)
            }
            """);
        Path marker = projectDirectory.resolve("build/attached.txt");

        var ordinary = runner("help", "build", "check").build();
        assertNull(ordinary.task(":prepareIde"));
        assertFalse(ordinary.getOutput().contains("realized prepareIde"), ordinary.getOutput());
        assertFalse(ordinary.getOutput().contains("realized attachedProducer"), ordinary.getOutput());
        assertFalse(Files.exists(marker));

        var runner = runner(":prepareIde", "--configuration-cache", "--configuration-cache-problems=fail");
        var first = runner.build();
        assertEquals(TaskOutcome.SUCCESS, first.task(":attachedProducer").getOutcome());
        assertNull(first.task(":unattachedProducer"));
        assertEquals("attached", Files.readString(marker));
        assertTrue(first.getOutput().contains("Configuration cache entry stored."), first.getOutput());

        var second = runner.build();
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":attachedProducer").getOutcome());
        assertTrue(second.getOutput().contains("Reusing configuration cache."), second.getOutput());
    }

    @Test
    void rejectsAnExistingLazyRegistrationWithoutRealizingIt() throws IOException {
        write("build.gradle", "plugins { " + PLUGIN_REQUEST + " apply false }\n" + """
            tasks.register('prepareIde') {
                throw new GradleException('existing prepareIde was realized')
            }
            pluginManager.apply('com.blackbuild.takt.ide')
            """);

        String output = runner("help").buildAndFail().getOutput();

        assertTrue(output.contains("Cannot apply " + PLUGIN_ID + " because :prepareIde is already registered"), output);
        assertTrue(output.contains("Remove or rename the existing task"), output);
        assertFalse(output.contains("existing prepareIde was realized"), output);
    }

    @Test
    void gradleRejectsALaterRegistrationWithTheSameName() throws IOException {
        write("build.gradle", "plugins { " + PLUGIN_REQUEST + " }\n"
            + "tasks.register('prepareIde')\n");

        String output = runner("help").buildAndFail().getOutput();

        assertTrue(output.contains("Cannot add task 'prepareIde' as a task with that name already exists"), output);
    }

    @Test
    void rejectsApplicationToAChildProject() throws IOException {
        write("child/build.gradle", "plugins { " + PLUGIN_REQUEST + " }\n");

        String output = runner(":child:help").buildAndFail().getOutput();

        assertTrue(output.contains("Apply " + PLUGIN_ID + " to the root project only. It was applied to :child."), output);
    }

    @Test
    void publishesTheStandaloneMarkerAndImplementationAtTheSuiteVersion() throws IOException {
        String suiteVersion = System.getProperty("takt.ide.suiteVersion");
        String implementation = Files.readString(Path.of(System.getProperty("takt.ide.implementationPom")));
        String marker = Files.readString(Path.of(System.getProperty("takt.ide.markerPom")));

        assertTrue(implementation.contains("<groupId>com.blackbuild.takt</groupId>"), implementation);
        assertTrue(implementation.contains("<artifactId>takt-ide</artifactId>"), implementation);
        assertTrue(implementation.contains("<version>" + suiteVersion + "</version>"), implementation);
        assertTrue(marker.contains("<groupId>com.blackbuild.takt.ide</groupId>"), marker);
        assertTrue(marker.contains("<artifactId>com.blackbuild.takt.ide.gradle.plugin</artifactId>"), marker);
        assertTrue(marker.contains("<version>" + suiteVersion + "</version>"), marker);
        assertTrue(marker.contains("<artifactId>takt-ide</artifactId>"), marker);
    }

    private void verifyGitSentinel(GradleRunner runner, Path gitCalls) throws IOException {
        var environment = new HashMap<>(System.getenv());
        environment.put("TAKT_IDE_GIT_CALLS", gitCalls.toString());

        Path control = Files.writeString(fixtureDirectory.resolve("git-control.gradle"), """
            gradle.settingsEvaluated { settings ->
                def git = settings.providers.exec {
                    commandLine 'git', '--version'
                    ignoreExitValue = true
                }
                assert git.result.get().exitValue == 73
            }
            """);
        List<String> originalArguments = List.copyOf(runner.getArguments());
        runner.withEnvironment(environment)
            .withTestKitDir(Files.createDirectory(fixtureDirectory.resolve("git-test-kit")).toFile())
            .withArguments("--offline", "--init-script", control.toString(), "help")
            .build();
        assertEquals("--version\n", Files.readString(gitCalls));
        Files.delete(gitCalls);
        runner.withArguments(originalArguments);
    }

    private GradleRunner runner(String... tasksAndOptions) {
        var arguments = new ArrayList<>(List.of("--offline"));
        arguments.addAll(List.of(tasksAndOptions));
        var runner = GradleRunner.create()
            .withProjectDir(projectDirectory.toFile())
            .withTestKitDir(testKitDirectory.toFile())
            .withArguments(arguments);
        String gradle8Home = System.getProperty("takt.ide.gradle8Home");
        return gradle8Home == null ? runner : runner.withGradleInstallation(Path.of(gradle8Home).toFile());
    }

    private void write(String path, String content) throws IOException {
        Files.writeString(projectDirectory.resolve(path), content);
    }

    private void stageStandalonePlugin() throws IOException {
        // Stage fixture-only metadata around the real JAR. The repository has no versioning artifacts.
        Path repository = fixtureDirectory.resolve("plugin-repository");
        Path implementation = Files.createDirectories(repository.resolve("com/blackbuild/takt/takt-ide/1.0"));
        Files.copy(Path.of(System.getProperty("takt.ide.jar")), implementation.resolve("takt-ide-1.0.jar"));
        Files.writeString(implementation.resolve("takt-ide-1.0.pom"), """
            <project>
              <modelVersion>4.0.0</modelVersion>
              <groupId>com.blackbuild.takt</groupId>
              <artifactId>takt-ide</artifactId>
              <version>1.0</version>
            </project>
            """);
        String marker = PLUGIN_ID + ".gradle.plugin";
        Path markerDirectory = Files.createDirectories(repository.resolve("com/blackbuild/takt/ide/" + marker + "/1.0"));
        Files.writeString(markerDirectory.resolve(marker + "-1.0.pom"), """
            <project>
              <modelVersion>4.0.0</modelVersion>
              <groupId>com.blackbuild.takt.ide</groupId>
              <artifactId>%s</artifactId>
              <version>1.0</version>
              <packaging>pom</packaging>
              <dependencies>
                <dependency>
                  <groupId>com.blackbuild.takt</groupId>
                  <artifactId>takt-ide</artifactId>
                  <version>1.0</version>
                </dependency>
              </dependencies>
            </project>
            """.formatted(marker));
    }
}
