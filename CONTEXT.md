# Takt context

Takt owns reusable, versioned binary Gradle convention plugins for the maintainer's projects. It is the product
repository for the implementation, consumer interfaces, Gradle TestKit fixtures, and compatibility evidence.

## Suite

The root applies the published version plugin to select the suite version for ordinary builds. The
[local build convention](buildSrc/src/main/groovy/takt.build-conventions.gradle) supplies the common group
and handles explicitly selected bootstrap release versions. Both modules follow a shared
release cadence and each produce their own Gradle Plugin Portal marker and implementation artifacts.

- [`takt-version`](takt-version/README.md) owns the local Git version calculator exposed as `com.blackbuild.takt.version`.
- [`takt-ide`](takt-ide/README.md) owns the opt-in IDE preparation task exposed as `com.blackbuild.takt.ide`.

Each module resolves and applies independently. The [production admission brief](docs/version-plugin-production-admission.md)
records the plugin scope and delivery conditions.

## Ownership and delivery

- **Engineering Baseline** owns shared release choreography, capability and authorization policy, versioned documentation,
  Central-resilience policy, and shared process guidance.
- **Takt** owns the plugin implementation and interfaces, Gradle TestKit evidence, and qualification of its versioned
  artifacts for the Gradle Plugin Portal and Maven Central.
- **Repository adapters** own local readiness, configuration, workflows, credentials, registries, release actions,
  and their adoption, rollout, and rollback decisions.

Takt's version calculation and local preflight read Git state. Adapters own publication, tagging, and remote checks
for their own releases. Takt's local artifact verification precedes registry delivery. Remote delivery,
publication, releases, and changes to workflows, registries, credentials, or environments require explicit human
authorization in the owning context. Each adapter adoption requires its owner's decision.
