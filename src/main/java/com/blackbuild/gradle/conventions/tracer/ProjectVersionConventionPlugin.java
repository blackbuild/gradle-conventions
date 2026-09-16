package com.blackbuild.gradle.conventions.tracer;

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.process.ExecOutput;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ProjectVersionConventionPlugin implements Plugin<Project> {

    private static final Pattern FINAL_TAG = Pattern.compile("^v(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)$");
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

        String branch = currentBranch(project);
        String version;
        if (branch.equals("main") || RELEASE_BRANCH.matcher(branch).matches()) {
            version = lineVersion(project, branch, head);
        } else {
            version = featureVersion(project, branch, head);
        }

        project.allprojects(candidate -> candidate.setVersion(version));
    }

    private String lineVersion(Project project, String line, String head) {
        String nearestFinalTagOrHead = nearestFinalTagOrCommit(project, "HEAD");
        String versionCore = versionCore(line, nearestFinalTagOrHead);
        String distance = FINAL_TAG.matcher(nearestFinalTagOrHead).matches()
            ? git(project, "rev-list", "--first-parent", "--count", nearestFinalTagOrHead + "..HEAD")
            : git(project, "rev-list", "--first-parent", "--count", "HEAD");
        return versionCore + "-dev." + distance + "+" + head;
    }

    private String featureVersion(Project project, String branch, String head) {
        String normalizedBranch = normalizeBranch(branch);
        List<String> firstParentPath = gitLines(project, "rev-list", "--first-parent", "HEAD");
        List<ForkPoint> candidates = new ArrayList<>();

        for (String line : gitLines(
            project,
            "for-each-ref",
            "--format=%(refname:short)",
            "refs/heads/main",
            "refs/heads/release/"
        )) {
            for (String mergeBase : mergeBases(project, line)) {
                int distance = firstParentPath.indexOf(mergeBase);
                if (distance >= 0) {
                    candidates.add(new ForkPoint(line, mergeBase, distance));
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
        String nearestFinalTagOrCommit = nearestFinalTagOrCommit(project, forkPoint.commit());
        return versionCore(forkPoint.line(), nearestFinalTagOrCommit)
            + "-dev."
            + normalizedBranch
            + "."
            + forkPoint.distance()
            + "+"
            + head;
    }

    private String versionCore(String line, String nearestFinalTagOrHead) {
        Matcher finalTag = FINAL_TAG.matcher(nearestFinalTagOrHead);
        if (!finalTag.matches()) {
            if (!line.equals("main")) {
                throw new GradleException("Release line '" + line + "' has no canonical final tag at its fork point.");
            }
            return "0.1.0";
        }

        if (line.equals("main")) {
            return finalTag.group(1) + "." + (Integer.parseInt(finalTag.group(2)) + 1) + ".0";
        }

        Matcher releaseBranch = RELEASE_BRANCH.matcher(line);
        if (!releaseBranch.matches()
            || !releaseBranch.group(1).equals(finalTag.group(1))
            || !releaseBranch.group(2).equals(finalTag.group(2))) {
            throw new GradleException(
                "Release line '" + line + "' does not match final tag '" + nearestFinalTagOrHead + "' at its fork point."
            );
        }
        return finalTag.group(1) + "." + finalTag.group(2) + "." + (Integer.parseInt(finalTag.group(3)) + 1);
    }

    private String nearestFinalTagOrCommit(Project project, String start) {
        List<String> firstParentPath = gitLines(project, "rev-list", "--first-parent", start);
        String nearest = start;
        int nearestDistance = Integer.MAX_VALUE;

        for (String tag : gitLines(project, "tag", "--list")) {
            if (!FINAL_TAG.matcher(tag).matches()) {
                continue;
            }
            String tagCommit = git(project, "rev-list", "--max-count=1", tag);
            int distance = firstParentPath.indexOf(tagCommit);
            if (distance >= 0 && distance < nearestDistance) {
                nearest = tag;
                nearestDistance = distance;
            }
        }
        return nearest;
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

    private String currentBranch(Project project) {
        ExecOutput output = tryGit(project, "symbolic-ref", "--short", "HEAD");
        if (output.getResult().get().getExitValue() != 0) {
            throw new GradleException(
                "Cannot calculate project version from a detached HEAD. "
                    + "Check out a named branch before running Gradle."
            );
        }
        return output.getStandardOutput().getAsText().get().trim();
    }

    private List<String> mergeBases(Project project, String line) {
        ExecOutput output = tryGit(project, "merge-base", "--all", line, "HEAD");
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
            spec.commandLine(commandLine);
            spec.setIgnoreExitValue(true);
        });
    }

    private String git(Project project, String... arguments) {
        ExecOutput output = tryGit(project, arguments);
        output.getResult().get().assertNormalExitValue();
        return output.getStandardOutput().getAsText().get().trim();
    }

    private record ForkPoint(String line, String commit, int distance) {
    }
}
