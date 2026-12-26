// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import org.gradle.api.Action;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.Provider;
import org.gradle.process.ExecOutput;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static com.blackbuild.takt.version.Git.HEADS;
import static com.blackbuild.takt.version.Git.git;
import static com.blackbuild.takt.version.Git.gitLines;
import static com.blackbuild.takt.version.Git.tryGit;
import static com.blackbuild.takt.version.VersionHistory.isLine;
import static com.blackbuild.takt.version.VersionHistory.isMaintenanceBranch;

public final class ProjectVersionConventionPlugin implements Plugin<Project> {

    private static final String PRIMARY_BRANCH_PROPERTY = "takt.version.primaryBranch";
    private static final List<String> NEBULA_RELEASE_PLUGIN_IDS = List.of(
        "com.netflix.nebula.release", "nebula.release", "com.netflix.nebula.release-base");

    @Override
    public void apply(Project project) {
        if (project != project.getRootProject()) {
            throw new GradleException("Apply 'com.blackbuild.takt.version' to the root project only. "
                + "It was applied to '" + project.getPath() + "'.");
        }
        project.allprojects(this::rejectNebulaRelease);

        ExecOutput repositoryCheck = tryGit(project, "rev-parse", "--is-inside-work-tree");
        if (repositoryCheck.getResult().get().getExitValue() != 0
            || !repositoryCheck.getStandardOutput().getAsText().get().trim().equals("true")) {
            throw new GradleException(
                "Cannot calculate project version because the project is not in a Git repository. "
                    + "Initialize or check out a Git repository before running Gradle."
            );
        }

        if (git(project, "rev-parse", "--is-shallow-repository").equals("true")) {
            throw new GradleException(
                "Cannot calculate project version from a shallow Git repository. "
                    + "Fetch complete history before running Gradle (for example, use fetch-depth: 0 in CI)."
            );
        }
        ExecOutput headCheck = tryGit(project, "rev-parse", "--verify", "HEAD");
        if (headCheck.getResult().get().getExitValue() != 0) {
            throw new GradleException(
                "Cannot calculate project version because HEAD is unborn; the Git repository has no commits. "
                    + "Create the initial commit before running Gradle."
            );
        }
        String head = headCheck.getStandardOutput().getAsText().get().trim().toLowerCase(Locale.ROOT);

        String primaryBranch = primaryBranch(project);
        List<String> path = gitLines(project, "rev-list", "--first-parent", head);
        List<VersionHistory.GitTag> tags = observeTags(project);
        VersionHistory history = new VersionHistory(path, tags, primaryBranch);
        boolean tagged = history.hasExactRelease();
        BuildContext ciContext = CiBuildContext.resolve(project, head, primaryBranch, tagged);
        var pullRequest = ciContext == null ? null : ciContext.pullRequestMerge();
        String branch = ciContext == null ? checkoutBranch(project, head, tagged) : ciContext.logicalBranch();
        String cleanVersion;
        if (pullRequest != null) {
            var targetHistory = new VersionHistory(pullRequest.testedTargetHistory(), tags, primaryBranch);
            String core = history.pullRequestCore(targetHistory, branch, ciContext.physicalBranch());
            cleanVersion = core + "-dev.pr." + pullRequest.id() + "+" + head;
        } else if (branch == null || isLine(branch, primaryBranch)) {
            if (ciContext == null && branch != null && branch.equals(primaryBranch) && !tagged) {
                requireDirectPrimaryBranch(project, primaryBranch);
            }
            cleanVersion = history.buildVersion(branch, head);
        } else if (tagged) {
            cleanVersion = history.buildVersion(null, head);
        } else {
            cleanVersion = featureVersion(project, branch, head, path, tags, history, primaryBranch, ciContext);
        }

        String version = worktreeDirty(project).get() ? dirtyVersion(cleanVersion, head) : cleanVersion;
        project.allprojects(candidate -> candidate.setVersion(version));
        Property<String> selectedVersion = project.getObjects().property(String.class).value(version);
        project.getTasks().register("printVersion", task -> task.doLast(ignored -> System.out.println(selectedVersion.get())));
        VersionPolicy policy = project.getExtensions().create("versionPolicy", VersionPolicy.class);
        policy.getRequireMainRc().convention(true);
        policy.getRequireMaintenanceRc().convention(false);
        policy.finalBuild = (commit, line, expectedVersion) -> {
            String exact = selectFinal(project, policy, commit, line, expectedVersion, primaryBranch, ciContext);
            selectedVersion.set(exact);
            project.allprojects(candidate -> candidate.setVersion(exact));
        };
        project.getGradle().projectsEvaluated(ignored -> validateProjectVersions(project, selectedVersion.get()));
        project.getTasks().register("canRelease", task -> {
            task.setDescription("Prints the proposed version after checking local Git release prerequisites.");
            task.doLast(releaseCheck(project, history, branch, head, policy, primaryBranch, ciContext));
        });
    }

