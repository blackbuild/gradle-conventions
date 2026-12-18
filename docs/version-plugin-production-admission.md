# Version convention production admission

Decision brief for Gradle Conventions Hive, 2026-12-17. The maintainer selected Takt for the suite.
The Gradle Plugin Portal is the sole selected distribution target. The first suite release version and
publication authority remain open. The maintainer selected Apache License 2.0 for Takt.

The Portal publishing plugin uses Gradle's Maven Publish plugin to generate marker and implementation
metadata for the Portal upload. A separate Maven deployment is unnecessary. See the
[Gradle Plugin Portal publishing guide](https://plugins.gradle.org/docs/publish-plugin).

Use the [README](../README.md) opening description for the Portal project summary. Describe the version plugin
itself as calculating a shared Gradle project version from local Git history.

## Delivered calculator and evidence

[VERSION-9 PR #22](https://github.com/blackbuild/gradle-conventions/pull/22) merged at
`e33f49e9210321d8da55ebf7ef1570c9842767e2`. [Design issue #8](https://github.com/blackbuild/gradle-conventions/issues/8)
is closed. [Gradle 9 migration-readiness issue #4](https://github.com/blackbuild/gradle-conventions/issues/4) is open and
governs adapter readiness. The [lifecycle record](version-plugin-lifecycle.md) gives the implemented rules and
supersedes earlier task and input proposals in [ADR 0003](adr/0003-credentials-free-project-version-convention.md).

- The root-applied plugin assigns one `project.version` to the root and all subprojects. Local Git first-parent
  history, branch context, stage anchors, and release tags select the identity. Dirty trees get a development
  identity. An eligible clean tagged checkout can rebuild detached. Untagged detached builds require a validated
  local `referenceBranch`. Incomplete or invalid Git inputs fail closed.
- The Gradle interface includes `printVersion --quiet`, local `canRelease --quiet` with optional `version.stage`,
  and the root `versionPolicy` extension. `requireMainRc` defaults to true and `requireMaintenanceRc` to false. An adapter can call
  `versionPolicy.buildFinal(commit, line, version)` once during root configuration, after setting policy and before
  consuming the final version. Both final selection and preflight
  revalidate local evidence and reject dirty state. `canRelease` success describes a local proposal.
- PR #22 records Gradle 9.7.1 TestKit results on JDK 17 and 21, Java 17 bytecode, and passing offline checks and
  `validatePlugins`. Its Git audit verifies the read-only command allowlist, zero Git transports, unchanged Git
  and source state, and no sentinel credential exposure. Model and source checks cover the absence of release or
  resolution wiring. Cache fixtures prove reuse, invalidation on relevant Git changes, and fresh dirty checks.
  These results were obtained through the test harness. The proposed production resolution path needs its own proof.

## Current packaging and proposed stable interface

The [single-project build](../settings.gradle) is named `takt`. Its [build script](../build.gradle)
applies `java-gradle-plugin`, sets group `com.blackbuild.takt` and version `0.0.0-SNAPSHOT`,
and uses Maven Central for the build's test dependencies. The Gradle plugin declaration generates the production
JAR descriptor for `com.blackbuild.takt.version`, implemented by
`com.blackbuild.takt.version.ProjectVersionConventionPlugin`. The calculator TestKit fixtures apply that ID.
The [tracer descriptor](../src/test/plugin-resources/META-INF/gradle-plugins/com.blackbuild.takt.tracer.properties)
is added only to TestKit's classpath by `pluginUnderTestMetadata`. Portal configuration and the generated
marker POM remain pending. The offline qualification cache needs
`com.gradle.plugin-publish:com.gradle.plugin-publish.gradle.plugin:2.2.1` and its dependencies before
the Portal tooling can be qualified with Gradle 9.7.1.

Keep one deep version module in the Takt project and release lifecycle. Its depth comes
from hiding Git observation and lifecycle-rule complexity behind root application, a shared version value, and
two local queries plus the narrowly scoped policy extension. The calculator and policy implementation use
`com.blackbuild.takt.version`. The JAR descriptor `META-INF/gradle-plugins/<id>.properties` names the implementation class. The Maven marker
`<id>:<id>.gradle.plugin:<suite-version>` points to the exact implementation coordinate. Document the extension's
supported DSL members and ordering, with Java classes, Git readers, and internal state kept outside the consumer
interface. [Gradle plugin marker documentation](https://docs.gradle.org/current/userguide/plugins_intermediate.html#sec:plugin_markers)

## Accepted Takt identity

| Surface | Accepted name |
| --- | --- |
| Suite and public description | Takt, described as Takt for Gradle |
| GitHub repository target | `blackbuild/takt` |
| Suite implementation artifact | `com.blackbuild.takt:takt:<suite-version>` |
| Java package prefix | `com.blackbuild.takt` |
| Gradle plugin ID prefix | `com.blackbuild.takt.` |
| Production version plugin ID | `com.blackbuild.takt.version` |
| Production version plugin marker | `com.blackbuild.takt.version:com.blackbuild.takt.version.gradle.plugin:<suite-version>` |

The accepted name applies to the whole suite, with one artifact and one release cadence.
[ADR 0001](adr/0001-publish-shared-gradle-convention-plugins.md) and ADR 0003 record the basis for suite placement.
The GitHub repository rename requires separate delivery authority. Existing issue and PR links record historical evidence.

Before publication, confirm control of the plugin namespace, marker coordinate and implementation group and artifact
in the intended distribution route. Check the first release version for prior use and, before adoption,
check for adapter task and extension collisions and competing version assignment. The tracer stays internal. The
artifact fixture should allow only the production version plugin's external marker and detect an accidental tracer marker.

## Next technical admission

1. **Production marker fixture.** Start red with a separate root-plus-child Gradle TestKit consumer using
   `plugins { id 'com.blackbuild.takt.version' version '<exact-version>' }`. Point its `pluginManagement` only at a temporary
   file-backed Maven layout. Resolve the real production JAR through its marker POM, without TestKit classpath
   injection, a composite build, or resolution overrides. Prove the same committed root, child and `printVersion`
   values on the existing Gradle 9.7.1 JDK 17 and 21 lanes. Prove a missing marker fails resolution, keep the full
   calculator suite green, and run `validatePlugins`.
2. **Immutable artifact evidence.** Build the actual suite JAR through its normal Gradle entry point with a fixed
   pre-1.0 fixture version. Generate metadata for that JAR and stage the same bytes in the fixture's temporary
   layout. Use fixture-only metadata generation and staging, with no publishing task or production publisher.
   Verify that the marker POM targets the exact suite coordinate. Record source SHA, marker and implementation
   coordinates, JAR and metadata SHA-256 digests, descriptor target, and clean consumer resolve results.
   Keep the evidence tied to those bytes, and assign new versions to replacement release bytes. The local
   layout reserves no remote identity. The public release number remains a maintainer decision.
3. **First-adopter handoff, separately authorized.** Pin the exact separately authorized release version
   through the owner-approved plugin repository once it is resolvable. Ask the owner to supply wrapper/JDK readiness,
   compatible local Git checkout and refs, version and archive/publication-metadata parity, any collisions with
   existing build logic, and a rollback by reverting the adapter change. ADR 0003 names candidates and their
   migration constraints. The smallest proof is one owner-selected version-assignment integration.
   Applying it in an adapter requires that repository's separate decision.

## Decisions and authority still open

| Owner | Prerequisite |
| --- | --- |
| Takt maintainer | Admit the production marker and approve the exact first suite version and compatibility promise. Own local marker and artifact evidence. Separately authorize delivery of the suite's own release through its owning release process. |
| Engineering Baseline | Own shared release choreography, authorization and credential policy, versioned documentation and Central-resilience policy. |
| Owning release operators | Obtain explicit publication authority and choose the registry, credential and signing arrangements, release workflow, and any Central-resilience operations under the shared policy. This is separate release work outside calculator admission. |
| Individual adapter owners | Choose whether and when to adopt. Own local readiness, configuration, workflows, credentials, signing, registries, release guards, rollout and rollback. |

This brief and the proposed local fixture exclude publication, Plugin Portal and Central interactions, credentials,
signing, workflow changes, release or tag mutation, and adopter rollout. The
[repository context](../CONTEXT.md) and [implementation plan](version-plugin-implementation-plan.md) govern scope.
