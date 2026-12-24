# Takt production admission

Decision brief for Gradle Conventions Hive. The maintainer selected 0.1.1 as the immutable successor
to the incomplete 0.1.0 bootstrap. The release scope is `com.blackbuild.takt.version` and
`com.blackbuild.takt.ide`, under Apache License 2.0. The tracer stays in TestKit.

Consumers use `gradlePluginPortal()`. The release plan requires both plugins' complete, signed Maven
publications on Maven Central to back the Portal's redirect path, plus Portal listing and resolution
evidence. The [0.1.1 release runbook](takt-0.1.1-release.md) records the bootstrap outcome, exact
artifact inventory and separate authorization gates.

The [suite README](../README.md) links to the application instructions for the
[version](../takt-version/README.md) and [IDE preparation](../takt-ide/README.md) plugins.

## Delivered calculator and evidence

[VERSION-9 PR #22](https://github.com/blackbuild/takt/pull/22) merged at
`e33f49e9210321d8da55ebf7ef1570c9842767e2`. [Design issue #8](https://github.com/blackbuild/takt/issues/8)
is closed. [Gradle 9 migration-readiness issue #4](https://github.com/blackbuild/takt/issues/4) is open and
governs adapter readiness. The [lifecycle record](version-plugin-lifecycle.md) gives the implemented rules and
supersedes earlier task and input proposals in [ADR 0003](adr/0003-credentials-free-project-version-convention.md).

- During application, the root-applied plugin assigns one `project.version` to the root and all subprojects. The
  [primary branch property](version-plugin-lifecycle.md#selecting-the-primary-branch) defaults to `main`. Local Git first-parent
  history, branch context, stage anchors, and release tags select the identity. Dirty trees get a development
  identity. An eligible clean tagged checkout can rebuild detached. Untagged detached builds require a validated
  local `referenceBranch`. Incomplete or invalid Git inputs fail closed.
- The Gradle interface includes `printVersion --quiet`, local `canRelease --quiet` with optional `version.stage`,
  and the root `versionPolicy` extension. `requireMainRc` defaults to true on the configured primary branch and
  `requireMaintenanceRc` defaults to false. An adapter can call
  `versionPolicy.buildFinal(commit, line, version)` once during root configuration, after setting policy and before
  consuming the final version. Both final selection and preflight
  revalidate local evidence and reject dirty state. `canRelease` success describes a local proposal.
- PR #22 records Gradle 9.7.1 TestKit results on JDK 17 and 21, Java 17 bytecode, and passing offline checks and
  `validatePlugins`. Its Git audit verifies the read-only command allowlist, zero Git transports, unchanged Git
  and source state, and no sentinel credential exposure. Model and source checks cover the absence of release or
  resolution wiring. Cache fixtures prove reuse, invalidation on relevant Git changes, and fresh dirty checks.
  These results were obtained through the original test harness. A separate local fixture exercises the production
  resolution path.

## Packaging and plugin interfaces

The [version module](../takt-version/build.gradle) and [IDE module](../takt-ide/build.gradle) use Plugin Publish 2.2.1.
Each declares its own Portal listing and uses Gradle-generated marker and implementation publications.
The non-published root applies the version plugin for ordinary builds. The root and both modules use the
[local build convention](../buildSrc/src/main/groovy/takt.build-conventions.gradle) for group
`com.blackbuild.takt` and explicit bootstrap release versions.
Both modules follow the suite release cadence.
The implementation, source, and Javadoc JARs include the Apache 2.0 license, and all four POMs declare it.
Both Portal listings and the implementation and marker POMs point to the canonical
[Takt repository](https://github.com/blackbuild/takt) for project and source links.

The IDE plugin provides the root-only `prepareIde` task for attaching IDE setup work. Each public plugin can
be resolved and applied independently.
The [tracer descriptor](../takt-version/src/test/plugin-resources/META-INF/gradle-plugins/com.blackbuild.takt.tracer.properties)
and implementation are available only in the test build.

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
| GitHub repository | `blackbuild/takt` |
| Version implementation artifact | `com.blackbuild.takt:takt-version:<suite-version>` |
| IDE implementation artifact | `com.blackbuild.takt:takt-ide:<suite-version>` |
| Java package prefix | `com.blackbuild.takt` |
| Gradle plugin ID prefix | `com.blackbuild.takt.` |
| Production version plugin ID | `com.blackbuild.takt.version` |
| Production version plugin marker | `com.blackbuild.takt.version:com.blackbuild.takt.version.gradle.plugin:<suite-version>` |
| IDE plugin ID | `com.blackbuild.takt.ide` |
| IDE plugin marker | `com.blackbuild.takt.ide:com.blackbuild.takt.ide.gradle.plugin:<suite-version>` |

The accepted name applies to the whole suite.
[ADR 0001](adr/0001-publish-shared-gradle-convention-plugins.md) and ADR 0003 record the basis for suite placement.
The maintainer renamed the GitHub repository to `blackbuild/takt`. The issue and PR links record historical evidence.

Before publication, confirm operator rights and unused 0.1.1 identities in both registries.
Before adoption, check for adapter task and extension collisions and competing version assignment.

## Local production marker evidence

The root-plus-child TestKit fixture applies `com.blackbuild.takt.version` at the build's local version through
a temporary file-backed Maven layout. It copies the Gradle-generated POMs and actual JAR into that layout.
It first verifies missing-marker failure, then resolves the JAR via the marker and checks the committed root,
child, and `printVersion` values. It supplies no TestKit classpath, composite build, or resolution override.
The Java 17 and Java 21 test lanes both run this fixture offline.

The IDE TestKit fixtures stage the generated IDE marker, implementation POM, and JAR in a separate temporary
repository and apply the IDE plugin by ID at the suite version. That repository contains only the IDE publication.
See the [contributor testing guide](agents/testing.md) for running the fixture lanes.

## Publication signing

Both modules apply Gradle Signing. The Portal upload uses the same signed implementation bytes as the
Central bundle. The [release convention](../buildSrc/src/main/groovy/takt.release.gradle) configures
the local Maven repository and pre-upload verification. The
[release runbook](takt-0.1.1-release.md#3-freeze-the-signed-final-payload) defines the external signing
setup and the manifest required across both channels.

## First-adopter handoff

Pin the exact separately authorized release version through the owner-approved plugin repository once it is
resolvable. Ask the owner to supply wrapper/JDK readiness, compatible local Git checkout and refs, version and
archive/publication-metadata parity, any collisions with existing build logic, and a rollback by reverting the
adapter change. ADR 0003 names candidates and their migration constraints. The smallest proof is one
owner-selected version-assignment integration. Applying it in an adapter requires that repository's separate decision.

## Decisions and authority still open

| Owner | Prerequisite |
| --- | --- |
| Takt maintainer | Approve the exact qualified source and manifest, Central upload and publication, Portal delivery, and stage, RC and final tag actions. |
| Engineering Baseline | Own shared release choreography, authorization and credential policy, versioned documentation and Central-resilience policy. |
| Owning release operators | Verify Central namespace and account rights, Plugin Portal ownership and submission state, and registry uniqueness. Supply external signing and service credentials and obtain public resolve-back evidence. |
| Individual adapter owners | Choose whether and when to adopt. Own local readiness, configuration, workflows, credentials, signing, registries, release guards, rollout and rollback. |

Local verification runs without credentials or signature generation. Publication, workflow changes,
release or tag mutation, and adopter rollout require separate authority. The
[repository context](../CONTEXT.md) and [implementation plan](version-plugin-implementation-plan.md) govern scope.
