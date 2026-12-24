// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.ide;

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;

public final class PrepareIdePlugin implements Plugin<Project> {

    private static final String PLUGIN_ID = "com.blackbuild.takt.ide";
    private static final String TASK_NAME = "prepareIde";

    @Override
    public void apply(Project project) {
        if (project.getParent() != null) {
            throw new GradleException("Apply " + PLUGIN_ID + " to the root project only. "
                + "It was applied to " + project.getPath() + ".");
        }

        var tasks = project.getTasks();
        if (tasks.getNames().contains(TASK_NAME)) {
            throw new GradleException("Cannot apply " + PLUGIN_ID + " because :prepareIde is already registered. "
                + "Remove or rename the existing task, then attach its producers to :prepareIde with dependsOn.");
        }

        tasks.register(TASK_NAME, task -> {
            task.setGroup("IDE");
            task.setDescription("Runs the configured IDE preparation tasks.");
        });
    }
}
