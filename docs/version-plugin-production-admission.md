# Takt production admission

Decision brief for Gradle Conventions Hive. The maintainer approved Takt 0.1.0 for
`com.blackbuild.takt.version` and `com.blackbuild.takt.ide`, under Apache License 2.0.
The Gradle Plugin Portal is the sole distribution target. Publication of both plugins requires separate
maintainer authorization. The tracer stays in TestKit. Future convention plugins are outside 0.1.0.

The Portal publishing plugin uses Gradle's Maven Publish plugin to generate marker and implementation
metadata for the Portal upload. A separate Maven deployment is unnecessary. See the
[Gradle Plugin Portal publishing guide](https://plugins.gradle.org/docs/publish-plugin).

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

## 0.1.0 packaging and plugin interfaces

The [version module](../takt-version/build.gradle) and [IDE module](../takt-ide/build.gradle) use Plugin Publish 2.2.1.
Each declares its own Portal listing and uses Gradle-generated marker and implementation publications.
The non-published [suite root](../build.gradle) supplies group `com.blackbuild.takt` and version `0.1.0`.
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
See the [contributor testing guide](agents/testing.md) for running the fixture lanes.

## Publication signing

Both modules apply Gradle Signing. Plugin Publish 2.2.1 wires Gradle's signing tasks into each module's
`publishPlugins` and includes the generated OpenPGP signatures for the implementation and marker publications
in the Portal upload. Verify the signed artifacts through the Portal after an authorized release.
[Gradle publishing guide](https://docs.gradle.org/current/userguide/publishing_gradle_plugins.html)
and [Plugin Portal signing guide](https://plugins.gradle.org/docs/publish-plugin#signing-plugin).

Run checks, TestKit, archive and metadata tasks, and the Portal dry run with a credential-free Gradle user home
and cached dependencies. The dry run shows the four signing tasks without executing them.

```sh
./gradlew --offline --dry-run :takt-version:publishPlugins :takt-ide:publishPlugins
```

For an authorized release, supply the same environment variables to both modules. Keep their values outside
the checkout. The release operator can inject them with 1Password CLI or a release job's secret store.

| Environment variable | Used for |
| --- | --- |
| `SIGNING_KEY` | ASCII-armored OpenPGP private signing key |
| `SIGNING_PASSWORD` | Passphrase for the signing key |
| `GRADLE_PUBLISH_KEY` | Gradle Plugin Portal API key |
| `GRADLE_PUBLISH_SECRET` | Gradle Plugin Portal API secret |

Supply both signing variables together. When both are unset or empty, Gradle can use its standard OpenPGP
settings from the release operator's external Gradle user home. Executing a signing task or either module's
`publishPlugins` requires a configured signatory. Plugin Publish 2.2.1 requires the Portal credentials for
upload and `--validate-only`. Use `--dry-run` for credential-free inspection.
[Gradle Signing setup](https://docs.gradle.org/current/userguide/signing_plugin.html#sec:signatory_credentials)
and [Plugin Portal credential setup](https://plugins.gradle.org/docs/publish-plugin#local-setup).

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
| Owning release operators | Obtain explicit authority to publish to the Gradle Plugin Portal. Supply the external signing material and Portal publishing credentials for the authorized release under the shared policy. |
| Individual adapter owners | Choose whether and when to adopt. Own local readiness, configuration, workflows, credentials, signing, registries, release guards, rollout and rollback. |

Local verification runs without credentials or signature generation. Publication, workflow changes,
release or tag mutation, and adopter rollout require separate authority. The
[repository context](../CONTEXT.md) and [implementation plan](version-plugin-implementation-plan.md) govern scope.
