package com.blackbuild.gradle.conventions.tracer;

import org.gradle.api.Action;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.Provider;
import org.gradle.process.ExecOutput;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class ProjectVersionConventionPlugin implements Plugin<Project> {

    private static final Pattern RELEASE_BRANCH = Pattern.compile("^release/(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.x$");

    @Override
    public void apply(Project project) {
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

        List<String> path = gitLines(project, "rev-list", "--first-parent", head);
        List<VersionHistory.GitTag> tags = observeTags(project);
        VersionHistory history = new VersionHistory(path, tags);
        boolean tagged = history.hasExactRelease();
        String branch = checkoutBranch(project, head, tagged);
        String cleanVersion;
        if (branch == null || isLine(branch)) {
            cleanVersion = history.buildVersion(branch, head);
        } else if (tagged) {
            cleanVersion = history.buildVersion(null, head);
        } else {
            cleanVersion = featureVersion(project, branch, head, path, tags, history);
        }

        String version = worktreeDirty(project).get() ? dirtyVersion(cleanVersion, head) : cleanVersion;
        project.allprojects(candidate -> candidate.setVersion(version));
        Property<String> selectedVersion = project.getObjects().property(String.class).value(version);
        project.getTasks().register("printVersion", task -> task.doLast(ignored -> System.out.println(selectedVersion.get())));
        VersionPolicy policy = project.getExtensions().create("versionPolicy", VersionPolicy.class);
        policy.getRequireMainRc().convention(true);
        policy.getRequireMaintenanceRc().convention(false);
        policy.finalBuild = (commit, line, expectedVersion) -> {
            String exact = selectFinal(project, policy, commit, line, expectedVersion);
            selectedVersion.set(exact);
            project.allprojects(candidate -> candidate.setVersion(exact));
        };
        project.getTasks().register("canRelease", task -> {
            task.setDescription("Prints the proposed version after checking local Git release prerequisites.");
            task.doLast(releaseCheck(project, history, branch, head, policy));
        });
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
                                      VersionPolicy policy) {
        try {
            String line = branch == null ? checkoutBranch(project, head, false) : branch;
            if (line == null) {
                throw new GradleException("canRelease requires a branch context. Set referenceBranch to a local main "
                    + "or maintenance branch whose first-parent history contains HEAD.");
            }
            if (!isLine(line)) {
                throw new GradleException("canRelease requires main or a maintenance branch. Branch '" + line
                    + "' is development-only.");
            }
            String request = project.getProviders().gradleProperty("version.stage").getOrElse("final");
            var requireRc = rcPolicy(policy, line);
            var proposal = history.releaseProposal(line, request);
            var dirty = worktreeDirty(project);
            return ignored -> System.out.println(proposal.checkedVersion(requireRc::get, dirty::get));
        } catch (GradleException failure) {
            String diagnostic = failure.getMessage();
            return ignored -> { throw new GradleException(diagnostic); };
        }
    }

    private String selectFinal(Project project, VersionPolicy policy, String commit, String line,
                               String expectedVersion) {
        try {
            if (line == null || !isLine(line)) {
                throw new GradleException("Supply the expected main or release/<major>.<minor>.x branch.");
            }
            String checkedOutLine = namedCheckout(project);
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
            if (!project.getProviders().gradleProperty("version.stage").getOrElse("final").equals("final")) {
                throw new GradleException("Final selection requires canRelease final. Remove version.stage or set it to final.");
            }
            var history = new VersionHistory(gitLines(project, "rev-list", "--first-parent", head), observeTags(project));
            var requireRc = rcPolicy(policy, line);
            String exact = history.releaseProposal(line, "final")
                .checkedVersion(requireRc::get, worktreeDirty(project)::get);
            if (!exact.equals(expectedVersion)) {
                throw new GradleException("Expected version must match current canRelease final proposal '" + exact
                    + "'. Refresh the expected final version before building.");
            }
            if (!head.equals(git(project, "rev-parse", "--verify", "HEAD")) || !line.equals(namedCheckout(project))) {
                throw new GradleException("HEAD or its branch changed during final preflight. "
                    + "Restore the intended checkout and rerun the build.");
            }
            requireRc.finalizeValue();
            return exact;
        } catch (GradleException failure) {
            throw new GradleException("Cannot select final build version: " + failure.getMessage(), failure);
        }
    }

    private Property<Boolean> rcPolicy(VersionPolicy policy, String line) {
        return line.equals("main") ? policy.getRequireMainRc() : policy.getRequireMaintenanceRc();
    }

    private boolean isLine(String branch) {
        return branch.equals("main") || RELEASE_BRANCH.matcher(branch).matches();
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
                                  List<VersionHistory.GitTag> tags, VersionHistory checkoutHistory) {
        String normalizedBranch = normalizeBranch(branch);
        List<ForkPoint> candidates = new ArrayList<>();

        for (String ref : gitLines(
            project,
            "for-each-ref",
            "--format=%(refname)",
            "refs/heads/main",
            "refs/heads/release/"
        )) {
            String line = ref.substring("refs/heads/".length());
            if (!isLine(line)) {
                continue;
            }
            for (String mergeBase : mergeBases(project, line)) {
                int distance = firstParentPath.indexOf(mergeBase);
                if (distance >= 0) {
                    candidates.add(new ForkPoint(line, distance));
                }
            }
        }

        if (candidates.isEmpty()) {
            throw new GradleException(
                "Cannot resolve branch '" + branch + "' to a local main or release line on its first-parent path."
            );
        }

        candidates.sort(Comparator.comparingInt(ForkPoint::distance));
        ForkPoint forkPoint = candidates.get(0);
        if (candidates.size() > 1 && candidates.get(1).distance() == forkPoint.distance()) {
            throw new GradleException(
                "Branch '" + branch + "' has multiple equally near local main or release line fork points."
            );
        }
        List<String> forkHistory = firstParentPath.subList(forkPoint.distance(), firstParentPath.size());
        return checkoutHistory.inheritedCore(new VersionHistory(forkHistory, tags), forkPoint.line())
            + "-dev." + normalizedBranch + "." + forkPoint.distance() + "+" + head;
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

    private List<String> gitLines(Project project, String... arguments) {
        String output = git(project, arguments);
        return output.isEmpty() ? List.of() : output.lines().toList();
    }

    private String checkoutBranch(Project project, String head, boolean exact) {
        String branch = namedCheckout(project);
        if (branch != null) {
            validateReferenceBranch(project, branch);
            return branch;
        }
        String reference = project.getProviders().gradleProperty("referenceBranch").getOrNull();
        if (reference == null || exact) {
            return null;
        }
        String ref = "refs/heads/" + reference;
        if (tryGit(project, "show-ref", "--verify", "--quiet", "--", ref).getResult().get().getExitValue() != 0) {
            throw new GradleException("referenceBranch must name an existing local branch under refs/heads/: '" + reference + "'.");
        }
        if (!gitLines(project, "rev-list", "--first-parent", ref, "--").contains(head)) {
            throw new GradleException("HEAD is not on the first-parent history of referenceBranch '" + reference + "'.");
        }
        return reference;
    }

    private String namedCheckout(Project project) {
        ExecOutput output = tryGit(project, "symbolic-ref", "--quiet", "HEAD");
        int status = output.getResult().get().getExitValue();
        if (status == 0) {
            return output.getStandardOutput().getAsText().get().trim().substring("refs/heads/".length());
        }
        if (status != 1) {
            throw new GradleException("Git symbolic-ref failed while determining the checkout branch.");
        }
        return null;
    }

    private void validateReferenceBranch(Project project, String branch) {
        String reference = project.getProviders().gradleProperty("referenceBranch").getOrNull();
        if (reference != null && !reference.equals(branch)) {
            throw new GradleException("referenceBranch '" + reference + "' conflicts with checked-out branch '" + branch + "'.");
        }
    }

    private List<String> mergeBases(Project project, String line) {
        ExecOutput output = tryGit(project, "merge-base", "--all", "refs/heads/" + line, "HEAD");
        int exitCode = output.getResult().get().getExitValue();
        String standardOutput = output.getStandardOutput().getAsText().get().trim();
        if (exitCode == 1 && standardOutput.isEmpty()) {
            return List.of();
        }
        if (exitCode != 0) {
            throw new GradleException("Git merge-base failed while resolving local line '" + line + "'.");
        }
        return standardOutput.isEmpty() ? List.of() : standardOutput.lines().toList();
    }

    private ExecOutput tryGit(Project project, String... arguments) {
        List<String> commandLine = new ArrayList<>();
        commandLine.add("git");
        commandLine.addAll(Arrays.asList(arguments));

        return project.getProviders().exec(spec -> {
            spec.setWorkingDir(project.getRootDir());
            spec.environment("GIT_NO_LAZY_FETCH", "1");
            spec.environment("GIT_ALLOW_PROTOCOL", "");
            spec.commandLine(commandLine);
            spec.setIgnoreExitValue(true);
        });
    }

    private String git(Project project, String... arguments) {
        ExecOutput output = tryGit(project, arguments);
        if (output.getResult().get().getExitValue() != 0) {
            throw new GradleException("Git " + arguments[0] + " failed while reading version history.");
        }
        return output.getStandardOutput().getAsText().get().trim();
    }

    private record ForkPoint(String line, int distance) {
    }
}
