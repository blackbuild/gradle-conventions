# Takt IDE Preparation

Takt IDE provides a single, root-level task to collect IDE-specific tasks from various other plugins. For example, KlumAST provides a `generateIdeResources` task to generate IDE mirrors for the DSL model, providing code completion and navigation support in the IDE. Other tasks can generate gdsl-files or JSON-schema files and their linking out of source code. Instead of needing to remember all those tasks, Takt aware plugins can either link them automatically, or a user can link them manually to `prepareIde`.

This is especially useful when combined with file-watching capabilities of either the IDE or Gradle's `--continuous` mode, keeping the IDE up to date with the model without manual intervention.

## Usage

Apply the plugin in the root build script with a publicly verified release version. The
[release runbook](../docs/takt-0.1.1-release.md) records the availability gate for 0.1.1.

```groovy
plugins {
    id 'com.blackbuild.takt.ide' version '<verified Takt version>'
}

tasks.named('prepareIde') {
    dependsOn(tasks.named('generateIdeResources'))
}
```

Replace `generateIdeResources` with a task registered by your build. Attach any other setup tasks for IDE use the
same way, then run `./gradlew :prepareIde`. The plugin registers an empty root task and leaves ordinary build
and check tasks independent of it.
