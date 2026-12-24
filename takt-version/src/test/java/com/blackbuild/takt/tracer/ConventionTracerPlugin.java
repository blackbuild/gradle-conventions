// SPDX-License-Identifier: Apache-2.0

package com.blackbuild.takt.tracer;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.language.base.plugins.LifecycleBasePlugin;

public final class ConventionTracerPlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        project.getTasks().register("verifyConventionTracer", ConventionTracerTask.class, task -> {
            task.setGroup(LifecycleBasePlugin.VERIFICATION_GROUP);
            task.setDescription("Writes the Takt tracer marker.");
            task.getMarkerFile().convention(
                project.getLayout().getBuildDirectory().file("conventions-tracer/marker.txt")
            );
        });
    }
}
