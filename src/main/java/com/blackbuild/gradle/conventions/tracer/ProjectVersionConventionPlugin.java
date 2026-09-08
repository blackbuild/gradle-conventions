package com.blackbuild.gradle.conventions.tracer;

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class ProjectVersionConventionPlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        String branch = git(project, "symbolic-ref", "--short", "HEAD");
        if (!branch.equals("main")) {
            throw new GradleException("The project-version tracer supports only the named main branch.");
        }

        String distance = git(project, "rev-list", "--first-parent", "--count", "HEAD");
        String head = git(project, "rev-parse", "HEAD").toLowerCase(Locale.ROOT);
        String version = "0.1.0-dev." + distance + "+" + head;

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
