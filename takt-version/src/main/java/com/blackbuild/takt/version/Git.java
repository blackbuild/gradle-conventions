// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.version;

import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.process.ExecOutput;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Git {

    static final String HEADS = "refs/heads/";

    private Git() {
    }

    static String namedCheckout(Project project, boolean direct) {
        ExecOutput output = direct
            ? tryGit(project, "symbolic-ref", "--quiet", "--no-recurse", "HEAD")
            : tryGit(project, "symbolic-ref", "--quiet", "HEAD");
        int status = output.getResult().get().getExitValue();
        if (status == 0) {
            String ref = output.getStandardOutput().getAsText().get().trim();
            if (!ref.startsWith(HEADS)) {
                throw new GradleException("Git HEAD must point to a branch under refs/heads/ or be detached.");
            }
            return ref.substring(HEADS.length());
        }
        if (status != 1) {
            throw new GradleException("Git symbolic-ref failed while determining the checkout branch.");
        }
        return null;
    }

    static boolean isLiteralBranch(Project project, String branch) {
        return !branch.isEmpty() && !branch.startsWith("refs/") && !branch.startsWith("-")
            && !branch.equals("HEAD") && !branch.equals("@")
            && branch.chars().noneMatch(c -> c < 0x20 || c == 0x7f || Character.isWhitespace(c) || Character.isSpaceChar(c))
            && tryGit(project, "check-ref-format", HEADS + branch).getResult().get().getExitValue() == 0;
    }

    static ExecOutput tryGit(Project project, String... arguments) {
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

    static String git(Project project, String... arguments) {
        ExecOutput output = tryGit(project, arguments);
        if (output.getResult().get().getExitValue() != 0) {
            throw new GradleException("Git " + arguments[0] + " failed while reading version history.");
        }
        return output.getStandardOutput().getAsText().get().trim();
    }

    static List<String> gitLines(Project project, String... arguments) {
        String output = git(project, arguments);
        return output.isEmpty() ? List.of() : output.lines().toList();
    }

    static List<Ref> refs(Project project, String... patterns) {
        var arguments = new ArrayList<>(List.of("for-each-ref",
            "--format=%(refname)%09%(symref)%09%(objecttype)%09%(objectname)"));
        arguments.addAll(List.of(patterns));
        return gitLines(project, arguments.toArray(String[]::new)).stream().map(row -> {
            String[] fields = row.split("\t", -1);
            return new Ref(fields[0], !fields[1].isEmpty(), fields[2].equals("commit"), fields[3]);
        }).toList();
    }

    record Ref(String name, boolean symbolic, boolean pointsToCommit, String tip) {
    }
}
