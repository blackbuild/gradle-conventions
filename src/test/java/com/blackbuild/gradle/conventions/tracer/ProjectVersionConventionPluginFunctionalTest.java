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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void assignsNextPatchDevelopmentVersionOnReleaseLine() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=release/1.2.x");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Release fixture");
        git("tag", "v1.2.3");
        Files.writeString(projectDirectory.resolve("first-maintenance-change.txt"), "first\n");
        git("add", "first-maintenance-change.txt");
        git("commit", "--message", "First maintenance commit");
        Files.writeString(projectDirectory.resolve("second-maintenance-change.txt"), "second\n");
        git("add", "second-maintenance-change.txt");
        git("commit", "--message", "Second maintenance commit");
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "1.2.4-dev.2+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    @Test
    void rejectsDetachedCheckoutDuringConfiguration() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Initial fixture");
        git("checkout", "--detach");

        BuildResult result = runVersionTaskAndFail();

        assertFalse(result.getOutput().contains("root="));
        assertFalse(result.getOutput().contains("child="));
        assertTrue(result.getOutput().contains("Cannot calculate project version from a detached HEAD."));
        assertTrue(result.getOutput().contains("Check out a named branch before running Gradle."));
    }

    @Test
    void rejectsShallowRepositoryDuringConfiguration() throws IOException, InterruptedException {
        Path tempDirectory = projectDirectory;
        projectDirectory = Files.createDirectory(tempDirectory.resolve("source"));
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Initial fixture");

        Path shallowCheckout = tempDirectory.resolve("shallow-checkout");
        git("clone", "--depth=1", projectDirectory.toUri().toString(), shallowCheckout.toString());
        projectDirectory = shallowCheckout;
        assertEquals("true\n", git("rev-parse", "--is-shallow-repository"));

        BuildResult result = runVersionTaskAndFail();

        assertFalse(result.getOutput().contains("root="));
        assertFalse(result.getOutput().contains("child="));
        assertTrue(
            result.getOutput().contains("Cannot calculate project version from a shallow Git repository."),
            result.getOutput()
        );
        assertTrue(result.getOutput().contains("Fetch complete history before running Gradle"), result.getOutput());
        assertTrue(result.getOutput().contains("fetch-depth: 0"), result.getOutput());
    }

    @Test
    void rejectsMissingGitRepositoryDuringConfiguration() throws IOException {
        writeMultiProjectFixture();

        BuildResult result = runVersionTaskAndFail();

        assertFalse(result.getOutput().contains("root="));
        assertFalse(result.getOutput().contains("child="));
        assertTrue(result.getOutput().contains("Cannot calculate project version because the project is not in a Git repository."));
        assertTrue(
            result.getOutput().contains("Initialize or check out a Git repository before running Gradle."),
            result.getOutput()
        );
    }

    @Test
    void rejectsUnbornHeadDuringConfiguration() throws IOException, InterruptedException {
        writeMultiProjectFixture();
        git("init", "--initial-branch=main");

        BuildResult result = runVersionTaskAndFail();

        assertFalse(result.getOutput().contains("root="));
        assertFalse(result.getOutput().contains("child="));
        assertTrue(
            result.getOutput().contains("Cannot calculate project version because HEAD is unborn; the Git repository has no commits."),
            result.getOutput()
        );
        assertTrue(result.getOutput().contains("Create the initial commit before running Gradle."), result.getOutput());
    }

    @Test
    void assignsNormalizedFeatureVersionInheritedFromMainFork() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Tagged fixture");
        git("tag", "v1.2.3");
        Files.writeString(projectDirectory.resolve("main-change.txt"), "main\n");
        git("add", "main-change.txt");
        git("commit", "--message", "Main development commit");
        git("switch", "--create", "___Feature/Improve__Docs___");
        Files.writeString(projectDirectory.resolve("first-feature-change.txt"), "first\n");
        git("add", "first-feature-change.txt");
        git("commit", "--message", "First feature commit");
        Files.writeString(projectDirectory.resolve("second-feature-change.txt"), "second\n");
        git("add", "second-feature-change.txt");
        git("commit", "--message", "Second feature commit");
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "1.3.0-dev.feature-improve-docs.2+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    @Test
    void ignoresMalformedNearerTagWhenInheritingMainLine() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Canonical release");
        git("tag", "v1.2.3");
        Files.writeString(projectDirectory.resolve("malformed-tag.txt"), "malformed\n");
        git("add", "malformed-tag.txt");
        git("commit", "--message", "Malformed tag target");
        git("tag", "v9.9.9suffix");
        Files.writeString(projectDirectory.resolve("main-fork.txt"), "fork\n");
        git("add", "main-fork.txt");
        git("commit", "--message", "Feature fork point");
        git("switch", "--create", "Feature/Tag-Filter");
        Files.writeString(projectDirectory.resolve("feature.txt"), "feature\n");
        git("add", "feature.txt");
        git("commit", "--message", "Feature commit");
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "1.3.0-dev.feature-tag-filter.1+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    @Test
    void assignsBugVersionInheritedFromReleaseLineFork() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Initial fixture");
        git("switch", "--create", "release/1.2.x");
        Files.writeString(projectDirectory.resolve("release.txt"), "released\n");
        git("add", "release.txt");
        git("commit", "--message", "Release 1.2.3");
        git("tag", "v1.2.3");
        Files.writeString(projectDirectory.resolve("maintenance.txt"), "maintenance\n");
        git("add", "maintenance.txt");
        git("commit", "--message", "Maintenance development commit");
        git("switch", "--create", "Bug/Fix--Thing");
        Files.writeString(projectDirectory.resolve("bug-fix.txt"), "fixed\n");
        git("add", "bug-fix.txt");
        git("commit", "--message", "Bug fix commit");
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "1.2.4-dev.bug-fix-thing.1+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    @Test
    void assignsReleaseLineFeatureVersionWhenMainIsUnrelated() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=release/1.2.x");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Release 1.2.3");
        git("tag", "v1.2.3");
        Files.writeString(projectDirectory.resolve("maintenance.txt"), "maintenance\n");
        git("add", "maintenance.txt");
        git("commit", "--message", "Maintenance development commit");
        git("switch", "--create", "Feature/Release-Fix");
        Files.writeString(projectDirectory.resolve("feature.txt"), "feature\n");
        git("add", "feature.txt");
        git("commit", "--message", "Feature commit");
        String tree = git("write-tree").trim();
        String unrelatedMain = git("commit-tree", tree, "-m", "Unrelated main").trim();
        git("branch", "main", unrelatedMain);
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "1.2.4-dev.feature-release-fix.1+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    @Test
    void selectsEligibleFirstParentForkFromAllMergeBases() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Common ancestor");
        String commonAncestor = git("rev-parse", "HEAD").trim();
        Files.writeString(projectDirectory.resolve("main.txt"), "main\n");
        git("add", "main.txt");
        git("commit", "--message", "Main side");
        String mainSide = git("rev-parse", "HEAD").trim();
        git("switch", "--create", "Feature/Criss__Cross", commonAncestor);
        Files.writeString(projectDirectory.resolve("feature-base.txt"), "feature\n");
        git("add", "feature-base.txt");
        git("commit", "--message", "Feature side");
        String featureSide = git("rev-parse", "HEAD").trim();
        git("tag", "v1.2.3");
        git("merge", "--no-ff", "--message", "Feature-side criss-cross merge", mainSide);
        git("switch", "main");
        git("merge", "--no-ff", "--message", "Main-side criss-cross merge", featureSide);
        git("tag", "v9.9.9");
        git("switch", "Feature/Criss__Cross");
        Files.writeString(projectDirectory.resolve("feature-head.txt"), "head\n");
        git("add", "feature-head.txt");
        git("commit", "--message", "Feature head");
        String head = git("rev-parse", "HEAD").trim();
        assertEquals("", git("status", "--porcelain"));

        BuildResult result = runVersionTask();

        String expectedVersion = "1.3.0-dev.feature-criss-cross.2+" + head;
        assertEquals(expectedVersion, reportedVersion(result, "root"));
        assertEquals(expectedVersion, reportedVersion(result, "child"));
    }

    @Test
    void rejectsBranchWithEmptyNormalizedIdentity() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Initial fixture");
        git("switch", "--create", "___");

        BuildResult result = runVersionTaskAndFail();

        assertFalse(result.getOutput().contains("root="));
        assertFalse(result.getOutput().contains("child="));
        assertTrue(result.getOutput().contains("Branch '___' has an empty normalized branch identity."));
    }

    @Test
    void rejectsFeatureBranchWithoutEligibleLocalLine() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=Feature/Isolated");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Isolated feature commit");

        BuildResult result = runVersionTaskAndFail();

        assertFalse(result.getOutput().contains("root="));
        assertFalse(result.getOutput().contains("child="));
        assertTrue(result.getOutput().contains(
            "Cannot resolve branch 'Feature/Isolated' to a local main or release line on its first-parent path."
        ));
    }

    @Test
    void rejectsEquallyNearLineForkPoints() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Shared line fork point");
        git("branch", "release/1.2.x");
        git("switch", "--create", "Feature/Ambiguous");
        Files.writeString(projectDirectory.resolve("feature.txt"), "feature\n");
        git("add", "feature.txt");
        git("commit", "--message", "Feature commit");

        BuildResult result = runVersionTaskAndFail();

        assertFalse(result.getOutput().contains("root="));
        assertFalse(result.getOutput().contains("child="));
        assertTrue(result.getOutput().contains(
            "Branch 'Feature/Ambiguous' has multiple equally near local main or release line fork points."
        ));
    }

    private void writeMultiProjectFixture() throws IOException {
        Files.writeString(
            projectDirectory.resolve("settings.gradle"),
            "rootProject.name = 'fixture'\ninclude 'child'\n"
        );
        Files.createDirectory(projectDirectory.resolve("child"));
        Files.writeString(projectDirectory.resolve("child/build.gradle"), "");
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

    private BuildResult runVersionTaskAndFail() {
        return GradleRunner.create()
            .withProjectDir(projectDirectory.toFile())
            .withPluginClasspath()
            .withArguments("printProjectVersions", "--quiet")
            .buildAndFail();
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
