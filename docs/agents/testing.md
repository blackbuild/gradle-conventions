# Testing binary convention plugins

Binary plugin behaviour is established fixture-first.

1. Write a Gradle TestKit functional fixture that applies the plugin through its consumer-facing plugin ID or supported configuration seam.
2. Assert observable Gradle behaviour: tasks, model, outputs, diagnostics, or compatibility lane as appropriate.
3. Run the narrow functional test while developing, then the repository's applicable verification task before handoff.

Avoid tests that inspect plugin internals, reproduce implementation algorithms in assertions, or silently rely on a developer's credentials, local publishing state, or an adapter checkout. Add unit tests when they efficiently cover isolated logic, but they do not replace the TestKit fixture.

Record the Gradle and Groovy compatibility assumptions in the fixture or its adjacent documentation. Do not claim a compatibility lane that the fixture has not exercised.

## Takt suite verification

Install Java 17 and 21 and use the Gradle 9.7.1 wrapper. Launch the same command with `JAVA_HOME` set to each
JDK. Offline mode assumes the wrapper distribution and dependencies are already cached.

```sh
./gradlew --offline :takt-version:check :takt-version:validatePlugins :takt-ide:check :takt-ide:validatePlugins
```

The version module's `test` and `testOnJava17` tasks launch TestKit with Java 21 and Java 17 respectively.
The IDE module's `test` task uses the JVM running Gradle. Each module has an offline consumer fixture that
resolves its own Gradle-generated marker and implementation from a temporary repository. The test tracer is
private to the version module's TestKit classpath.

The fixtures use the selected Gradle distribution's bundled Groovy. For additional IDE compatibility
investigation, `-PideTestGradle8Home=<installation>` runs the IDE fixture on an installed Gradle 8.14.4.
