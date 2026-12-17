package com.blackbuild.gradle.conventions.tracer;

import org.gradle.api.provider.Property;

public abstract class VersionPolicy {

    FinalBuild finalBuild;

    /** Selects the final version for the expected checkout after a fresh local final preflight. */
    public void buildFinal(String commit, String line, String version) {
        finalBuild.select(commit, line, version);
    }

    public abstract Property<Boolean> getRequireMainRc();

    public abstract Property<Boolean> getRequireMaintenanceRc();

    interface FinalBuild {
        void select(String commit, String line, String version);
    }
}
