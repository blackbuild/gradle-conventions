# Testing binary convention plugins

Binary plugin behaviour is established fixture-first.

1. Write a Gradle TestKit functional fixture that applies the plugin through its consumer-facing plugin ID or supported configuration seam.
2. Assert observable Gradle behaviour: tasks, model, outputs, diagnostics, or compatibility lane as appropriate.
3. Run the narrow functional test while developing, then the repository's applicable verification task before handoff.

Avoid tests that inspect plugin internals, reproduce implementation algorithms in assertions, or silently rely on a developer's credentials, local publishing state, or an adapter checkout. Add unit tests when they efficiently cover isolated logic, but they do not replace the TestKit fixture.

Record the Gradle and Groovy compatibility assumptions in the fixture or its adjacent documentation. Do not claim a compatibility lane that the fixture has not exercised.
