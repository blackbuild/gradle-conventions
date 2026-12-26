// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectVersionConventionPluginFunctionalTest {

    private static final String CREDENTIAL_NAME = "GITHUB_TOKEN";
    private static final String CREDENTIAL_VALUE = "version-fixture-credential-sentinel";

    private static final String FINAL_BUILD_ADAPTER = """

            if (providers.gradleProperty('finalCommit').present || providers.gradleProperty('finalLine').present
                || providers.gradleProperty('finalVersion').present) {
                def selectFinal = {
                    versionPolicy.buildFinal(providers.gradleProperty('finalCommit').orNull,
                        providers.gradleProperty('finalLine').orNull, providers.gradleProperty('finalVersion').orNull)
                }
                selectFinal()
                if (providers.gradleProperty('selectTwice').present) {
                    selectFinal()
                }
                def configuredVersions = "${version}/${project(':child').version}"
                tasks.register('buildFinal') {
                    doLast { println configuredVersions }
                }
            }
            """;

    @TempDir
    Path projectDirectory;

    @TempDir
    static Path auditTestKitDirectory;

    @TempDir
    Path toolsDirectory;

    private ServerSocket origin;
    private boolean gitAudited;
    private Map<String, String> ciEnvironment = Map.of();

    @Test
    void versionsADetachedGitHubPullRequestFromItsTestedPrimaryParent() throws Exception {
        initialize("main", """
            def expected = providers.gradleProperty('expectedCiVersion').get()
            assert version.toString() == expected
            assert project(':child').version.toString() == expected
            """);
        annotate("v1.2.3");
        String target = head();
        git("switch", "-c", "feature/fix");
        git("commit", "--allow-empty", "-m", "Build the feature");
        mergeIntoDetachedTarget(target, "feature/fix");
        String built = head();
        git("update-ref", "refs/remotes/upstream/main", target);
        git("branch", "-D", "main", "feature/fix");
        ciEnvironment = githubPullRequest("42", "main", "feature/fix", built);

        String expected = "1.3.0-dev.pr.42+" + built;
        assertVersion(expected, "-PexpectedCiVersion=" + expected);
    }

    @Test
    void usesTheTestedMaintenanceParentDespiteAnUpmergeAndANewerTargetCore() throws Exception {
        initialize("main");
        annotate("v1.2.3");
        git("switch", "-c", "release/1.2.x");
        git("commit", "--allow-empty", "-m", "Maintain the release");
        String testedTarget = head();
        git("switch", "main");
        git("commit", "--allow-empty", "-m", "Advance primary");
        git("merge", "--no-ff", "release/1.2.x", "-m", "Upmerge maintenance into primary");
        git("update-ref", "refs/remotes/upstream/main", head());
        git("switch", "release/1.2.x");
        git("commit", "--allow-empty", "-m", "Advance maintenance after the PR was tested");
        annotate("v1.2.4");
        git("update-ref", "refs/remotes/upstream/release/1.2.x", head());
        git("update-ref", "refs/remotes/mirror/release/1.2.x", head());

        git("switch", "-c", "fork-source", testedTarget);
        git("commit", "--allow-empty", "-m", "Build the fork contribution");
        mergeIntoDetachedTarget(testedTarget, "fork-source");
        String built = head();
        git("branch", "-D", "main", "release/1.2.x", "fork-source");
        git("update-ref", "refs/remotes/upstream/feature/control", built);
        ciEnvironment = githubPush("feature/control", built);
        assertVersionFailure("feature/control", "multiple equally near validated main or release line fork points");

        // The fork and the target repository can use the same short branch name.
        ciEnvironment = githubPullRequest("127", "release/1.2.x", "release/1.2.x", built);
        assertVersion("1.2.4-dev.pr.127+" + built, "-PreferenceBranch=release/1.2.x");
    }

    @ParameterizedTest
    @CsvSource(value = {
        "GITHUB_REF      |                    | positive decimal ID without leading zeros",
        "GITHUB_REF      | refs/pull/0/merge  | positive decimal ID without leading zeros",
        "GITHUB_REF      | refs/pull/042/merge | positive decimal ID without leading zeros",
        "GITHUB_REF      | refs/pull/+42/merge | positive decimal ID without leading zeros",
        "GITHUB_REF      | refs/pull/42/head  | positive decimal ID without leading zeros",
        "GITHUB_BASE_REF |                    | GITHUB_BASE_REF must name a literal branch",
        "GITHUB_BASE_REF | refs/heads/main    | GITHUB_BASE_REF must name a literal branch",
        "GITHUB_BASE_REF | codex/ci-context-1 | must be the primary branch or a maintenance branch",
        "GITHUB_HEAD_REF |                    | GITHUB_HEAD_REF must name a literal branch",
        "GITHUB_HEAD_REF | ../feature         | GITHUB_HEAD_REF must name a literal branch",
        "GITHUB_SHA      |                    | GITHUB_SHA must match the full checkout HEAD SHA"
    }, delimiter = '|')
    void rejectsMissingOrInvalidGitHubPullRequestFacts(String name, String value, String diagnosis) throws Exception {
        initialize("main");
        String target = head();
        git("switch", "-c", "feature/fix");
        git("commit", "--allow-empty", "-m", "Build the feature");
        mergeIntoDetachedTarget(target, "feature/fix");
        git("update-ref", "refs/remotes/upstream/main", target);
        git("update-ref", "refs/remotes/upstream/codex/ci-context-1", target);
        var environment = new HashMap<>(githubPullRequest("42", "main", "feature/fix", head()));
        if (value == null) {
            environment.remove(name);
        } else {
            environment.put(name, value);
        }
        ciEnvironment = environment;
        assertVersionFailure("GitHub build context", diagnosis);
    }

    @Test
    void requiresTheEventMergeShaAndExactlyTwoParentsForAPullRequest() throws Exception {
        initialize("main");
        String target = head();
        git("update-ref", "refs/remotes/upstream/main", target);
        git("switch", "-c", "feature/fix");
        git("commit", "--allow-empty", "-m", "Build the feature");
        String source = head();
        mergeIntoDetachedTarget(target, "feature/fix");
        ciEnvironment = githubPullRequest("42", "main", "feature/fix", head());

        git("switch", "--detach", source);
        assertVersionFailure("GitHub build context", "GITHUB_SHA must match the full checkout HEAD SHA");
        ciEnvironment = githubPullRequest("42", "main", "feature/fix", source);
        assertVersionFailure("GitHub build context", "must be a merge commit with exactly two parents");

        String thirdParent = git("commit-tree", "HEAD^{tree}", "-p", target, "-m", "Independent contribution").trim();
        String octopus = git("commit-tree", "HEAD^{tree}", "-p", target, "-p", source, "-p", thirdParent,
            "-m", "Merge three parents").trim();
        git("switch", "--detach", octopus);
        ciEnvironment = githubPullRequest("42", "main", "feature/fix", octopus);
        assertVersionFailure("GitHub build context", "must be a merge commit with exactly two parents");
    }

    @Test
    void requiresADirectUnambiguousTrackingLineForThePullRequestFirstParent() throws Exception {
        initialize("main");
        String older = head();
        git("commit", "--allow-empty", "-m", "Advance the target");
        String target = head();
        git("switch", "-c", "feature/fix");
        git("commit", "--allow-empty", "-m", "Build the feature");
        mergeIntoDetachedTarget(target, "feature/fix");
        String built = head();
        ciEnvironment = githubPullRequest("42", "main", "feature/fix", built);
        git("symbolic-ref", "refs/remotes/upstream/main", "refs/heads/main");
        git("update-ref", "refs/remotes/upstream/team/main", target);
        assertVersionFailure("GitHub build context", "no direct remote-tracking ref for branch 'main'");

        git("symbolic-ref", "--delete", "refs/remotes/upstream/main");
        git("update-ref", "refs/remotes/upstream/main", "HEAD^{tree}");
        assertVersionFailure("refs/remotes/upstream/main", "must point directly to a commit");
        git("update-ref", "refs/remotes/upstream/main", target);
        git("update-ref", "refs/remotes/mirror/main", older);
        assertVersionFailure("GitHub build context", "conflicting ref tips for branch 'main'");
        git("update-ref", "-d", "refs/remotes/mirror/main");
        assertVersionFailure("referenceBranch", "must match the GitHub pull_request target 'main'",
            "-PreferenceBranch=feature/fix");

        var runner = cachedVersionRunner("printVersion");
        String expected = "0.1.0-dev.pr.42+" + built;
        assertCachedOutput(runner, "Configuration cache entry stored.", expected);
        assertCachedOutput(runner, "Reusing configuration cache.", expected);
        git("branch", "-D", "main");
        String wrongTip = git("commit-tree", "HEAD^{tree}", "-p", older, "-p", target,
            "-m", "Target reachable only through a second parent").trim();
        git("update-ref", "refs/remotes/upstream/main", wrongTip);
        assertCacheRejected(runner, "merge's first parent is not on the first-parent history");
    }

    @Test
    void fencesBothReleaseQueriesOnAnOtherwiseReleaseReadyNamedCheckout() throws Exception {
        initialize("main", "versionPolicy.requireMainRc.set(false)\n" + FINAL_BUILD_ADAPTER);
        annotate("v1.2.3");
        git("update-ref", "refs/remotes/upstream/main", head());
        git("switch", "-c", "feature/fix");
        git("commit", "--allow-empty", "-m", "Build the feature");
        git("switch", "-c", "release/1.2.x", "main");
        git("merge", "--no-ff", "feature/fix", "-m", "Create the pull request merge");
        String built = head();
        var inputs = finalInputs(built, "release/1.2.x", "1.2.4");

        ciEnvironment = githubPush("release/1.2.x", built);
        assertVersion("1.2.4-rc.1");
        assertProposal("1.2.4");
        var before = sourceSnapshot();
        assertEquals("1.2.4/1.2.4", versionRunner("buildFinal", inputs).build().getOutput().trim());
        assertSourceSnapshot(before);

        ciEnvironment = githubPullRequest("42", "main", "feature/fix", built);
        String expected = "1.3.0-dev.pr.42+" + built;
        assertVersion(expected);
        assertFinalBuildFailure("Pull request builds are development-only", inputs);
        var runner = cachedVersionRunner("canRelease");
        assertCachedPullRequestReleaseFailure(runner, "Configuration cache entry stored.");
        assertCachedPullRequestReleaseFailure(runner, "Reusing configuration cache.");

        var changed = new HashMap<>(runner.getEnvironment());
        changed.put("GITHUB_REF", "refs/pull/43/merge");
        assertCachedPullRequestReleaseFailure(runner.withEnvironment(changed), "Configuration cache entry stored.");
    }

    @Test
    void preservesThePullRequestIdentityWithAnExactTagAndDirtiness() throws Exception {
        initialize("main", FINAL_BUILD_ADAPTER);
        annotate("v1.2.3");
        git("branch", "release/1.2.x");
        git("update-ref", "refs/remotes/upstream/main", head());
        git("switch", "-c", "feature/fix");
        git("commit", "--allow-empty", "-m", "Build the feature");
        git("switch", "release/1.2.x");
        git("merge", "--no-ff", "feature/fix", "-m", "Create the pull request merge");
        String built = head();
        annotate("v1.2.4");
        ciEnvironment = githubPush("release/1.2.x", built);
        assertVersion("1.2.4");

        var pullRequest = githubPullRequest("42", "main", "feature/fix", built);
        ciEnvironment = pullRequest;
        assertVersion("1.3.0-dev.pr.42+" + built);
        assertPreflightFailure("Pull request builds are development-only");
        assertFinalBuildFailure("Pull request builds are development-only", finalInputs(built, "release/1.2.x", "1.2.4"));
        Files.writeString(projectDirectory.resolve("notes.txt"), "untracked change");
        assertVersion("1.3.0-dev.pr.42.uncommitted+" + built);

        git("tag", "stage/1.2.4/candidate");
        assertVersionFailure("stage/1.2.4/candidate", "annotated");
        git("tag", "-d", "stage/1.2.4/candidate", "v1.2.4");
        annotate("v1.2.2");
        assertVersionFailure("v1.2.2", "moves the active core backward");
        git("tag", "-d", "v1.2.2");
        annotate("v2.0.0");
        ciEnvironment = githubPush("release/1.2.x", built);
        assertVersionFailure("v2.0.0", "does not match release line 'release/1.2.x'");
        ciEnvironment = pullRequest;
        assertVersionFailure("v2.0.0", "does not match release line 'release/1.2.x'");
        git("tag", "-d", "v2.0.0");
        annotate("stage/1.2.5/bump");
        assertVersion("1.3.0-dev.pr.42.uncommitted+" + built);
    }

    private void assertCachedPullRequestReleaseFailure(GradleRunner runner, String cacheMessage) throws IOException {
        String output = taskFailureOutput(runner);
        assertTrue(output.contains("Pull request builds are development-only"), output);
        assertTrue(output.contains(cacheMessage), output);
    }

    private void mergeIntoDetachedTarget(String target, String sourceBranch) throws Exception {
        git("switch", "--detach", target);
        git("merge", "--no-ff", sourceBranch, "-m", "Create the pull request merge");
    }

    @Test
    void inheritsTheSameMaintenanceCoreOnNamedAndTrackingOnlyGitHubFeatureCheckouts() throws Exception {
        writeMultiProjectFixture();
        writeApplicationTimeConsumer();
        initializeRepository("main");
        annotate("v1.2.3");
        git("branch", "release/1.2.x");
        git("commit", "--allow-empty", "-m", "Advance primary");
        git("switch", "release/1.2.x");
        git("commit", "--allow-empty", "-m", "Advance maintenance");
        git("switch", "-c", "feature/fix");
        git("commit", "--allow-empty", "-m", "Build the feature");
        String built = head();
        String expected = "1.2.4-dev.feature-fix.1+" + built;
        assertApplicationTimeVersion(expected);

        git("update-ref", "refs/remotes/upstream/main", "main");
        git("update-ref", "refs/remotes/upstream/release/1.2.x", "release/1.2.x");
        git("update-ref", "refs/remotes/upstream/feature/fix", built);
        ciEnvironment = githubPush("feature/fix", built);
        assertApplicationTimeVersion(expected);
        git("switch", "--detach");
        git("branch", "-D", "main", "release/1.2.x", "feature/fix");
        assertApplicationTimeVersion(expected);
        assertPreflightFailure("development-only");
    }

    @ParameterizedTest
    @ValueSource(strings = {"integration/trunk", "release/1.2.x"})
    void agreesOnNamedAndTrackingOnlyGitHubLineVersions(String branch) throws Exception {
        initialize(branch, """
            def expected = providers.gradleProperty('expectedCiVersion').get()
            assert version.toString() == expected
            assert project(':child').version.toString() == expected
            """);
        annotate("v1.2.3");
        git("commit", "--allow-empty", "-m", "Advance the line");
        String built = head();
        String expected = branch.startsWith("release/") ? "1.2.4-rc.1" : "1.3.0-dev.1+" + built;
        ciEnvironment = githubPush(branch, built);
        git("update-ref", "refs/remotes/upstream/" + branch, built);
        git("update-ref", "refs/remotes/mirror/" + branch, built);
        git("symbolic-ref", "refs/remotes/alias/" + branch, "refs/remotes/upstream/" + branch);
        assertVersion(expected, "-Ptakt.version.ci=github", "-Ptakt.version.primaryBranch=integration/trunk",
            "-PexpectedCiVersion=" + expected);

        git("switch", "--detach");
        git("branch", "-D", branch);
        assertVersion(expected, "-Ptakt.version.primaryBranch=integration/trunk", "-PreferenceBranch=" + branch,
            "-PexpectedCiVersion=" + expected);
    }

    @Test
    void keepsGitOnlyCalculationWithoutASignatureOrWithCiOff() throws Exception {
        initialize("main");
        String built = head();
        git("switch", "--detach");
        ciEnvironment = Map.of("CI", "true", "GITHUB_REF", "refs/heads/another");
        assertVersion("0.1.0-dev.1+" + built, "-PreferenceBranch=main");
        assertVersionFailure("takt.version.ci", "off, auto, or github", "-Ptakt.version.ci=jenkins");
        assertVersionFailure("explicit github mode", "GITHUB_ACTIONS=true", "-Ptakt.version.ci=github");

        ciEnvironment = githubPush("another", "deadbeef");
        assertVersion("0.1.0-dev.1+" + built, "-PreferenceBranch=main", "-Ptakt.version.ci=off");
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");
        assertVersion("2.0.0-rc.0", "-Ptakt.version.ci=off");
        ciEnvironment = Map.of();
        assertVersion("2.0.0-rc.0");
    }

    @ParameterizedTest
    @CsvSource(value = {
        "GITHUB_EVENT_NAME |           | Other GitHub events are unsupported",
        "GITHUB_EVENT_NAME | pull_request_target | Other GitHub events are unsupported",
        "GITHUB_REF       |             | GITHUB_REF=refs/heads/<branch>",
        "GITHUB_REF       | refs/tags/v1.2.3 | GITHUB_REF=refs/heads/<branch>",
        "GITHUB_REF       | refs/heads/../main | GITHUB_REF must name a literal branch",
        "GITHUB_REF_NAME  |             | GITHUB_REF_NAME must match",
        "GITHUB_REF_NAME  | feature/another | GITHUB_REF_NAME must match",
        "GITHUB_SHA       |             | GITHUB_SHA must match the full checkout HEAD SHA",
        "GITHUB_SHA       | deadbeef    | GITHUB_SHA must match the full checkout HEAD SHA"
    }, delimiter = '|')
    void rejectsMissingOrContradictoryGitHubEventFacts(String name, String value, String diagnosis) throws Exception {
        initialize("main");
        var environment = new HashMap<>(githubPush("main", head()));
        if (value == null) {
            environment.remove(name);
        } else {
            environment.put(name, value);
        }
        ciEnvironment = environment;
        assertVersionFailure("GitHub build context", diagnosis);
    }

    @Test
    void treatsPhysicalCheckoutAndReferenceBranchAsAssertions() throws Exception {
        initialize("main");
        String built = head();
        git("update-ref", "refs/remotes/upstream/feature/other", built);
        ciEnvironment = githubPush("feature/other", built);
        assertVersionFailure("feature/other", "conflicts with checked-out branch 'main'");

        ciEnvironment = githubPush("main", built);
        assertVersionFailure("referenceBranch", "must match the GitHub branch 'main'", "-PreferenceBranch=feature/other");
        git("switch", "--detach");
        ciEnvironment = githubPush("feature/other", built);
        assertVersionFailure("referenceBranch", "must match the GitHub branch 'feature/other'", "-PreferenceBranch=main");
    }

    @Test
    void requiresDirectMatchingTrackingEvidenceForADetachedGitHubBranch() throws Exception {
        initialize("main");
        String built = head();
        git("switch", "--detach");
        ciEnvironment = githubPush("main", built);
        git("update-ref", "refs/remotes/upstream/team/main", built);
        git("symbolic-ref", "refs/remotes/upstream/main", "refs/heads/main");
        assertVersionFailure("GitHub build context", "no direct remote-tracking ref for branch 'main'");

        git("symbolic-ref", "--delete", "refs/remotes/upstream/main");
        git("update-ref", "refs/remotes/upstream/main", "HEAD^{tree}");
        assertVersionFailure("refs/remotes/upstream/main", "must point directly to a commit");
        git("update-ref", "refs/remotes/upstream/main", built);
        assertVersion("0.1.0-dev.1+" + built);

        String advanced = git("commit-tree", "HEAD^{tree}", "-p", built, "-m", "Tracking branch advances").trim();
        git("update-ref", "refs/remotes/mirror/main", advanced);
        assertVersionFailure("GitHub build context", "conflicting ref tips for branch 'main'");
        git("update-ref", "refs/remotes/upstream/main", advanced);
        assertVersionFailure("GitHub build context", "conflicting ref tips for branch 'main'");
        git("branch", "-D", "main");
        assertVersion("0.1.0-dev.1+" + built);
    }

    @Test
    void rejectsAHeadReachableOnlyThroughATrackingLinesSecondParent() throws Exception {
        initialize("main");
        git("switch", "-c", "side");
        git("commit", "--allow-empty", "-m", "Side commit");
        String built = head();
        git("switch", "main");
        git("merge", "--no-ff", "side", "-m", "Merge side history into main");
        git("update-ref", "refs/remotes/upstream/main", head());
        git("switch", "--detach", built);
        ciEnvironment = githubPush("main", built);
        assertVersionFailure("first-parent history", "tracking ref for branch 'main'");
    }

    @Test
    void requiresAnUnambiguousGitHubFeatureForkAcrossTheResolvedLifecycleLines() throws Exception {
        initialize("main");
        git("update-ref", "refs/remotes/upstream/release/1.2.x", head());
        git("switch", "--detach");
        git("branch", "-D", "main");
        git("commit", "--allow-empty", "-m", "Build the feature");
        String built = head();
        git("update-ref", "refs/remotes/upstream/feature/fork", built);
        ciEnvironment = githubPush("feature/fork", built);
        assertVersionFailure("GitHub build context", "no direct lifecycle ref for primary branch 'main'");

        git("update-ref", "refs/remotes/upstream/main", "HEAD^");
        assertVersionFailure("feature/fork", "multiple equally near validated main or release line fork points");
    }

    @Test
    void appliesReleaseChecksToDetachedGitHubOrdinaryBuildsWhileFinalSelectionRequiresNamedCheckout() throws Exception {
        initialize("main", FINAL_BUILD_ADAPTER);
        String built = head();
        ciEnvironment = githubPush("main", built);
        git("update-ref", "refs/remotes/upstream/main", built);
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");
        var inputs = finalInputs(built, "main", "2.0.0");
        assertProposal("2.0.0");
        assertEquals("2.0.0/2.0.0", versionRunner("buildFinal", inputs).build().getOutput().trim());

        git("switch", "--detach");
        git("branch", "-D", "main");
        assertVersion("2.0.0-rc.0");
        assertProposal("2.0.0");
        assertFinalBuildFailure("Check out the named release line", inputs);
        assertPreflightFailure("Use final, milestone, or candidate", "-Pversion.stage=preview");
        assertPreflightFailure("Cannot propose a milestone release in the active candidate stage", "-Pversion.stage=milestone");
        assertPreflightFailure("Local tag 'v2.0.0-rc.0' already exists", "-Pversion.stage=candidate");

        Path untracked = projectDirectory.resolve("notes.txt");
        Files.writeString(untracked, "untracked change");
        assertVersion("2.0.0-dev.uncommitted+" + built);
        assertPreflightFailure("dirty Git worktree");
        Files.delete(untracked);
        git("tag", "-d", "v2.0.0-rc.0");
        assertPreflightFailure("requires annotated tag 'v2.0.0-rc.0'");
        git("update-ref", "-d", "refs/remotes/upstream/main");
        assertPreflightFailure("no direct remote-tracking ref for branch 'main'");
    }

    @Test
    void reusesGitHubConfigurationUntilSelectedEnvironmentOrGitEvidenceChanges() throws Exception {
        initialize("main");
        String first = head();
        git("update-ref", "refs/remotes/upstream/main", first);
        git("switch", "--detach");
        git("branch", "-D", "main");
        ciEnvironment = githubPush("main", first);
        GradleRunner runner = cachedVersionRunner("printVersion");
        String initial = "0.1.0-dev.1+" + first;
        assertCachedOutput(runner, "Configuration cache entry stored.", initial);
        assertCachedOutput(runner, "Reusing configuration cache.", initial);

        var environment = new HashMap<>(runner.getEnvironment());
        environment.put("CI_COMMIT_BRANCH", "unselected-provider-branch");
        assertCachedOutput(runner.withEnvironment(environment), "Reusing configuration cache.", initial);
        environment.remove("GITHUB_ACTIONS");
        assertCacheRejected(runner.withEnvironment(environment), "Cannot calculate project version from a detached HEAD");
        environment.put("GITHUB_ACTIONS", "true");
        environment.put("GITHUB_REF_NAME", "another");
        assertCacheRejected(runner.withEnvironment(environment), "GITHUB_REF_NAME must match");
        environment.put("GITHUB_REF_NAME", "main");
        runner.withEnvironment(environment);

        git("commit", "--allow-empty", "-m", "Advance detached HEAD");
        assertCacheRejected(runner, "GITHUB_SHA must match");
        String second = head();
        environment.put("GITHUB_SHA", second);
        git("update-ref", "refs/remotes/upstream/main", second);
        String next = "0.1.0-dev.2+" + second;
        assertCachedOutput(runner.withEnvironment(environment), "Configuration cache entry stored.", next);

        git("update-ref", "refs/remotes/upstream/main", first);
        assertCacheRejected(runner, "first-parent history of the tracking ref");
        String later = git("commit-tree", "HEAD^{tree}", "-p", second, "-m", "Tracking branch advances").trim();
        git("update-ref", "refs/remotes/upstream/main", later);
        assertCachedOutput(runner, "Configuration cache entry stored.", next);
        annotate("stage/2.0.0/candidate");
        assertCachedOutput(runner, "Configuration cache entry stored.", "2.0.0-rc.0");
        Files.writeString(projectDirectory.resolve("notes.txt"), "untracked change");
        assertCachedOutput(runner, "Configuration cache entry stored.", "2.0.0-dev.uncommitted+" + second);
    }

    private void assertCacheRejected(GradleRunner runner, String diagnostic) throws IOException {
        var before = sourceSnapshot();
        String output = runner.buildAndFail().getOutput();
        assertTrue(output.contains(diagnostic), output);
        assertFalse(output.contains("Reusing configuration cache."), output);
        assertSourceSnapshot(before);
    }

    @Test
    void resolvesTheVersionPluginThroughItsGeneratedMarker() throws Exception {
        String version = System.getProperty("takt.artifact.version");
        writeMultiProjectFixture();
        Path repository = projectDirectory.resolve(".gradle/plugin-fixture-repository");
        Files.createDirectories(repository);
        Path settings = projectDirectory.resolve("settings.gradle");
        Files.writeString(settings, """
            pluginManagement { repositories { maven { url = uri('.gradle/plugin-fixture-repository') } } }
            """ + Files.readString(settings));
        Path build = projectDirectory.resolve("build.gradle");
        Files.writeString(build, Files.readString(build).replace(
            "id 'com.blackbuild.takt.version'", "id 'com.blackbuild.takt.version' version '" + version + "'") + """

            assert !pluginManager.hasPlugin('com.blackbuild.takt.ide')
            assert !tasks.names.contains('prepareIde')
            assert !project(':child').tasks.names.contains('prepareIde')
            """);
        initializeRepository("main");
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");

        var runner = fixtureRunner()
            .withArguments("showProjectVersions", "printVersion", "--offline", "--quiet");
        String marker = "com.blackbuild.takt.version.gradle.plugin";
        String implementationPath = "com/blackbuild/takt/takt-version/" + version;
        stageArtifact(repository, implementationPath, "takt-version-" + version + ".pom", "pom");
        stageArtifact(repository, implementationPath, "takt-version-" + version + ".jar", "jar");
        String missingMarker = runner.buildAndFail().getOutput();
        assertTrue(missingMarker.contains("com.blackbuild.takt.version:" + marker + ":" + version), missingMarker);

        stageArtifact(repository, "com/blackbuild/takt/version/" + marker + "/" + version,
            marker + "-" + version + ".pom", "marker");
        assertEquals(List.of("root=2.0.0-rc.0", "child=2.0.0-rc.0", "2.0.0-rc.0"),
            runner.build().getOutput().lines().toList());
        try (var jar = new ZipFile(System.getProperty("takt.artifact.jar"))) {
            assertNotNull(jar.getEntry("META-INF/LICENSE"), "The distributed plugin JAR must include its license");
            assertEquals(List.of("META-INF/gradle-plugins/com.blackbuild.takt.version.properties"),
                jar.stream().map(entry -> entry.getName())
                    .filter(name -> name.startsWith("META-INF/gradle-plugins/") && name.endsWith(".properties"))
                    .toList());
            assertFalse(jar.stream().anyMatch(entry -> entry.getName().startsWith("com/blackbuild/takt/tracer/")),
                "The distributed plugin JAR must exclude the test tracer");
        }
    }

    private void stageArtifact(Path repository, String coordinatePath, String fileName, String artifact) throws IOException {
        Path directory = Files.createDirectories(repository.resolve(coordinatePath));
        Files.copy(Path.of(System.getProperty("takt.artifact." + artifact)), directory.resolve(fileName));
    }

    @Test
    void reusesOrdinaryVersionConfigurationUntilGitInputsChange() throws Exception {
        initialize("main");
        var runner = cachedVersionRunner("printVersion");
        String initial = "0.1.0-dev.1+" + head();
        assertCachedOutput(runner, "Configuration cache entry stored.", initial);
        assertCachedOutput(runner, "Reusing configuration cache.", initial);

        git("commit", "--allow-empty", "-m", "New HEAD");
        String sha = head();
        assertCachedOutput(runner, "Configuration cache entry stored.", "0.1.0-dev.2+" + sha);
        git("switch", "-c", "feature/cache");
        assertCachedOutput(runner, "Configuration cache entry stored.", "0.1.0-dev.feature-cache.0+" + sha);
        git("switch", "main");
        assertCachedOutput(runner, "Configuration cache entry stored.", "0.1.0-dev.2+" + sha);

        annotate("stage/2.0.0/candidate");
        assertCachedOutput(runner, "Configuration cache entry stored.", "2.0.0-rc.0");
        Path untracked = projectDirectory.resolve("notes.txt");
        Files.writeString(untracked, "untracked change");
        assertCachedOutput(runner, "Configuration cache entry stored.", "2.0.0-dev.uncommitted+" + sha);
        Files.delete(untracked);
        assertCachedOutput(runner, "Configuration cache entry stored.", "2.0.0-rc.0");
        assertCachedOutput(runner, "Reusing configuration cache.", "2.0.0-rc.0");
    }

    @ParameterizedTest
    @CsvSource({
        "build.gradle, version = '9.9.9', :",
        "child/build.gradle, version = '9.9.9', :child",
        "build.gradle, subprojects { version = '9.9.9' }, :child",
        "child/build.gradle, afterEvaluate { version = '9.9.9' }, :child"
    })
    void rejectsCompetingVersionsDuringConfiguration(String script, String assignment, String projectPath)
        throws Exception {
        writeMultiProjectFixture();
        Files.writeString(projectDirectory.resolve("settings.gradle"), "include 'other'\n", StandardOpenOption.APPEND);
        Files.createDirectory(projectDirectory.resolve("other"));
        Files.writeString(projectDirectory.resolve(script), "\n" + assignment + "\n", StandardOpenOption.APPEND);
        initializeRepository("main");
        annotate("stage/2.0.0/candidate");

        String output = cachedVersionRunner("help").buildAndFail().getOutput();
        assertTrue(output.contains("Takt version mismatch for project '" + projectPath
            + "'. Expected '2.0.0-rc.0' but found '9.9.9'."), output);
        assertTrue(output.contains("Remove or reconcile the competing version assignment"), output);
    }

    @Test
    void acceptsVersionsCorrectedBeforeValidationAndReusesConfiguration() throws Exception {
        writeMultiProjectFixture();
        Files.writeString(projectDirectory.resolve("build.gradle"), """
            plugins {
                id 'com.blackbuild.takt.version' apply false
            }
            version = '9.9.9'
            project(':child').version = '9.9.8'
            apply plugin: 'com.blackbuild.takt.version'
            assert version == '2.0.0-rc.0'
            assert project(':child').version == '2.0.0-rc.0'

            project(':child').version = '9.9.7'
            project(':child').afterEvaluate { child ->
                child.version = '2.0.0-rc.0'
            }
            tasks.register('showConfiguredVersions') {
                def configuredVersions = "${project.version}/${project(':child').version}"
                doLast { println configuredVersions }
            }
            """);
        initializeRepository("main");
        annotate("stage/2.0.0/candidate");

        var runner = cachedVersionRunner("printVersion", "showConfiguredVersions");
        for (String message : List.of("Configuration cache entry stored.", "Reusing configuration cache.")) {
            String output = runner.build().getOutput();
            assertTrue(output.contains(message), output);
            assertTrue(output.lines().anyMatch("2.0.0-rc.0"::equals), output);
            assertTrue(output.lines().anyMatch("2.0.0-rc.0/2.0.0-rc.0"::equals), output);
        }
    }

    @Test
    void directsSubprojectApplicationToTheRootProject() throws Exception {
        writeMultiProjectFixture();
        Files.writeString(projectDirectory.resolve("build.gradle"), "");
        Files.writeString(projectDirectory.resolve("child/build.gradle"), """
            plugins {
                id 'com.blackbuild.takt.version'
            }
            """);
        initializeRepository("main");

        String output = fixtureRunner().withPluginClasspath()
            .withArguments("help", "--offline", "--quiet").buildAndFail().getOutput();
        assertTrue(output.contains("Apply 'com.blackbuild.takt.version' to the root project only. "
            + "It was applied to ':child'."), output);
    }

    @ParameterizedTest
    @CsvSource(value = {
        "com.netflix.nebula.release | true | : | ('com.netflix.nebula.release', alias 'nebula.release')",
        "com.netflix.nebula.release | false | : | ('com.netflix.nebula.release', alias 'nebula.release')",
        "nebula.release | true | : | ('nebula.release')",
        "nebula.release | false | : | ('nebula.release')",
        "com.netflix.nebula.release-base | false | : | ('com.netflix.nebula.release-base')",
        "com.netflix.nebula.release | false | :child | ('com.netflix.nebula.release', alias 'nebula.release')"
    }, delimiter = '|')
    void rejectsNebulaReleaseEvenWhenVersionsAgree(
        String nebulaId, boolean nebulaFirst, String projectPath, String expectedNebulaIds
    ) throws Exception {
        writeMultiProjectFixture();
        // Model the published IDs and an equal version without resolving or running Nebula release logic.
        Path scripts = Files.createDirectories(projectDirectory.resolve("buildSrc/src/main/groovy"));
        Files.writeString(projectDirectory.resolve("buildSrc/build.gradle"), "plugins { id 'groovy-gradle-plugin' }\n");
        Files.writeString(scripts.resolve(nebulaId + ".gradle"), "allprojects { version = '2.0.0-rc.0' }\n");

        String applyTakt = "apply plugin: 'com.blackbuild.takt.version'\n";
        String applyNebula = "apply plugin: '" + nebulaId + "'\n";
        String consumeVersion = "println \"consumed-version=${project.version}\"\n";
        String rootPlugins = "plugins { id 'com.blackbuild.takt.version' apply false }\n";
        if (projectPath.equals(":child")) {
            rootPlugins += applyTakt;
            Files.writeString(projectDirectory.resolve("child/build.gradle"), applyNebula + consumeVersion);
        } else {
            rootPlugins += nebulaFirst ? applyNebula + applyTakt : applyTakt + applyNebula;
            rootPlugins += consumeVersion;
        }
        Files.writeString(projectDirectory.resolve("build.gradle"), rootPlugins);
        initializeRepository("main");
        annotate("stage/2.0.0/candidate");

        String output = fixtureRunner().withPluginClasspath()
            .withArguments("help", "--offline", "--quiet").buildAndFail().getOutput();
        assertTrue(output.contains("'com.blackbuild.takt.version' cannot be used with Nebula Release "
            + expectedNebulaIds + " applied to project '" + projectPath + "'."), output);
        assertTrue(output.contains("Remove the Nebula Release plugin when adopting Takt"), output);
        assertFalse(output.contains("consumed-version="), output);
    }

    @Test
    void contributesOnlyLocalVersionCapabilitiesOnTheSupportedRuntime() throws Exception {
        writeMultiProjectFixture();
        Files.writeString(projectDirectory.resolve("build.gradle"), """
            plugins {
                id 'com.blackbuild.takt.version' apply false
            }

            def model = { p ->
                [
                    tasks: p.tasks.names.toList().sort(),
                    extensions: p.extensions.extensionsSchema.elements*.name.sort(),
                    plugins: p.plugins.collect { it.class.name }.sort(),
                    repositories: p.repositories*.name.sort(),
                    buildscriptRepositories: p.buildscript.repositories*.name.sort()
                ]
            }
            tasks.register('modelOnly')
            def child = project(':child')
            def baseline = providers.gradleProperty('fixtureBaseline').present
            def baselineFile = file('.gradle/version-fixture-model.json')
            if (!baseline) {
                apply plugin: 'com.blackbuild.takt.version'
            }
            gradle.projectsEvaluated {
                if (baseline) {
                    baselineFile.text = groovy.json.JsonOutput.toJson([root: model(project), child: model(child)])
                    return
                }
                def before = new groovy.json.JsonSlurper().parse(baselineFile)
                def rootBefore = before.root
                def rootAfter = model(project)
                assert model(child) == before.child
                assert rootAfter.tasks == (rootBefore.tasks + ['printVersion', 'canRelease']).sort()
                assert rootAfter.extensions == (rootBefore.extensions + ['versionPolicy']).sort()
                assert rootAfter.plugins.containsAll(rootBefore.plugins)
                assert rootAfter.plugins.size() == rootBefore.plugins.size() + 1
                assert rootAfter.repositories == rootBefore.repositories
                assert rootAfter.buildscriptRepositories == rootBefore.buildscriptRepositories
                assert configurations.empty && child.configurations.empty

                println "runtime=${gradle.gradleVersion}/${Runtime.version().feature()}"
                println "root=${version}"
                println "child=${child.version}"
            }
            """);
        initializeRepository("main");
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");
        var before = sourceSnapshot();
        versionRunner("modelOnly", "-PfixtureBaseline").build();
        String output = versionRunner("printVersion").build().getOutput();
        assertEquals(List.of("runtime=9.7.1/" + Runtime.version().feature(), "root=2.0.0-rc.0",
            "child=2.0.0-rc.0", "2.0.0-rc.0"), output.lines().toList());
        assertSourceSnapshot(before);
        assertNoCredentialSentinel(output);
        try (var paths = Files.walk(projectDirectory)) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                assertNoCredentialSentinel(Files.readString(file, StandardCharsets.ISO_8859_1));
            }
        }
    }

    @Test
    void marksTrackedAndUntrackedDevelopmentChangesAndRestoresTheCleanVersion() throws Exception {
        initialize("main");
        String sha = head();
        Path tracked = projectDirectory.resolve("child/build.gradle");
        Path untracked = projectDirectory.resolve("notes.txt");

        assertVersion("0.1.0-dev.1+" + sha);
        Files.writeString(tracked, "// tracked change");
        assertVersion("0.1.0-dev.1.uncommitted+" + sha);
        git("restore", "child/build.gradle");
        assertVersion("0.1.0-dev.1+" + sha);
        Files.writeString(untracked, "untracked change");
        assertVersion("0.1.0-dev.1.uncommitted+" + sha);
        Files.delete(untracked);
        assertVersion("0.1.0-dev.1+" + sha);
    }

    @Test
    void usesTheSelectedCoreForDirtyQualityAndDetachedTaggedBuilds() throws Exception {
        initialize("main");
        String dirty = "2.0.0-dev.uncommitted+" + head();
        Path untracked = projectDirectory.resolve("notes.txt");
        Files.writeString(untracked, "untracked change");
        annotate("stage/2.0.0/milestone");
        assertVersion(dirty);
        assertPreflightFailure("dirty Git worktree", "-Pversion.stage=milestone");
        annotate("stage/2.0.0/candidate");
        assertVersion(dirty);
        assertPreflightFailure("dirty Git worktree", "-Pversion.stage=candidate");

        for (String release : List.of("2.0.0-m.0", "2.0.0-rc.0", "2.0.0")) {
            annotate("v" + release);
            assertVersion(dirty);
            git("checkout", "--detach");
            assertVersion(dirty);
            Files.delete(untracked);
            assertVersion(release);
            git("switch", "main");
            Files.writeString(untracked, "untracked change");
        }
    }

    @Test
    void rejectsDirtyReleasePreflightAndFinalSelectionUntilRestored() throws Exception {
        initialize("main", FINAL_BUILD_ADAPTER);
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");
        var inputs = finalInputs(head(), "main", "2.0.0");
        assertProposal("2.0.0");
        assertVersion("2.0.0", inputs);

        Files.writeString(projectDirectory.resolve("child/build.gradle"), "// tracked change");
        assertPreflightFailure("dirty Git worktree");
        assertFinalBuildFailure("dirty Git worktree", inputs);
        git("restore", "child/build.gradle");

        Path untracked = projectDirectory.resolve("notes.txt");
        Files.writeString(untracked, "untracked change");
        assertPreflightFailure("dirty Git worktree");
        assertFinalBuildFailure("dirty Git worktree", inputs);
        Files.delete(untracked);

        assertProposal("2.0.0");
        assertVersion("2.0.0", inputs);
    }

    @Test
    void rejectsReleasePreflightWhenAnEarlierTaskDirtiesTheCheckout() throws Exception {
        initialize("main", """
            def notes = layout.projectDirectory.file('notes.txt').asFile
            def prepare = tasks.register('prepareFixture') {
                doLast { notes.text = 'made dirty by the fixture' }
            }
            tasks.named('canRelease') { dependsOn prepare }
            """);
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");

        var before = sourceSnapshot();
        var runner = cachedVersionRunner("canRelease");
        for (String cacheMessage : List.of("Configuration cache entry stored.", "Reusing configuration cache.")) {
            String output = runner.buildAndFail().getOutput();
            assertTrue(output.contains(cacheMessage), output);
            assertTrue(output.contains("dirty Git worktree"), output);
            assertFalse(output.lines().anyMatch("2.0.0"::equals), output);
            Files.delete(projectDirectory.resolve("notes.txt"));
            assertSourceSnapshot(before);
        }
    }

    @Test
    void selectsFinalDuringConfigurationAfterLocalPreflight() throws Exception {
        initialize("main", FINAL_BUILD_ADAPTER);
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");

        assertProposal("2.0.0");
        var before = sourceSnapshot();
        var inputs = finalInputs(head(), "main", "2.0.0");
        assertVersion("2.0.0", inputs);
        var cachedBuild = cachedVersionRunner("buildFinal", finalInputs(head(), "main", "2.0.0"));
        String first = cachedBuild.build().getOutput();
        assertTrue(first.lines().anyMatch("2.0.0/2.0.0"::equals), first);
        String reused = cachedBuild.build().getOutput();
        assertTrue(reused.contains("Reusing configuration cache."), reused);
        assertTrue(reused.lines().anyMatch("2.0.0/2.0.0"::equals), reused);
        assertSourceSnapshot(before);
        assertVersion("2.0.0-rc.0");

        Path untracked = projectDirectory.resolve("notes.txt");
        Files.writeString(untracked, "untracked change");
        var dirty = sourceSnapshot();
        String rejected = cachedBuild.buildAndFail().getOutput();
        assertTrue(rejected.contains("dirty Git worktree"), rejected);
        assertFalse(rejected.lines().anyMatch("2.0.0/2.0.0"::equals), rejected);
        assertSourceSnapshot(dirty);
        Files.delete(untracked);

        git("tag", "-d", "v2.0.0-rc.0");
        var afterTagRemoval = sourceSnapshot();
        String output = cachedBuild.buildAndFail().getOutput();
        assertTrue(output.contains("requires annotated tag 'v2.0.0-rc.0'"), output);
        assertFalse(output.lines().anyMatch("2.0.0/2.0.0"::equals), output);
        assertSourceSnapshot(afterTagRemoval);
    }

    @Test
    void rejectsInputsThatDisagreeWithTheCurrentFinalPreflight() throws Exception {
        initialize("main", FINAL_BUILD_ADAPTER);
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");
        String commit = head();

        assertFinalBuildFailure("full HEAD SHA", finalInputs(commit.substring(0, 12), "main", "2.0.0"));
        assertFinalBuildFailure("does not match checked-out branch", finalInputs(commit, "release/2.0.x", "2.0.0"));
        assertFinalBuildFailure("current canRelease final proposal '2.0.0'", finalInputs(commit, "main", "2.0.0-rc.0"));
        assertFinalBuildFailure("current canRelease final proposal '2.0.0'", "-PfinalCommit=" + commit, "-PfinalLine=main");
        assertFinalBuildFailure("requires canRelease final", finalInputs(commit, "main", "2.0.0", "-Pversion.stage=candidate"));

        assertFinalBuildFailure("The final version is already selected",
            finalInputs(commit, "main", "2.0.0", "-PselectTwice"));

        git("commit", "--allow-empty", "-m", "New candidate commit");
        assertFinalBuildFailure("full HEAD SHA", finalInputs(commit, "main", "2.0.0"));
    }

    @Test
    void distinguishesMaintenanceFinalSelectionFromDetachedRebuilds() throws Exception {
        initialize("main", """
            versionPolicy {
                if (providers.gradleProperty('requireFixtureMaintenanceRc').present) {
                    requireMaintenanceRc = true
                }
            }
            """ + FINAL_BUILD_ADAPTER);
        annotate("v2.0.0");
        git("switch", "-c", "release/2.0.x");
        git("commit", "--allow-empty", "-m", "First patch");
        var inputs = finalInputs(head(), "release/2.0.x", "2.0.1");

        assertVersion("2.0.1", inputs);
        var before = sourceSnapshot();
        assertEquals("2.0.1/2.0.1" + System.lineSeparator(), versionRunner("buildFinal", inputs).build().getOutput());
        assertSourceSnapshot(before);
        assertVersion("2.0.1-rc.1");
        var requireRc = finalInputs(head(), "release/2.0.x", "2.0.1", "-PrequireFixtureMaintenanceRc");
        assertFinalBuildFailure("requires annotated tag 'v2.0.1-rc.1'", requireRc);
        annotate("v2.0.1-rc.1");
        assertVersion("2.0.1", requireRc);

        git("checkout", "--detach");
        assertFinalBuildFailure("Check out the named release line",
            finalInputs(head(), "release/2.0.x", "2.0.1", "-PreferenceBranch=release/2.0.x"));
        git("switch", "release/2.0.x");
        annotate("v2.0.1");
        assertFinalBuildFailure("Local tag 'v2.0.1' already exists", inputs);
        git("checkout", "--detach");
        assertVersion("2.0.1");
    }

    private String[] finalInputs(String commit, String line, String version, String... options) {
        var properties = new ArrayList<>(List.of("-PfinalCommit=" + commit, "-PfinalLine=" + line,
            "-PfinalVersion=" + version));
        properties.addAll(List.of(options));
        return properties.toArray(String[]::new);
    }

    private void assertFinalBuildFailure(String diagnostic, String... properties) throws IOException {
        String output = taskFailureOutput("printVersion", properties);
        assertTrue(output.contains(diagnostic), output);
    }

    @Test
    void proposesFinalFromTheMainCandidateAtHead() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        assertProposal("2.0.0-rc.0", "-Pversion.stage=candidate");
        assertPreflightFailure("active candidate stage", "-Pversion.stage=milestone");
        annotate("v2.0.0-rc.0");

        assertProposal("2.0.0");
        assertVersion("2.0.0-rc.0");
    }

    @Test
    void proposesTheActiveQualityStageIndependentlyOfExactBuildTags() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/milestone");
        assertProposal("2.0.0-m.0", "-Pversion.stage=milestone");
        assertPreflightFailure("active milestone stage", "-Pversion.stage=candidate");

        annotate("v2.0.0-m.0");
        annotate("stage/2.0.0/candidate");
        assertProposal("2.0.0-rc.0", "-Pversion.stage=candidate");
        assertPreflightFailure("active candidate stage", "-Pversion.stage=milestone");
        assertVersion("2.0.0-m.0");

        git("commit", "--allow-empty", "-m", "Follow-up candidate work");
        assertProposal("2.0.0-rc.1", "-Pversion.stage=candidate");
    }

    @Test
    void validatesBranchContextForPreflightEvenWhenAnExactTagIdentifiesTheBuild() throws Exception {
        initialize("main");
        git("branch", "release/2.0.x");
        git("commit", "--allow-empty", "-m", "Start candidate on main");
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");

        assertPreflightFailure("conflicts with checked-out branch", "-PreferenceBranch=release/2.0.x");
        git("checkout", "--detach");
        assertPreflightFailure("Set referenceBranch");
        assertPreflightFailure("existing local branch", "-PreferenceBranch=absent");
        assertPreflightFailure("first-parent history", "-PreferenceBranch=release/2.0.x");
        assertProposal("2.0.0", "-PreferenceBranch=main");
        git("branch", "-f", "release/2.0.x", "HEAD");
        git("branch", "release/2.1.x", "HEAD");
        assertPreflightFailure("no matching cut anchor or final tag", "-PreferenceBranch=release/2.0.x");
        assertPreflightFailure("does not match release line", "-PreferenceBranch=release/2.1.x");
        assertVersion("2.0.0-rc.0");
        assertVersion("2.0.0-rc.0", "-PreferenceBranch=main");
    }

    @Test
    void requiresTheExactAnnotatedCandidateTagAtHeadForMainFinals() throws Exception {
        initialize("main");
        git("commit", "--allow-empty", "-m", "Start candidate");
        annotate("stage/2.0.0/candidate");
        assertPreflightFailure("requires annotated tag 'v2.0.0-rc.0' pointing to HEAD");

        git("tag", "v2.0.0-rc.0");
        assertPreflightFailure("Tag 'v2.0.0-rc.0' must be annotated");
        git("tag", "-d", "v2.0.0-rc.0");

        annotate("v2.0.0-rc.1");
        assertPreflightFailure("expected 'v2.0.0-rc.0'");
        git("tag", "-d", "v2.0.0-rc.1");

        git("tag", "-a", "v2.0.0-rc.0", "-m", "Expected name on earlier commit", "HEAD^");
        assertPreflightFailure("requires annotated tag 'v2.0.0-rc.0' pointing to HEAD");
        git("tag", "-d", "v2.0.0-rc.0");

        annotate("v2.1.0-rc.0");
        assertPreflightFailure("for a different core on the same commit");
    }

    @Test
    void rejectsUsedProposalIdentitiesAtHeadAndElsewhere() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-rc.0");
        assertPreflightFailure("Local tag 'v2.0.0-rc.0' already exists", "-Pversion.stage=candidate");

        git("switch", "-c", "side");
        git("commit", "--allow-empty", "-m", "Off-line version");
        annotate("v2.0.0");
        git("switch", "main");
        assertPreflightFailure("Local tag 'v2.0.0' already exists");
        git("tag", "-d", "v2.0.0");

        git("tag", "v2.0.0", "HEAD^{tree}");
        assertPreflightFailure("Local tag 'v2.0.0' already exists");
        git("tag", "-d", "v2.0.0");

        annotate("v2.0.0");
        assertPreflightFailure("Local tag 'v2.0.0' already exists");
        assertVersion("2.0.0");
    }

    @Test
    void allowsMainFinalInDevelopmentWhenItsRcRequirementIsDisabled() throws Exception {
        initialize("main", """
            tasks.named('canRelease').get()
            if (providers.gradleProperty('skipMainRc').present) {
                versionPolicy { requireMainRc = false }
            }
            """);
        annotate("stage/2.0.0/bump");
        git("commit", "--allow-empty", "-m", "Development work");

        assertPreflightFailure("requires the active candidate stage");
        assertProposal("2.0.0", "-PskipMainRc");
        assertVersion("2.0.0-dev.1+" + head());
    }

    @Test
    void allowsDirectMaintenanceFinalAndRespectsItsIndependentRcOverride() throws Exception {
        initialize("main", """
            if (providers.gradleProperty('requireFixtureMaintenanceRc').present) {
                versionPolicy { requireMainRc = false; requireMaintenanceRc = true }
            }
            """);
        annotate("v2.0.0");
        git("switch", "-c", "release/2.0.x");
        git("commit", "--allow-empty", "-m", "First patch");
        git("commit", "--allow-empty", "-m", "Second patch");

        assertProposal("2.0.1");
        assertVersion("2.0.1-rc.2");
        assertPreflightFailure("requires annotated tag 'v2.0.1-rc.2' pointing to HEAD",
            "-PrequireFixtureMaintenanceRc");
        annotate("v2.0.1-rc.2");
        assertProposal("2.0.1", "-PrequireFixtureMaintenanceRc");
    }

    @Test
    void preflightAtTheCutUsesTheNamedOrReferencedReleaseLine() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/cut");
        assertPreflightFailure("active dev stage", "-Pversion.stage=candidate");
        git("switch", "-c", "release/2.0.x");
        assertProposal("2.0.0-rc.0", "-Pversion.stage=candidate");

        git("checkout", "--detach");
        assertProposal("2.0.0", "-PreferenceBranch=release/2.0.x");
        assertPreflightFailure("active dev stage", "-PreferenceBranch=main", "-Pversion.stage=candidate");
    }

    @Test
    void rejectsAFinalThatWouldIntroduceACompetingCoreAtTheCut() throws Exception {
        initialize("main", "\nversionPolicy { requireMainRc = false }\n");
        annotate("stage/2.0.0/cut");

        assertPreflightFailure("Tag 'v2.1.0' conflicts with tag 'stage/2.0.0/cut' for a different core on the same commit");
        git("branch", "release/2.0.x");
        git("commit", "--allow-empty", "-m", "First main commit after cut");
        assertProposal("2.1.0");
        git("switch", "release/2.0.x");
        assertProposal("2.0.0");
    }

    @Test
    void rejectsDevelopmentOnlyBranchesAndUnknownStageRequests() throws Exception {
        initialize("main");
        assertPreflightFailure("Use final, milestone, or candidate", "-Pversion.stage=preview");
        git("switch", "-c", "feature/example");
        assertPreflightFailure("development-only");
        assertPreflightFailure("development-only", "-Pversion.stage=candidate");
    }

    private void assertPreflightFailure(String diagnostic, String... properties) throws IOException {
        String output = taskFailureOutput("canRelease", properties);
        assertTrue(output.contains(diagnostic), output);
    }

    private void assertProposal(String expected, String... properties) throws IOException {
        var before = sourceSnapshot();
        assertEquals(expected + System.lineSeparator(), versionRunner("canRelease", properties).build().getOutput());
        assertSourceSnapshot(before);
    }

    @Test
    void reportsCandidateAnchorAndFirstDescendantThroughBothVersionSurfaces() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        assertVersion("2.0.0-rc.0");

        git("commit", "--allow-empty", "-m", "First candidate descendant");
        assertVersion("2.0.0-rc.1");
    }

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
        annotate("v1.2.3");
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
    void assignsNextPatchCandidateVersionOnReleaseLine() throws Exception {
        initialize("main");
        annotate("v1.2.3");
        git("switch", "-c", "release/1.2.x");
        git("commit", "--allow-empty", "-m", "First maintenance commit");
        assertVersion("1.2.4-rc.1");
        git("commit", "--allow-empty", "-m", "Second maintenance commit");
        assertVersion("1.2.4-rc.2");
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
        assertTrue(result.getOutput().contains("referenceBranch"));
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
        ciEnvironment = githubPush("main", git("rev-parse", "HEAD").trim());
        assertVersionFailure("shallow Git repository", "Fetch complete history");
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
        annotate("v1.2.3");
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
    void ignoresUnrelatedNearerTagWhenInheritingMainLine() throws IOException, InterruptedException {
        writeMultiProjectFixture();

        git("init", "--initial-branch=main");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "--message", "Canonical release");
        annotate("v1.2.3");
        Files.writeString(projectDirectory.resolve("malformed-tag.txt"), "malformed\n");
        git("add", "malformed-tag.txt");
        git("commit", "--message", "Malformed tag target");
        git("tag", "build-9.9.9suffix");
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
        annotate("v1.2.3");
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
        annotate("v1.2.3");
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
        annotate("v1.2.3");
        git("merge", "--no-ff", "--message", "Feature-side criss-cross merge", mainSide);
        git("switch", "main");
        git("merge", "--no-ff", "--message", "Main-side criss-cross merge", featureSide);
        annotate("v9.9.9");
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
            "Primary branch must name an existing direct local branch under refs/heads/: 'main'."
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

    @Test
    void promotesQualityAtOneCommitAndPrefersExactTagsOnNamedAndDetachedHead() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/milestone");
        assertVersion("2.0.0-m.0");
        annotate("stage/2.0.0/candidate");
        assertVersion("2.0.0-rc.0");

        for (String release : List.of("2.0.0-m.0", "2.0.0-rc.0", "2.0.0")) {
            annotate("v" + release);
            assertVersion(release);
            git("checkout", "--detach");
            assertVersion(release);
            git("switch", "main");
        }
        git("commit", "--allow-empty", "-m", "New cycle");
        assertVersion("2.1.0-dev.1+" + head());
    }

    @Test
    void requiresTheCutOnMaintenanceFirstParentHistory() throws Exception {
        initialize("main");
        annotate("stage/1.4.0/candidate");
        git("branch", "release/1.4.x");
        git("commit", "--allow-empty", "-m", "Main candidate successor");
        assertVersion("1.4.0-rc.1");
        annotate("v1.4.0-rc.1");

        git("switch", "release/1.4.x");
        git("commit", "--allow-empty", "-m", "Maintenance work");
        assertVersionFailure("release/1.4.x", "no matching cut anchor or final tag");

        git("switch", "main");
        annotate("stage/1.4.0/cut");
        assertVersion("1.4.0-rc.1");
        git("switch", "release/1.4.x");
        assertVersionFailure("release/1.4.x", "no matching cut anchor or final tag");

        git("rebase", "main");
        assertVersion("1.4.0-rc.2");
        git("checkout", "--detach", "main");
        assertVersion("1.4.0-rc.1");
        git("switch", "main");
        git("commit", "--allow-empty", "-m", "Main work after the cut");
        assertVersion("1.5.0-dev.1+" + head());
    }

    @Test
    void viewsUnfinalizedCutIndependentlyFromBothLines() throws Exception {
        initialize("main");
        annotate("stage/1.4.0/candidate");
        git("commit", "--allow-empty", "-m", "Candidate work");
        git("commit", "--allow-empty", "-m", "Cut");
        annotate("stage/1.4.0/cut");
        assertVersion("1.5.0-dev.0+" + head());

        git("switch", "-c", "release/1.4.x");
        assertVersion("1.4.0-rc.2");
        git("checkout", "--detach");
        assertVersion("1.4.0-rc.2", "-PreferenceBranch=release/1.4.x");
        assertVersion("1.5.0-dev.0+" + head(), "-PreferenceBranch=main");
        git("switch", "main");
        git("commit", "--allow-empty", "-m", "Main after cut");
        assertVersion("1.5.0-dev.1+" + head());
    }

    @Test
    void rejectsMissingConflictingAndOffPathReferenceBranches() throws Exception {
        initialize("main");
        git("branch", "release/1.4.x");
        assertVersionFailure("conflicts", "referenceBranch", "-PreferenceBranch=release/1.4.x");
        git("commit", "--allow-empty", "-m", "Commit outside maintenance history");
        git("checkout", "--detach");
        assertVersionFailure("refs/heads", "referenceBranch", "-PreferenceBranch=missing");
        assertVersionFailure("first-parent", "referenceBranch", "-PreferenceBranch=release/1.4.x");
    }

    @Test
    void doesNotUseAnExactPrereleaseTagAsMaintenanceAnchor() throws Exception {
        initialize("release/1.4.x");
        annotate("v1.4.0-rc.7");
        assertVersion("1.4.0-rc.7");
        git("commit", "--allow-empty", "-m", "Untagged maintenance build");
        assertVersionFailure("release/1.4.x", "no matching cut anchor or final tag");
        annotate("stage/1.4.0/candidate");
        assertVersionFailure("release/1.4.x", "no matching cut anchor or final tag");
        annotate("stage/1.4.0/cut");
        assertVersion("1.4.0-rc.0");
    }

    @Test
    void startsCandidateAtCutWithoutAnEarlierCandidate() throws Exception {
        initialize("main");
        annotate("stage/1.4.0/milestone");
        git("commit", "--allow-empty", "-m", "Cut");
        annotate("stage/1.4.0/cut");
        git("switch", "-c", "release/1.4.x");
        assertVersion("1.4.0-rc.0");
        git("commit", "--allow-empty", "-m", "Maintenance after cut");
        assertVersion("1.4.0-rc.1");
        annotate("stage/1.5.0/bump");
        assertVersionFailure("stage/1.5.0/bump", "release/1.4.x");
    }

    @Test
    void resetsDistanceOnHigherBumpAndRejectsBackwardTransitions() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        git("commit", "--allow-empty", "-m", "Backward stage");
        annotate("stage/2.0.0/milestone");
        assertVersionFailure("stage/2.0.0/milestone", "backward");
        git("tag", "-d", "stage/2.0.0/milestone");
        annotate("stage/3.0.0/bump");
        assertVersion("3.0.0-dev.0+" + head());
        git("commit", "--allow-empty", "-m", "After bump");
        assertVersion("3.0.0-dev.1+" + head());
        annotate("stage/2.1.0/bump");
        assertVersionFailure("stage/2.1.0/bump", "backward");
    }

    @Test
    void countsFirstParentsAndKeepsAnchorAcrossPrereleaseTags() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        git("switch", "-c", "side");
        git("commit", "--allow-empty", "-m", "Side release");
        annotate("v9.0.0");
        annotate("v9.0.0side");
        git("commit", "--allow-empty", "-m", "Side follow-up");
        git("switch", "main");
        git("commit", "--allow-empty", "-m", "First candidate");
        annotate("v2.0.0-rc.1");
        git("merge", "--no-ff", "--no-edit", "side");
        assertVersion("2.0.0-rc.2");
    }

    @Test
    void rejectsReleaseTagWhoseNumberDiffersFromItsCandidateDistance() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        git("commit", "--allow-empty", "-m", "First candidate descendant");
        annotate("v2.0.0-rc.2");
        assertVersionFailure("v2.0.0-rc.2", "expected 'v2.0.0-rc.1'");
        git("checkout", "--detach");
        assertVersionFailure("v2.0.0-rc.2", "expected 'v2.0.0-rc.1'");

        git("switch", "main");
        git("commit", "--allow-empty", "-m", "Second candidate descendant");
        assertVersionFailure("v2.0.0-rc.2", "expected 'v2.0.0-rc.1'");
        git("tag", "-d", "v2.0.0-rc.2");
        git("tag", "-a", "v2.0.0-rc.1", "-m", "First candidate", "HEAD^");
        assertVersion("2.0.0-rc.2");
    }

    @Test
    void checksMilestoneDistanceAgainstItsOwnAnchorAtCandidatePromotion() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/milestone");
        git("commit", "--allow-empty", "-m", "Promote to candidate");
        annotate("stage/2.0.0/candidate");
        annotate("v2.0.0-m.0");
        assertVersionFailure("v2.0.0-m.0", "expected 'v2.0.0-m.1'");
        git("tag", "-d", "v2.0.0-m.0");
        annotate("v2.0.0-m.1");
        assertVersion("2.0.0-m.1");
        annotate("v2.0.0-rc.1");
        assertVersionFailure("v2.0.0-rc.1", "expected 'v2.0.0-rc.0'");
    }

    @Test
    void checksPostFinalMaintenanceCandidateDistance() throws Exception {
        initialize("main");
        annotate("v1.4.0");
        git("switch", "-c", "release/1.4.x");
        git("commit", "--allow-empty", "-m", "First maintenance candidate");
        annotate("v1.4.1-rc.2");
        assertVersionFailure("v1.4.1-rc.2", "expected 'v1.4.1-rc.1'");
        git("checkout", "--detach");
        assertVersionFailure("v1.4.1-rc.2", "expected 'v1.4.1-rc.1'");
        git("tag", "-d", "v1.4.1-rc.2");
        annotate("v1.4.1-rc.1");
        assertVersion("1.4.1-rc.1");
    }

    @Test
    void checksPreFinalCutCandidateDistanceWithoutAnEarlierCandidateAnchor() throws Exception {
        initialize("main");
        annotate("stage/1.4.0/cut");
        git("switch", "-c", "release/1.4.x");
        annotate("v1.4.0-rc.1");
        assertVersionFailure("v1.4.0-rc.1", "expected 'v1.4.0-rc.0'");
        git("tag", "-d", "v1.4.0-rc.1");
        annotate("v1.4.0-rc.0");
        assertVersion("1.4.0-rc.0");
    }

    @Test
    void rejectsCandidateAnchorThatWouldResetTheCutDistance() throws Exception {
        initialize("main");
        annotate("stage/1.4.0/cut");
        git("switch", "-c", "release/1.4.x");
        git("commit", "--allow-empty", "-m", "First maintenance candidate");
        annotate("v1.4.0-rc.1");
        assertVersion("1.4.0-rc.1");
        git("commit", "--allow-empty", "-m", "Second maintenance candidate");
        annotate("stage/1.4.0/candidate");
        assertVersionFailure("stage/1.4.0/candidate", "candidate cycle is already anchored");

        annotate("v1.4.0-rc.0");
        git("checkout", "--detach");
        assertVersionFailure("stage/1.4.0/candidate", "candidate cycle is already anchored");
        git("tag", "-d", "v1.4.0-rc.0", "stage/1.4.0/candidate");
        git("switch", "release/1.4.x");
        assertVersion("1.4.0-rc.2");
    }

    @Test
    void rejectsCandidateAnchorThatWouldResetThePostFinalDistance() throws Exception {
        initialize("main");
        annotate("v1.4.0");
        git("switch", "-c", "release/1.4.x");
        git("commit", "--allow-empty", "-m", "First maintenance candidate after the final");
        annotate("v1.4.1-rc.1");
        assertVersion("1.4.1-rc.1");
        git("commit", "--allow-empty", "-m", "Second maintenance candidate after the final");
        annotate("stage/1.4.1/candidate");
        assertVersionFailure("stage/1.4.1/candidate", "candidate cycle is already anchored");

        git("tag", "-d", "stage/1.4.1/candidate");
        assertVersion("1.4.1-rc.2");
    }

    @Test
    void assignsConfiguredMasterVersionBeforeLaterPluginsAndTheRootScriptRun() throws Exception {
        writeMultiProjectFixture();
        writeApplicationTimeConsumer();
        Files.writeString(projectDirectory.resolve("gradle.properties"), "takt.version.primaryBranch=master\n");
        initializeRepository("master");
        annotate("v1.0");
        git("commit", "--allow-empty", "-m", "Start Takt development");
        annotate("version-policy/1");
        annotate("stage/4.4.0/bump");

        assertApplicationTimeVersion("4.4.0-dev.0+" + head());
        git("commit", "--allow-empty", "-m", "First Takt descendant");
        assertApplicationTimeVersion("4.4.0-dev.1+" + head());

        git("switch", "-c", "release/4.4.x");
        assertVersionFailure("no matching cut anchor or final tag", "release/4.4.x");
    }

    @Test
    void inheritsConfiguredMasterAtTheFirstParentForkDespiteDecoyMain() throws Exception {
        initialize("master");
        git("commit", "--allow-empty", "-m", "Start Takt development");
        annotate("version-policy/1");
        annotate("stage/4.4.0/bump");
        git("branch", "main");
        git("switch", "-c", "Feature/Fix__Docs");
        git("commit", "--allow-empty", "-m", "Feature work");
        git("switch", "master");
        git("commit", "--allow-empty", "-m", "Advance master");
        annotate("stage/4.5.0/bump");
        git("switch", "Feature/Fix__Docs");
        String property = "-Ptakt.version.primaryBranch=master";
        assertVersion("4.4.0-dev.feature-fix-docs.1+" + head(), property);
        assertPreflightFailure("development-only", property);
    }

    @Test
    void viewsPreFinalCutFromConfiguredMasterAndMaintenanceInBothCheckoutContexts() throws Exception {
        initialize("master");
        annotate("stage/1.4.0/cut");
        git("branch", "release/1.4.x");
        String property = "-Ptakt.version.primaryBranch=master";
        String primaryVersion = "1.5.0-dev.0+" + head();
        assertVersion(primaryVersion, property);
        assertPreflightFailure("active dev stage", property, "-Pversion.stage=candidate");
        assertVersionFailure("conflicts", "referenceBranch", property, "-PreferenceBranch=release/1.4.x");

        git("switch", "release/1.4.x");
        assertVersion("1.4.0-rc.0", property);
        assertProposal("1.4.0", property);
        git("checkout", "--detach");
        assertVersionFailure("detached HEAD", "referenceBranch", property);
        assertVersionFailure("existing local branch", "referenceBranch", property, "-PreferenceBranch=missing");
        assertVersion(primaryVersion, property, "-PreferenceBranch=master");
        assertVersion("1.4.0-rc.0", property, "-PreferenceBranch=release/1.4.x");

        git("switch", "master");
        git("commit", "--allow-empty", "-m", "Advance only master");
        git("checkout", "--detach");
        assertVersionFailure("first-parent", "referenceBranch", property, "-PreferenceBranch=release/1.4.x");
        assertVersion("1.5.0-dev.1+" + head(), property, "-PreferenceBranch=master");
    }

    @Test
    void requiresPrimaryRcEvidenceForPreflightAndFinalSelectionOnMaster() throws Exception {
        initialize("master", FINAL_BUILD_ADAPTER);
        annotate("stage/4.4.0/candidate");
        git("branch", "main");
        String property = "-Ptakt.version.primaryBranch=master";
        String sha = head();
        String[] finalOnMaster = {property, "-PfinalCommit=" + sha, "-PfinalLine=master", "-PfinalVersion=4.4.0"};
        assertVersion("4.4.0-rc.0", property);
        assertProposal("4.4.0-rc.0", property, "-Pversion.stage=candidate");
        assertPreflightFailure("requires annotated tag 'v4.4.0-rc.0'", property);
        assertFinalBuildFailure("requires annotated tag 'v4.4.0-rc.0'", finalOnMaster);

        annotate("v4.4.0-rc.0");
        assertProposal("4.4.0", property);
        assertVersion("4.4.0", finalOnMaster);
        assertFinalBuildFailure("expected master", property,
            "-PfinalCommit=" + sha, "-PfinalLine=main", "-PfinalVersion=4.4.0");
        git("switch", "main");
        assertVersion("4.4.0-rc.0", property);
        assertPreflightFailure("development-only", property);

        git("checkout", "--detach");
        assertVersion("4.4.0-rc.0", property);
        assertPreflightFailure("requires a branch context", property);
        assertProposal("4.4.0", property, "-PreferenceBranch=master");
        assertFinalBuildFailure("named release line", finalOnMaster);
    }

    @Test
    void validatesPrimaryBranchSyntaxEvenWithAnExactReleaseTag() throws Exception {
        writeMultiProjectFixture();
        Files.writeString(projectDirectory.resolve("gradle.properties"), "takt.version.primaryBranch=mas\\u0000ter\n");
        initializeRepository("master");
        annotate("v2.0.0");
        annotate("tag-only");
        git("update-ref", "refs/remotes/origin/remote-only", "HEAD");
        git("symbolic-ref", "refs/heads/alias", "refs/heads/master");
        git("branch", "release/2.0.x");
        git("branch", "integration/trunk");

        for (String value : List.of("", " ", "master ", " master", "master branch")) {
            assertInvalidPrimaryBranch(value, "whitespace");
        }
        for (String value : List.of("master*", "refs/heads/master", "master~1", "HEAD", "@", "@{-1}", "-master")) {
            assertInvalidPrimaryBranch(value, "literal local branch short name");
        }
        assertInvalidPrimaryBranch("release/2.0.x", "maintenance branch");
        assertVersionFailure("literal local branch short name", "takt.version.primaryBranch");
    }

    @Test
    void permitsAValidButUnneededPrimaryBranchForAnExactDetachedRebuild() throws Exception {
        initialize("main");
        annotate("v2.0.0");
        git("checkout", "--detach");

        assertVersion("2.0.0", "-Ptakt.version.primaryBranch=master");
        assertVersion("2.0.0", "-Ptakt.version.primaryBranch=integration/trunk");
    }

    @Test
    void rejectsASymbolicPrimaryBranchWhenFeatureCalculationOrReleasePreflightNeedsIt() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        git("symbolic-ref", "refs/heads/alias", "refs/heads/main");
        String property = "-Ptakt.version.primaryBranch=alias";

        git("switch", "-c", "feature/alias");
        git("commit", "--allow-empty", "-m", "Feature calculation requires the primary line");
        assertVersionFailure("existing direct local branch", "Primary branch", property);

        git("symbolic-ref", "HEAD", "refs/heads/alias");
        assertVersionFailure("existing direct local branch", "Primary branch", property);
        assertPreflightFailure("existing direct local branch", property);
    }

    @Test
    void reusesConfigurationUntilTheEffectivePrimaryPropertyOrSelectedRefChanges() throws Exception {
        writeMultiProjectFixture();
        Files.writeString(projectDirectory.resolve("gradle.properties"), "takt.version.primaryBranch=master\n");
        initializeRepository("master");
        annotate("stage/2.0.0/bump");
        git("switch", "-c", "integration/trunk");
        git("commit", "--allow-empty", "-m", "Advance integration");
        annotate("stage/3.0.0/bump");
        git("switch", "-c", "feature/cache");
        git("commit", "--allow-empty", "-m", "Feature work");
        String masterVersion = "2.0.0-dev.feature-cache.2+" + head();
        String integrationVersion = "3.0.0-dev.feature-cache.1+" + head();
        var committed = cachedVersionRunner("printVersion");
        assertCachedOutput(committed, "Configuration cache entry stored.", masterVersion);
        assertCachedOutput(committed, "Reusing configuration cache.", masterVersion);

        var overridden = cachedVersionRunner("printVersion", "-Ptakt.version.primaryBranch=integration/trunk");
        assertCachedOutput(overridden, "Configuration cache entry stored.", integrationVersion);
        assertCachedOutput(overridden, "Reusing configuration cache.", integrationVersion);
        git("branch", "-f", "integration/trunk", "master");
        assertCachedOutput(overridden, "Configuration cache entry stored.", masterVersion);
        git("branch", "-D", "integration/trunk");
        var before = sourceSnapshot();
        String output = overridden.buildAndFail().getOutput();
        assertTrue(output.contains(
            "Primary branch must name an existing direct local branch under refs/heads/: 'integration/trunk'."
        ), output);
        assertSourceSnapshot(before);
    }

    private void assertInvalidPrimaryBranch(String value, String diagnostic) throws IOException {
        assertVersionFailure(diagnostic, "takt.version.primaryBranch", "-Ptakt.version.primaryBranch=" + value);
    }

    @Test
    void startsDevelopmentAtTheCutoverBumpDespiteMalformedHistoricalTags() throws Exception {
        initialize("main");
        git("tag", "v1.0");
        assertVersionFailure("v1.0", "malformed");
        git("commit", "--allow-empty", "-m", "Start Takt development");
        annotate("version-policy/1");
        annotate("stage/2.0.0/bump");
        assertVersion("2.0.0-dev.0+" + head());
        git("commit", "--allow-empty", "-m", "First Takt descendant");
        assertVersion("2.0.0-dev.1+" + head());
    }

    @Test
    void startsBothLinesAtTheCutoverCutAndPreservesDetachedBuilds() throws Exception {
        initialize("main");
        git("tag", "v1.0");
        annotate("stage/2.4.0/candidate");
        git("commit", "--allow-empty", "-m", "Start Takt maintenance");
        annotate("version-policy/1");
        annotate("stage/2.4.0/cut");
        git("branch", "release/2.4.x");
        assertVersion("2.5.0-dev.0+" + head());
        git("switch", "release/2.4.x");
        assertVersion("2.4.0-rc.0");
        git("checkout", "--detach");
        assertVersionFailure("detached HEAD", "referenceBranch");
        assertVersion("2.5.0-dev.0+" + head(), "-PreferenceBranch=main");
        assertVersion("2.4.0-rc.0", "-PreferenceBranch=release/2.4.x");

        git("switch", "main");
        git("commit", "--allow-empty", "-m", "First main descendant");
        assertVersion("2.5.0-dev.1+" + head());
        git("switch", "release/2.4.x");
        git("commit", "--allow-empty", "-m", "First maintenance descendant");
        assertVersion("2.4.0-rc.1");
        annotate("v2.4.0-rc.1");
        git("checkout", "--detach");
        assertVersion("2.4.0-rc.1");
        annotate("v2.4.0");
        assertVersion("2.4.0");
    }

    @Test
    void startsAnExplicitCutoverCoreAndKeepsHistoricalReleaseNameCollisions() throws Exception {
        initialize("main", "versionPolicy { requireMainRc = false }\n");
        annotate("v0.0.0");
        annotate("v9.9.9");
        git("commit", "--allow-empty", "-m", "Choose the first Takt core");
        annotate("version-policy/1");
        annotate("stage/0.0.0/bump");
        assertVersion("0.0.0-dev.0+" + head());
        assertPreflightFailure("Local tag 'v0.0.0' already exists");

        git("switch", "-c", "release/0.0.x");
        assertVersionFailure("release/0.0.x", "no matching cut anchor or final tag");
    }

    @Test
    void requiresExactlyOneBumpOrCutAtTheMarker() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/bump");
        git("commit", "--allow-empty", "-m", "Marker after the bump");
        String floor = head();
        annotate("version-policy/1");
        assertVersionFailure("version-policy/1", "exactly one");

        git("commit", "--allow-empty", "-m", "Cut after the marker");
        annotate("stage/2.0.0/cut");
        assertVersionFailure("version-policy/1", "exactly one");

        git("tag", "-a", "stage/2.0.0/candidate", "-m", "Quality anchor at marker", floor);
        assertVersionFailure("version-policy/1", "exactly one");
        git("tag", "-d", "stage/2.0.0/bump", "stage/2.0.0/cut");
        git("tag", "-a", "stage/2.0.0/bump", "-m", "Bump at marker", floor);
        assertVersionFailure("version-policy/1", "exactly one");
        git("tag", "-d", "stage/2.0.0/candidate");
        git("tag", "-a", "stage/2.0.0/cut", "-m", "Competing cut at marker", floor);
        assertVersionFailure("version-policy/1", "exactly one");
    }

    @Test
    void validatesReservedNamesAndTypesAtAndAfterCutover() throws Exception {
        initialize("main");
        annotate("version-policy/1");
        git("tag", "stage/2.0.0/bump");
        assertVersionFailure("stage/2.0.0/bump", "annotated");
        git("tag", "-d", "stage/2.0.0/bump");
        git("tag", "-a", "stage/2.0.0/bump", "-m", "Wrong object", "HEAD^{tree}");
        assertVersionFailure("stage/2.0.0/bump", "peel to a commit");
        git("tag", "-d", "stage/2.0.0/bump");
        annotate("stage/2.0.0/bump");

        for (String tag : List.of("v1.0", "stage/2.0.0/unknown", "version-policy/01")) {
            annotate(tag);
            assertVersionFailure(tag, "malformed");
            git("tag", "-d", tag);
        }
        git("tag", "v2.0.0");
        assertVersionFailure("v2.0.0", "annotated");
        git("tag", "-d", "v2.0.0");
        git("commit", "--allow-empty", "-m", "First Takt descendant");
        annotate("v2.0");
        assertVersionFailure("v2.0", "malformed");
        git("tag", "-d", "v2.0");
        git("tag", "v2.0.0-rc.1");
        assertVersionFailure("v2.0.0-rc.1", "annotated");
        git("tag", "-d", "v2.0.0-rc.1");
        annotate("v3.0.0-rc.0");
        assertVersionFailure("v3.0.0-rc.0", "no applicable");
        git("tag", "-d", "v3.0.0-rc.0");
        git("tag", "-a", "v2.0.0", "-m", "Wrong object", "HEAD^{tree}");
        assertVersionFailure("v2.0.0", "peel to a commit");
        git("tag", "-d", "v2.0.0");
        annotate("stage/1.0.0/bump");
        assertVersionFailure("stage/1.0.0/bump", "backward");
    }

    @Test
    void requiresNewEpochPrereleaseAnchorsEvenOnExactDetachedBuilds() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        annotate("stage/2.0.0/milestone");
        git("commit", "--allow-empty", "-m", "Restart lifecycle");
        annotate("version-policy/1");
        annotate("stage/2.0.0/bump");
        for (String tag : List.of("v2.0.0-m.1", "v2.0.0-rc.1")) {
            annotate(tag);
            assertVersionFailure(tag, "no applicable");
            git("tag", "-d", tag);
        }

        git("commit", "--allow-empty", "-m", "Start candidate stage");
        annotate("stage/2.1.0/candidate");
        git("checkout", "--detach");
        annotate("v2.1.0-rc.1");
        assertVersionFailure("v2.1.0-rc.1", "expected 'v2.1.0-rc.0'");
        git("tag", "-d", "v2.1.0-rc.1");
        annotate("v2.1.0-rc.0");
        assertVersion("2.1.0-rc.0");
    }

    @Test
    void requiresAnnotationWithoutAFirstParentCutover() throws Exception {
        initialize("main");
        git("tag", "v1.2.3");
        assertVersionFailure("v1.2.3", "annotated");
        git("switch", "-c", "side");
        git("commit", "--allow-empty", "-m", "Side policy");
        annotate("version-policy/1");
        annotate("stage/2.0.0/bump");
        git("switch", "main");
        git("merge", "--no-ff", "--no-edit", "side");
        assertVersionFailure("v1.2.3", "annotated");
    }

    @Test
    void ignoresPostCutoverReservedTagsOnMergedSideParents() throws Exception {
        initialize("main");
        annotate("version-policy/1");
        annotate("stage/2.0.0/bump");
        git("switch", "-c", "side");
        git("commit", "--allow-empty", "-m", "Side tags");
        annotate("v8.0.0");
        annotate("v9.0");
        annotate("stage/9.0.0/candidate");
        git("switch", "main");
        git("merge", "--no-ff", "--no-edit", "side");
        assertVersion("2.0.0-dev.1+" + head());
    }

    @Test
    void rejectsMalformedReservedTagsAndInvalidPolicyMarkers() throws Exception {
        initialize("main");
        for (String tag : List.of("v9.9.9suffix", "stage/01.2.3/candidate", "version-policy/01")) {
            annotate(tag);
            assertVersionFailure(tag, "malformed");
            git("tag", "-d", tag);
        }
        for (String tag : List.of("stage/1.2.3/candidate", "version-policy/1")) {
            git("tag", tag);
            assertVersionFailure(tag, "annotated");
            git("tag", "-d", tag);
        }
        git("tag", "-a", "version-policy/1", "-m", "Invalid marker", "HEAD^{tree}");
        assertVersionFailure("version-policy/1", "peel to a commit");
    }

    @Test
    void rejectsCompetingReleaseIdentities() throws Exception {
        initialize("main");
        annotate("v2.0.0-rc.0");
        annotate("v2.0.0-rc.1");
        assertVersionFailure("v2.0.0-rc.0", "v2.0.0-rc.1");
        git("checkout", "--detach");
        assertVersionFailure("v2.0.0-rc.0", "v2.0.0-rc.1");
        git("switch", "main");
        git("tag", "-d", "v2.0.0-rc.1");
        annotate("stage/3.0.0/candidate");
        assertVersionFailure("v2.0.0-rc.0", "stage/3.0.0/candidate");
    }

    @Test
    void rejectsEarlierQualityReversalEvenForAnExactDetachedBuild() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        git("commit", "--allow-empty", "-m", "Backward quality transition");
        annotate("stage/2.0.0/milestone");
        git("commit", "--allow-empty", "-m", "Tagged build");
        annotate("v2.0.0");
        assertVersionFailure("stage/2.0.0/milestone", "backward");
        git("checkout", "--detach");
        assertVersionFailure("stage/2.0.0/milestone", "backward");
    }

    @Test
    void rejectsEarlierBackwardBumpEvenForAnExactDetachedBuild() throws Exception {
        initialize("main");
        annotate("stage/3.0.0/candidate");
        git("commit", "--allow-empty", "-m", "Backward bump");
        annotate("stage/2.0.0/bump");
        git("commit", "--allow-empty", "-m", "Tagged build");
        annotate("v3.0.0");
        assertVersionFailure("stage/2.0.0/bump", "backward");
        git("checkout", "--detach");
        assertVersionFailure("stage/2.0.0/bump", "backward");
    }

    @Test
    void rejectsPostFinalPatchMilestoneEvenForAnExactDetachedBuild() throws Exception {
        initialize("main");
        annotate("v1.2.3");
        git("commit", "--allow-empty", "-m", "Post-final patch milestone");
        annotate("stage/1.2.4/milestone");
        annotate("v1.2.4-m.0");
        assertVersionFailure("stage/1.2.4/milestone", "backward");
        git("checkout", "--detach");
        assertVersionFailure("stage/1.2.4/milestone", "backward");
    }

    @Test
    void rejectsBackwardQualityAnchorAfterFeatureFork() throws Exception {
        initialize("main");
        annotate("stage/2.0.0/candidate");
        git("switch", "-c", "feature/readme");
        git("commit", "--allow-empty", "-m", "Feature commit");
        annotate("stage/2.0.0/milestone");
        assertVersionFailure("stage/2.0.0/milestone", "backward");
    }

    @Test
    void validatesFeatureAnchorsAgainstTheResolvedForkCore() throws Exception {
        initialize("main");
        annotate("v1.2.3");
        git("switch", "-c", "feature/readme");
        git("commit", "--allow-empty", "-m", "Backward feature bump");
        annotate("stage/1.2.5/bump");
        assertVersionFailure("stage/1.2.5/bump", "backward");
    }

    @Test
    void appliesCutoverToInheritedStateOnlyIfTheForkContainsTheMarker() throws Exception {
        initialize("main");
        git("tag", "v1.0");
        git("switch", "-c", "feature/readme");
        git("commit", "--allow-empty", "-m", "Feature prerelease");
        git("tag", "stage/2.0.0/milestone");
        git("commit", "--allow-empty", "-m", "Feature-only marker and anchor");
        annotate("version-policy/1");
        annotate("stage/0.0.0/bump");
        assertVersionFailure("v1.0", "malformed");

        git("tag", "-d", "v1.0");
        git("tag", "-a", "v1.2.3", "-m", "Historical final", "main");
        assertVersion("1.3.0-dev.feature-readme.2+" + head());

        git("switch", "main");
        git("merge", "--no-ff", "--no-edit", "feature/readme");
        assertVersion("1.3.0-dev.1+" + head());
    }

    @Test
    void inheritsThePostCutoverCoreFromTheNamedLineFork() throws Exception {
        initialize("main");
        git("tag", "v1.0");
        git("commit", "--allow-empty", "-m", "Start Takt development");
        annotate("version-policy/1");
        annotate("stage/2.0.0/bump");
        git("switch", "-c", "feature/readme");
        git("commit", "--allow-empty", "-m", "Feature commit");
        annotate("stage/3.0.0/bump");
        assertVersion("2.0.0-dev.feature-readme.1+" + head());
        git("checkout", "--detach");
        assertVersion("2.0.0-dev.feature-readme.1+" + head(), "-PreferenceBranch=feature/readme");
    }

    @Test
    void validatesReservedTagsOnFeatureFirstParents() throws Exception {
        initialize("main");
        git("switch", "-c", "feature/readme");
        git("commit", "--allow-empty", "-m", "Feature commit");
        annotate("version-policy/01");
        assertVersionFailure("version-policy/01", "malformed");
        git("tag", "-d", "version-policy/01");
        git("tag", "stage/9.0.0/candidate");
        assertVersionFailure("stage/9.0.0/candidate", "annotated");
    }

    @Test
    void resolvesNestedStageAnchorWithDetachedReferenceBranch() throws Exception {
        initialize("main");
        annotate("anchor-target");
        git("tag", "-a", "stage/2.0.0/candidate", "-m", "Nested candidate", "anchor-target");
        assertTrue(git("cat-file", "-p", "refs/tags/stage/2.0.0/candidate").lines().anyMatch("type tag"::equals));
        git("checkout", "--detach");
        assertVersion("2.0.0-rc.0", "-PreferenceBranch=main");
    }

    @AfterEach
    void verifiesReadOnlyGitObservation() throws IOException {
        if (origin != null) {
            try (ServerSocket server = origin) {
                server.setSoTimeout(50);
                assertThrows(SocketTimeoutException.class, () -> {
                    try (var connection = server.accept()) {
                        throw new AssertionError("Unexpected connection to fixture origin");
                    }
                });
            }
        }
        if (gitAudited) {
            String calls = Files.readString(toolsDirectory.resolve("calls"));
            assertFalse(calls.isBlank(), "Expected the Git audit shim to observe the build");
            assertFalse(calls.contains("REJECTED "), calls);
            assertNoCredentialSentinel(calls);
        }
    }

    private void assertNoCredentialSentinel(String text) {
        assertFalse(text.contains(CREDENTIAL_NAME), "Fixture credential name was exposed");
        assertFalse(text.contains(CREDENTIAL_VALUE), "Fixture credential value was exposed");
    }

    private String head() throws Exception {
        return git("rev-parse", "HEAD").trim();
    }

    private void assertVersionFailure(String diagnostic, String rule, String... properties) throws IOException {
        String output = taskFailureOutput("printVersion", properties);
        assertTrue(output.contains(diagnostic), output);
        assertTrue(output.contains(rule), output);
    }

    private String taskFailureOutput(String task, String... properties) throws IOException {
        return taskFailureOutput(versionRunner(task, properties));
    }

    private String taskFailureOutput(GradleRunner runner) throws IOException {
        var before = sourceSnapshot();
        String output = runner.buildAndFail().getOutput();
        assertSourceSnapshot(before);
        assertFalse(output.lines().anyMatch(line -> line.matches("[0-9]+[.][0-9]+[.][0-9]+.*")), output);
        return output;
    }

    private void initialize(String branch) throws Exception {
        initialize(branch, "");
    }

    private void initialize(String branch, String buildScript) throws Exception {
        writeMultiProjectFixture();
        Files.writeString(projectDirectory.resolve("build.gradle"), buildScript, StandardOpenOption.APPEND);
        initializeRepository(branch);
    }

    private void initializeRepository(String branch) throws Exception {
        git("init", "--initial-branch=" + branch);
        git("config", "maintenance.auto", "false");
        git("config", "user.name", "Gradle Conventions Test");
        git("config", "user.email", "gradle-conventions@example.invalid");
        git("add", ".");
        git("commit", "-m", "Initial fixture");
        origin = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        git("remote", "add", "origin", "http://127.0.0.1:" + origin.getLocalPort() + "/fixture.git");
    }

    private void annotate(String tag) throws IOException, InterruptedException {
        git("tag", "-a", tag, "-m", tag);
    }

    private void assertVersion(String expected, String... properties) throws IOException {
        var before = sourceSnapshot();
        assertEquals(expected + System.lineSeparator(), versionRunner("printVersion", properties).build().getOutput());
        BuildResult result = versionRunner("showProjectVersions", properties).build();
        assertSourceSnapshot(before);
        assertEquals(expected, reportedVersion(result, "root"));
        assertEquals(expected, reportedVersion(result, "child"));
    }

    private Map<Path, String> sourceSnapshot() throws IOException {
        Map<Path, String> snapshot = new HashMap<>();
        try (var paths = Files.walk(projectDirectory)) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                Path relative = projectDirectory.relativize(file);
                if (!relative.startsWith(".gradle") && !relative.startsWith("build")
                    && !relative.startsWith(Path.of("buildSrc", ".gradle"))
                    && !relative.startsWith(Path.of("buildSrc", "build"))) {
                    snapshot.put(relative, Base64.getEncoder().encodeToString(Files.readAllBytes(file)));
                }
            }
        }
        return snapshot;
    }

    private void assertSourceSnapshot(Map<Path, String> before) throws IOException {
        var after = sourceSnapshot();
        assertEquals(before.keySet(), after.keySet(), "Fixture paths changed");
        assertTrue(before.equals(after), "Fixture file contents changed");
    }

    // The Groovy DSL fixtures use TestKit's invoking Gradle and its bundled Groovy.
    // Repository validation uses the Gradle 9.7.1 wrapper.
    private GradleRunner versionRunner(String task, String... properties) {
        var arguments = new ArrayList<>(List.of(task, "--offline", "--quiet"));
        arguments.addAll(List.of(properties));
        var environment = fixtureEnvironment();
        environment.putAll(ciEnvironment);
        gitAudited = toolsDirectory.getFileSystem().supportedFileAttributeViews().contains("posix");
        if (gitAudited) {
            environment.put("VERSION_FIXTURE_GIT_CALLS", toolsDirectory.resolve("calls").toString());
            environment.put(CREDENTIAL_NAME, CREDENTIAL_VALUE);
        }
        GradleRunner runner = GradleRunner.create().withProjectDir(projectDirectory.toFile()).withEnvironment(environment)
            .withPluginClasspath().withArguments(arguments);
        if (gitAudited) {
            runner.withTestKitDir(auditTestKitDirectory.toFile());
        }
        return runner;
    }

    private Map<String, String> fixtureEnvironment() {
        var environment = new HashMap<>(System.getenv());
        // A TestKit checkout must never be treated as the outer CI job's checkout.
        environment.keySet().removeAll(List.of("GITHUB_ACTIONS", "GITHUB_EVENT_NAME",
            "GITHUB_REF", "GITHUB_REF_NAME", "GITHUB_SHA", "GITHUB_BASE_REF", "GITHUB_HEAD_REF"));
        return environment;
    }

    private GradleRunner fixtureRunner() {
        return GradleRunner.create().withProjectDir(projectDirectory.toFile()).withEnvironment(fixtureEnvironment());
    }

    private Map<String, String> githubPush(String branch, String sha) {
        return Map.of("GITHUB_ACTIONS", "true", "GITHUB_EVENT_NAME", "push",
            "GITHUB_REF", "refs/heads/" + branch, "GITHUB_REF_NAME", branch, "GITHUB_SHA", sha);
    }

    private Map<String, String> githubPullRequest(String id, String target, String source, String sha) {
        return Map.of("GITHUB_ACTIONS", "true", "GITHUB_EVENT_NAME", "pull_request",
            "GITHUB_REF", "refs/pull/" + id + "/merge", "GITHUB_SHA", sha,
            "GITHUB_BASE_REF", target, "GITHUB_HEAD_REF", source);
    }

    private GradleRunner cachedVersionRunner(String task, String... properties) {
        var runner = versionRunner(task, properties);
        var arguments = new ArrayList<>(runner.getArguments());
        arguments.remove("--quiet");
        arguments.add("--configuration-cache");
        return runner.withArguments(arguments);
    }

    private void assertCachedOutput(GradleRunner runner, String cacheMessage, String expected) throws IOException {
        var before = sourceSnapshot();
        String output = runner.build().getOutput();
        assertTrue(output.contains(cacheMessage), output);
        assertEquals(List.of(expected), output.lines()
            .filter(line -> line.matches("[0-9]+[.][0-9]+[.][0-9]+.*")).toList(), output);
        assertSourceSnapshot(before);
    }

    private void writeMultiProjectFixture() throws IOException {
        Files.writeString(projectDirectory.resolve(".gitignore"), ".gradle/\nbuild/\n");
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
                    id 'com.blackbuild.takt.version'
                }

                tasks.register('showProjectVersions') {
                    doLast {
                        println "root=${project.version}"
                        println "child=${project(':child').version}"
                    }
                }
                """
        );
    }

    private void writeApplicationTimeConsumer() throws IOException {
        Path buildSrc = projectDirectory.resolve("buildSrc");
        Path sources = Files.createDirectories(buildSrc.resolve("src/main/java"));
        Files.writeString(buildSrc.resolve("build.gradle"), """
            plugins { id 'java-gradle-plugin' }
            gradlePlugin {
                plugins {
                    consumer {
                        id = 'fixture.version-consumer'
                        implementationClass = 'VersionConsumer'
                    }
                }
            }
            """);
        Files.writeString(sources.resolve("VersionConsumer.java"), """
            import org.gradle.api.Plugin;
            import org.gradle.api.Project;

            public final class VersionConsumer implements Plugin<Project> {
                public void apply(Project project) {
                    System.out.println("plugin=" + project.getVersion() + "/" + project.project(":child").getVersion());
                }
            }
            """);
        Path buildScript = projectDirectory.resolve("build.gradle");
        Files.writeString(buildScript, Files.readString(buildScript).replace(
            "id 'com.blackbuild.takt.version'\n", "id 'com.blackbuild.takt.version'\n    id 'fixture.version-consumer'\n")
            + "\nprintln \"script=${version}/${project(':child').version}\"\n");
    }

    private void assertApplicationTimeVersion(String expected, String... properties) throws IOException {
        var before = sourceSnapshot();
        String output = versionRunner("printVersion", properties).build().getOutput();
        assertEquals(List.of("plugin=" + expected + "/" + expected, "script=" + expected + "/" + expected, expected),
            output.lines().toList());
        assertSourceSnapshot(before);
    }

    private BuildResult runVersionTask() throws IOException {
        var before = sourceSnapshot();
        BuildResult result = versionRunner("showProjectVersions").build();
        assertSourceSnapshot(before);
        return result;
    }

    private BuildResult runVersionTaskAndFail() throws IOException {
        var before = sourceSnapshot();
        BuildResult result = versionRunner("showProjectVersions").buildAndFail();
        assertSourceSnapshot(before);
        return result;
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
        // Keep background maintenance from changing fixture files during source snapshots.
        var command = new ArrayList<>(List.of("git", "-c", "maintenance.auto=false"));
        command.addAll(List.of(arguments));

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
