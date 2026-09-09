package com.blackbuild.gradle.conventions.tracer;

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ProjectVersionConventionPlugin implements Plugin<Project> {

    private static final Pattern FINAL_TAG = Pattern.compile("^v(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)$");

    @Override
    public void apply(Project project) {
        String branch = git(project, "symbolic-ref", "--short", "HEAD");
        if (!branch.equals("main")) {
            throw new GradleException("The project-version tracer supports only the named main branch.");
        }

        String nearestFinalTagOrHead = git(
            project,
            "describe",
            "--first-parent",
            "--tags",
            "--match",
            "v[0-9]*.[0-9]*.[0-9]*",
            "--exclude",
            "*-*",
            "--abbrev=0",
            "--always",
            "HEAD"
        );
        Matcher finalTag = FINAL_TAG.matcher(nearestFinalTagOrHead);
        String versionCore;
        String distance;
        if (finalTag.matches()) {
            versionCore = finalTag.group(1) + "." + (Integer.parseInt(finalTag.group(2)) + 1) + ".0";
            distance = git(project, "rev-list", "--first-parent", "--count", nearestFinalTagOrHead + "..HEAD");
        } else {
            versionCore = "0.1.0";
            distance = git(project, "rev-list", "--first-parent", "--count", "HEAD");
        }
        String head = git(project, "rev-parse", "HEAD").toLowerCase(Locale.ROOT);
        String version = versionCore + "-dev." + distance + "+" + head;

        project.allprojects(candidate -> candidate.setVersion(version));
    }

    private String git(Project project, String... arguments) {
        List<String> commandLine = new ArrayList<>();
        commandLine.add("git");
        commandLine.addAll(Arrays.asList(arguments));

        return project.getProviders().exec(spec -> {
            spec.setWorkingDir(project.getRootDir());
            spec.commandLine(commandLine);
        }).getStandardOutput().getAsText().get().trim();
    }
}
