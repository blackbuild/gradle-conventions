# Takt IDE Preparation

Apply the plugin in the root build script. This example uses the first planned Plugin Portal version.

```groovy
plugins {
    id 'com.blackbuild.takt.ide' version '0.1.0'
}

tasks.named('prepareIde') {
    dependsOn(tasks.named('generateIdeResources'))
}
```

Replace `generateIdeResources` with a task registered by your build. Attach any other setup tasks for IDE use the
same way, then run `./gradlew :prepareIde`. The plugin registers an empty root task and leaves ordinary build
and check tasks independent of it.
