# Takt for Gradle

Takt is a suite of reusable, tested Gradle convention plugins for related libraries. Its anticipated scope includes multi-Groovy source-set and test-lane conventions; shared testing and compatibility-lane behavior; publishing, signing, release, and deployment conventions; documentation/Javadoc conventions where genuinely common; and small, stable plugin interfaces with repository-specific configuration rather than copied build scripts.

The repository has an independent versioning, compatibility-test, changelog, and controlled downstream-upgrade lifecycle. It may be consumed as a normal versioned Gradle dependency.

Governance policy and agent-skill synchronization belongs in [blackbuild/engineering-baseline](https://github.com/blackbuild/engineering-baseline). This repository may use versioned reusable GitHub workflows where appropriate, but workflow reuse does not move governance ownership here.

See [ADR 0001: Publish shared Gradle convention plugins](docs/adr/0001-publish-shared-gradle-convention-plugins.md)
and the proposed [first multi-Groovy convention-plugin seam](docs/adr/0002-first-multi-groovy-convention-plugin.md)
and [credentials-free project-version convention seam](docs/adr/0003-credentials-free-project-version-convention.md).

The [project-version convention admission brief](docs/version-plugin-production-admission.md) records the selected Takt identity and the remaining production admission work.