    private String primaryBranch(Project project) {
        String branch = project.getProviders().gradleProperty(PRIMARY_BRANCH_PROPERTY).getOrNull();
        if (branch == null) {
            return "main";
        }
        if (branch.isEmpty() || branch.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))) {
            throw new GradleException(PRIMARY_BRANCH_PROPERTY + " must be nonblank and contain no whitespace.");
        }
        if (!Git.isLiteralBranch(project, branch)) {
            throw new GradleException(PRIMARY_BRANCH_PROPERTY
                + " must be a literal local branch short name, such as 'master' or 'integration/trunk'.");
        }
        if (isMaintenanceBranch(branch)) {
            throw new GradleException(PRIMARY_BRANCH_PROPERTY + " cannot name a maintenance branch: '" + branch + "'.");
        }

        return branch;
    }

    private void rejectNebulaRelease(Project project) {
        for (String id : NEBULA_RELEASE_PLUGIN_IDS) {
            project.getPluginManager().withPlugin(id, plugin -> {
                String detectedId = plugin.getId();
                String alias = detectedId.equals("com.netflix.nebula.release") ? ", alias 'nebula.release'" : "";
                throw new GradleException("'com.blackbuild.takt.version' cannot be used with Nebula Release ('"
                    + detectedId + "'" + alias + ") applied to project '" + project.getPath() + "'. "
                    + "Remove the Nebula Release plugin when adopting Takt.");
            });
    }
    }

    private void validateProjectVersions(Project root, String expectedVersion) {
        var projects = root.getAllprojects().stream().sorted(Comparator.comparing(Project::getPath)).toList();
        for (Project candidate : projects) {
            String actualVersion = candidate.getVersion().toString();
            if (!expectedVersion.equals(actualVersion)) {
                throw new GradleException("Takt version mismatch for project '" + candidate.getPath()
                    + "'. Expected '" + expectedVersion + "' but found '" + actualVersion + "'. "
                    + "Remove or reconcile the competing version assignment so every project uses the Takt lifecycle version.");
            }
    }
    }

    private String dirtyVersion(String version, String head) {
        int metadata = version.indexOf('+');
        if (metadata >= 0) {
            return version.substring(0, metadata) + ".uncommitted" + version.substring(metadata);
        }
        int prerelease = version.indexOf('-');
        String core = prerelease >= 0 ? version.substring(0, prerelease) : version;
        return core + "-dev.uncommitted+" + head;
    }

    private Provider<Boolean> worktreeDirty(Project project) {
        ExecOutput status = tryGit(project, "--no-optional-locks", "-c", "core.fsmonitor=false", "status",
            "--porcelain=v1", "-z", "--untracked-files=normal", "--ignore-submodules=none");
        return status.getResult().zip(status.getStandardOutput().getAsText(), (result, output) -> {
            if (result.getExitValue() != 0) {
                throw new GradleException("Git status failed while checking the worktree for changes.");
            }
            return !output.isEmpty();
        });
    }

    private Action<Task> releaseCheck(Project project, VersionHistory history, String branch, String head,
                                      VersionPolicy policy, String primaryBranch, BuildContext ciContext) {
        try {
            requireOrdinaryReleaseContext(ciContext);
            String line = branch == null ? checkoutBranch(project, head, false) : branch;
            if (line == null) {
                throw new GradleException("canRelease requires a branch context. Set referenceBranch to a local " + primaryBranch
                    + " or maintenance branch whose first-parent history contains HEAD.");
            }
            if (!isLine(line, primaryBranch)) {
                throw new GradleException("canRelease requires " + primaryBranch + " or a maintenance branch. Branch '" + line
                    + "' is development-only.");
            }
            if (ciContext == null && line.equals(primaryBranch)) {
                requireDirectPrimaryBranch(project, primaryBranch);
            }
            String request = project.getProviders().gradleProperty("version.stage").getOrElse("final");
            var requireRc = rcPolicy(policy, line, primaryBranch);
            var proposal = history.releaseProposal(line, request);
            var dirty = worktreeDirty(project);
            return ignored -> System.out.println(proposal.checkedVersion(requireRc::get, dirty::get));
        } catch (GradleException failure) {
            String diagnostic = failure.getMessage();
            return ignored -> { throw new GradleException(diagnostic); };
        }
    }

    private String selectFinal(Project project, VersionPolicy policy, String commit, String line,
                               String expectedVersion, String primaryBranch, BuildContext ciContext) {
        try {
            requireOrdinaryReleaseContext(ciContext);
            if (line == null || !isLine(line, primaryBranch)) {
                throw new GradleException("Supply the expected " + primaryBranch + " or release/<major>.<minor>.x branch.");
            }
            if (ciContext == null && line.equals(primaryBranch)) {
                requireDirectPrimaryBranch(project, primaryBranch);
            }
            String checkedOutLine = Git.namedCheckout(project, ciContext != null);
            if (checkedOutLine == null) {
                throw new GradleException("Check out the named release line for an initial final build. "
                    + "For a detached rebuild, use the annotated final tag and ordinary version selection.");
            }
            validateReferenceBranch(project, checkedOutLine);
            if (!line.equals(checkedOutLine)) {
                throw new GradleException("Expected release line '" + line + "' does not match checked-out branch '"
                    + checkedOutLine + "'. Check out the intended release line.");
            }
            String head = git(project, "rev-parse", "--verify", "HEAD");
            if (!head.equals(commit)) {
                throw new GradleException("Expected commit must match the full HEAD SHA " + head
                    + ". Check out the intended commit and supply its full SHA.");
            }
            if (ciContext != null) {
                if (!head.equals(ciContext.head()) || !checkedOutLine.equals(ciContext.physicalBranch())) {
                    throw checkoutChanged();
                }
                CiBuildContext.resolve(project, head, primaryBranch, false);
            }
            if (!project.getProviders().gradleProperty("version.stage").getOrElse("final").equals("final")) {
                throw new GradleException("Final selection requires canRelease final. Remove version.stage or set it to final.");
            }
            var history = new VersionHistory(gitLines(project, "rev-list", "--first-parent", head), observeTags(project), primaryBranch);
            var requireRc = rcPolicy(policy, line, primaryBranch);
            String exact = history.releaseProposal(line, "final")
                .checkedVersion(requireRc::get, worktreeDirty(project)::get);
            if (!exact.equals(expectedVersion)) {
                throw new GradleException("Expected version must match current canRelease final proposal '" + exact
                    + "'. Refresh the expected final version before building.");
            }
            if (!head.equals(git(project, "rev-parse", "--verify", "HEAD"))
                || !line.equals(Git.namedCheckout(project, ciContext != null))) {
                throw checkoutChanged();
            }
            requireRc.finalizeValue();
            return exact;
        } catch (GradleException failure) {
            throw new GradleException("Cannot select final build version: " + failure.getMessage(), failure);
        }
    }

    private void requireOrdinaryReleaseContext(BuildContext context) {
        if (context != null && context.pullRequestMerge() != null) {
            throw new GradleException("Pull request builds are development-only.");
        }
    }

    private GradleException checkoutChanged() {
        return new GradleException("HEAD or its branch changed during final preflight. "
            + "Restore the intended checkout and rerun the build.");
    }

    private Property<Boolean> rcPolicy(VersionPolicy policy, String line, String primaryBranch) {
        return line.equals(primaryBranch) ? policy.getRequireMainRc() : policy.getRequireMaintenanceRc();
    }

    private List<VersionHistory.GitTag> observeTags(Project project) {
        List<VersionHistory.GitTag> tags = new ArrayList<>();
        for (String ref : gitLines(project, "for-each-ref",
            "--format=%(refname)%09%(objecttype)%09%(objectname)%09%(*objecttype)%09%(*objectname)", "refs/tags/")) {
            String[] fields = ref.split("\t", -1);
            String name = fields[0].substring("refs/tags/".length());
            if (!VersionHistory.reserved(name)) {
                continue;
            }

            boolean annotated = fields[1].equals("tag");
            String commit = fields[1].equals("commit") ? fields[2] : null;
            if (annotated && fields[3].equals("commit")) {
                commit = fields[4];
            } else if (annotated && fields[3].equals("tag")) {
                ExecOutput peeled = tryGit(project, "rev-parse", "--verify", fields[0] + "^{commit}");
                if (peeled.getResult().get().getExitValue() == 0) {
                    commit = peeled.getStandardOutput().getAsText().get().trim();
                }
            }
            if (commit == null && name.equals(VersionHistory.POLICY_TAG)) {
                throw new GradleException("Tag '" + name + "' must peel to a commit.");
            }
            tags.add(new VersionHistory.GitTag(name, commit, annotated));
        }
        return tags;
    }

    private String featureVersion(Project project, String branch, String head, List<String> firstParentPath,
                                  List<VersionHistory.GitTag> tags, VersionHistory checkoutHistory, String primaryBranch,
                                  BuildContext ciContext) {
        Collection<String> branches = ciContext == null
            ? localLineBranches(project, primaryBranch) : ciContext.refs().keySet();
        String normalizedBranch = normalizeBranch(branch);
        List<ForkPoint> candidates = new ArrayList<>();

        for (String line : branches) {
            if (!isLine(line, primaryBranch)) {
                continue;
            }
            String revision = ciContext == null ? HEADS + line : ciContext.refs().get(line).tip();
            for (String mergeBase : mergeBases(project, revision, head)) {
                int distance = firstParentPath.indexOf(mergeBase);
                if (distance >= 0) {
                    candidates.add(new ForkPoint(line, distance));
                }
            }
        }

        String lines = (ciContext == null ? "local " : "validated ") + primaryBranch + " or release line";
        if (candidates.isEmpty()) {
            throw new GradleException(
                "Cannot resolve branch '" + branch + "' to a " + lines + " on its first-parent path."
            );
        }

        candidates.sort(Comparator.comparingInt(ForkPoint::distance));
        ForkPoint forkPoint = candidates.get(0);
        if (candidates.size() > 1 && candidates.get(1).distance() == forkPoint.distance()) {
            throw new GradleException(
                "Branch '" + branch + "' has multiple equally near " + lines + " fork points."
            );
        }
        List<String> forkHistory = firstParentPath.subList(forkPoint.distance(), firstParentPath.size());
        return checkoutHistory.inheritedCore(new VersionHistory(forkHistory, tags, primaryBranch), forkPoint.line())
            + "-dev." + normalizedBranch + "." + forkPoint.distance() + "+" + head;
    }

    private List<String> localLineBranches(Project project, String primaryBranch) {
        requireDirectPrimaryBranch(project, primaryBranch);
        return gitLines(project, "for-each-ref", "--format=%(refname)", HEADS + primaryBranch, "refs/heads/release/")
            .stream().map(ref -> ref.substring(HEADS.length())).toList();
    }

    private void requireDirectPrimaryBranch(Project project, String primaryBranch) {
        List<Git.Ref> refs = Git.refs(project, HEADS + primaryBranch);
        Git.Ref ref = refs.size() == 1 ? refs.get(0) : null;
        if (ref == null || !ref.name().equals(HEADS + primaryBranch) || ref.symbolic() || !ref.pointsToCommit()) {
            throw new GradleException("Primary branch must name an existing direct local branch under refs/heads/: '"
                + primaryBranch + "'.");
        }
    }

    private String normalizeBranch(String branch) {
        String normalized = branch.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("(^-|-$)", "");
        if (normalized.isEmpty()) {
            throw new GradleException("Branch '" + branch + "' has an empty normalized branch identity.");
        }
        return normalized;
    }

    private String checkoutBranch(Project project, String head, boolean exact) {
        String branch = Git.namedCheckout(project, false);
        if (branch != null) {
            validateReferenceBranch(project, branch);
            return branch;
        }
        String reference = project.getProviders().gradleProperty("referenceBranch").getOrNull();
        if (reference == null || exact) {
            return null;
        }
        String ref = HEADS + reference;
        if (tryGit(project, "show-ref", "--verify", "--quiet", "--", ref).getResult().get().getExitValue() != 0) {
            throw new GradleException("referenceBranch must name an existing local branch under refs/heads/: '" + reference + "'.");
        }
        if (!gitLines(project, "rev-list", "--first-parent", ref, "--").contains(head)) {
            throw new GradleException("HEAD is not on the first-parent history of referenceBranch '" + reference + "'.");
        }
        return reference;
    }

    private void validateReferenceBranch(Project project, String branch) {
        String reference = project.getProviders().gradleProperty("referenceBranch").getOrNull();
        if (reference != null && !reference.equals(branch)) {
            throw new GradleException("referenceBranch '" + reference + "' conflicts with checked-out branch '" + branch + "'.");
        }
    }

    private List<String> mergeBases(Project project, String revision, String head) {
        ExecOutput output = tryGit(project, "merge-base", "--all", revision, head);
        int exitCode = output.getResult().get().getExitValue();
        String standardOutput = output.getStandardOutput().getAsText().get().trim();
        if (exitCode == 1 && standardOutput.isEmpty()) {
            return List.of();
        }
        if (exitCode != 0) {
            throw new GradleException("Git merge-base failed while resolving a lifecycle fork.");
        }
        return standardOutput.isEmpty() ? List.of() : standardOutput.lines().toList();
    }

    private record ForkPoint(String line, int distance) {
    }
}
