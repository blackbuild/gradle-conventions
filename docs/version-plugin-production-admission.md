# Takt production admission

Decision brief for Gradle Conventions Hive. The maintainer approved Takt 0.1.0 for
`com.blackbuild.takt.version` and `com.blackbuild.takt.ide`, under Apache License 2.0.
The Gradle Plugin Portal is the sole distribution target. Publication of both plugins requires separate
maintainer authorization. The tracer stays in TestKit. Future convention plugins are outside 0.1.0.

The Portal publishing plugin uses Gradle's Maven Publish plugin to generate marker and implementation
metadata for the Portal upload. A separate Maven deployment is unnecessary. See the
[Gradle Plugin Portal publishing guide](https://plugins.gradle.org/docs/publish-plugin).

The [README](../README.md) opening description is the Portal project summary. The version plugin description
explains that it calculates a shared Gradle project version from local Git history.

## Delivered calculator and evidence

[VERSION-9 PR #22](https://github.com/blackbuild/gradle-conventions/pull/22) merged at
`e33f49e9210321d8da55ebf7ef1570c9842767e2`. [Design issue #8](https://github.com/blackbuild/gradle-conventions/issues/8)
is closed. [Gradle 9 migration-readiness issue #4](https://github.com/blackbuild/gradle-conventions/issues/4) is open and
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

## 0.1.0 packaging and plugin interfaces

The [root project](../build.gradle) and [IDE module](../takt-ide/build.gradle) both use Plugin Publish 2.2.1.
Each declares its own Portal listing and uses Gradle-generated marker and implementation publications.
The suite shares group `com.blackbuild.takt`, version `0.1.0`, and a release cadence.
The implementation, source, and Javadoc JARs include the Apache 2.0 license, and all four POMs declare it.
The project and source links use the current GitHub repository pending separate rename authority.

The IDE plugin provides the root-only `prepareIde` task for attaching IDE setup work. Each public plugin can
be resolved and applied independently.
The [tracer descriptor](../src/test/plugin-resources/META-INF/gradle-plugins/com.blackbuild.takt.tracer.properties)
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
| GitHub repository target | `blackbuild/takt` |
| Version implementation artifact | `com.blackbuild.takt:takt:<suite-version>` |
| IDE implementation artifact | `com.blackbuild.takt:takt-ide:<suite-version>` |
| Java package prefix | `com.blackbuild.takt` |
| Gradle plugin ID prefix | `com.blackbuild.takt.` |
| Production version plugin ID | `com.blackbuild.takt.version` |
| Production version plugin marker | `com.blackbuild.takt.version:com.blackbuild.takt.version.gradle.plugin:<suite-version>` |
| IDE plugin ID | `com.blackbuild.takt.ide` |
| IDE plugin marker | `com.blackbuild.takt.ide:com.blackbuild.takt.ide.gradle.plugin:<suite-version>` |

The accepted name applies to the whole suite.
[ADR 0001](adr/0001-publish-shared-gradle-convention-plugins.md) and ADR 0003 record the basis for suite placement.
The GitHub repository rename requires separate delivery authority. Existing issue and PR links record historical evidence.

Before publication, confirm control of both plugin IDs and their marker and implementation coordinates on the
Gradle Plugin Portal and check that 0.1.0 is available for both. Before adoption, check for adapter task and
extension collisions and competing version assignment.

## Local production marker evidence

The root-plus-child TestKit fixture applies `com.blackbuild.takt.version` at the build's local version through
a temporary file-backed Maven layout. It copies the Gradle-generated POMs and actual JAR into that layout.
It first verifies missing-marker failure, then resolves the JAR via the marker and checks the committed root,
child, and `printVersion` values. It supplies no TestKit classpath, composite build, or resolution override.
The Java 17 and Java 21 test lanes both run this fixture offline.

The IDE TestKit fixtures stage the generated IDE marker, implementation POM, and JAR in a separate temporary
repository and apply the IDE plugin by ID at the suite version. That repository contains only the IDE publication.
The fixture scripts use the selected Gradle distribution's bundled Groovy. The repository wrapper uses
Gradle 9.7.1. The IDE fixtures can also run with Gradle 8.14.4 via `-PideTestGradle8Home`.

For credential-free producer verification, use the dry task graph
`./gradlew --offline --dry-run :publishPlugins :takt-ide:publishPlugins` and inspect the generated artifacts.
Plugin Publish 2.2.1 requires publishing keys for its `--validate-only` mode.

## First-adopter handoff

Pin the exact separately authorized release version through the owner-approved plugin repository once it is
resolvable. Ask the owner to supply wrapper/JDK readiness, compatible local Git checkout and refs, version and
archive/publication-metadata parity, any collisions with existing build logic, and a rollback by reverting the
adapter change. ADR 0003 names candidates and their migration constraints. The smallest proof is one
owner-selected version-assignment integration. Applying it in an adapter requires that repository's separate decision.

## Decisions and authority still open

| Owner | Prerequisite |
| --- | --- |
| Takt maintainer | Review local marker and artifact evidence and separately authorize Portal publication of Takt 0.1.0 through its owning release process. |
| Engineering Baseline | Own shared release choreography, authorization and credential policy, versioned documentation and Central-resilience policy. |
| Owning release operators | Obtain explicit authority to publish to the Gradle Plugin Portal. Credential and signing arrangements and the release workflow remain separate release work under the shared policy. |
| Individual adapter owners | Choose whether and when to adopt. Own local readiness, configuration, workflows, credentials, signing, registries, release guards, rollout and rollback. |

This brief and the local fixture exclude publication, Portal or Central uploads, credentials,
signing, workflow changes, release or tag mutation, and adopter rollout. The
[repository context](../CONTEXT.md) and [implementation plan](version-plugin-implementation-plan.md) govern scope.
