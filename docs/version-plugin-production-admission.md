# Version convention production admission

Decision brief for Gradle Conventions Hive, 2026-12-17. Maintainer approval is pending for the public identity,
distribution route, and first suite release version.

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

The [single-project build](../settings.gradle) is named `gradle-conventions`. Its [build script](../build.gradle)
applies `java-gradle-plugin`, sets group `com.blackbuild.gradle.conventions` and version `0.0.0-SNAPSHOT`,
and uses Maven Central for the build's test dependencies. The only Gradle plugin declaration generates the
descriptor for `com.blackbuild.gradle-conventions.tracer`, implemented by `ConventionTracerPlugin`.
The calculator's [test-only descriptor](../src/test/plugin-resources/META-INF/gradle-plugins/com.blackbuild.gradle-conventions.test.project-version.properties)
is added by `pluginUnderTestMetadata` for TestKit's `withPluginClasspath()`. Its ID is
`com.blackbuild.gradle-conventions.test.project-version` and its target is
`com.blackbuild.gradle.conventions.tracer.ProjectVersionConventionPlugin`. The build has no publishing plugin,
production calculator descriptor, or Maven plugin marker.

Keep one deep version module in the existing Gradle Conventions project and release lifecycle. Its depth comes
from hiding Git observation and lifecycle-rule complexity behind root application, a shared version value, and
two local queries plus the narrowly scoped policy extension. Use `com.blackbuild.gradle.conventions.version`
for the calculator and policy implementation when admitting the production declaration. The JAR descriptor
`META-INF/gradle-plugins/<id>.properties` names the implementation class. The Maven marker
`<id>:<id>.gradle.plugin:<suite-version>` points to the exact implementation coordinate. Document the extension's
supported DSL members and ordering, with Java classes, Git readers, and internal state kept outside the consumer
interface. [Gradle plugin marker documentation](https://docs.gradle.org/current/userguide/plugins_intermediate.html#sec:plugin_markers)

## Identity options

| Candidate plugin ID | Implementation coordinate | Compatibility and collision considerations |
| --- | --- | --- |
| `com.blackbuild.gradle-conventions.project-version` | `com.blackbuild.gradle.conventions:gradle-conventions:<suite-version>` | Matches the existing tracer family and test ID vocabulary. Reuses the current group, project and suite cadence. Check ownership and collisions for the hyphenated plugin namespace and the suite coordinate. |
| `com.blackbuild.gradle.conventions.project-version` | `com.blackbuild.gradle.conventions:gradle-conventions:<suite-version>` | Aligns the plugin namespace with the Maven group and Java namespace. Introduces a second plugin prefix alongside the tracer. Verify control of the dotted namespace and the same suite coordinate. |
| `com.blackbuild.gradle-conventions.project-version` | `com.blackbuild.gradle.conventions:gradle-conventions-project-version:<suite-version>` | A dedicated implementation artifact could isolate the tracer but adds a module and coordinate to maintain. Check the same marker namespace and the additional artifact name. Keep a single suite version even with separate artifacts. |

Recommend the first pair for maintainer selection. It matches the existing build and ID family and preserves
the single suite release model in [ADR 0001](adr/0001-publish-shared-gradle-convention-plugins.md) and ADR 0003.
Before approval, confirm control of the plugin namespace, marker coordinate and implementation group/artifact in
the intended distribution route. Check the exact first version for prior use and existing in-JAR descriptors,
plus clashes with adapter task/extension names and competing version assignment. A public ID or coordinate change
would require an explicit consumer migration. Keep the existing test-only ID as harness wiring if needed. If the
suite JAR still contains the tracer descriptor, treat it as unsupported and require the artifact evidence to
allowlist only the calculator's external marker. A fixture should detect an accidental tracer marker.

## Next technical admission after identity approval

1. **Production marker fixture.** Start red with a separate root-plus-child Gradle TestKit consumer using
   `plugins { id '<approved-id>' version '<exact-version>' }`. Point its `pluginManagement` only at a temporary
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
| Gradle Conventions maintainer | Approve the public identity, package/descriptor placement, exact first suite version and compatibility promise. Own local marker and artifact evidence. Separately authorize delivery of the suite's own release through its owning release process. |
| Engineering Baseline | Own shared release choreography, authorization and credential policy, versioned documentation and Central-resilience policy. |
| Owning release operators | Obtain explicit publication authority and choose the registry, credential and signing arrangements, release workflow, and any Central-resilience operations under the shared policy. This is separate release work outside calculator admission. |
| Individual adapter owners | Choose whether and when to adopt. Own local readiness, configuration, workflows, credentials, signing, registries, release guards, rollout and rollback. |

This brief and the proposed local fixture exclude publication, Plugin Portal and Central interactions, credentials,
signing, workflow changes, release or tag mutation, and adopter rollout. The
[repository context](../CONTEXT.md) and [implementation plan](version-plugin-implementation-plan.md) govern scope.
