package com.blackbuild.gradle.conventions.tracer;

import org.gradle.api.provider.Property;

public abstract class VersionPolicy {

    public abstract Property<Boolean> getRequireMainRc();

    public abstract Property<Boolean> getRequireMaintenanceRc();
}
