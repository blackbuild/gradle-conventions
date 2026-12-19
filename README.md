# Takt for Gradle

Takt for Gradle provides opinionated Gradle convention plugins for the maintainer's projects.

## Purpose and collaboration

Takt captures shared defaults for those projects behind small, reusable plugins. Its scope follows the builds it
governs, with no goal of covering every Gradle organization or release process.

Use outside those projects is welcome. Contributions and feature requests are evaluated against Takt's purpose.
A request carries no commitment to accept it or extend compatibility. Compatibility evidence covers the
Gradle and Java versions exercised for the maintainer's projects.

Each consuming repository decides whether and when to adopt Takt and owns its local workflows, credentials,
registries, and publication decisions.

The version calculator and IDE-preparation plugin are intentionally separate implementation artifacts. They share
one Takt suite group, version, and release cadence, but applying or resolving one never requires the other.

The Gradle Plugin Portal is the sole distribution target for the two plugins in Takt 0.1.0.

- `com.blackbuild.takt.version` calculates a shared project version from local Git history.
- `com.blackbuild.takt.ide` provides the opt-in `prepareIde` task for IDE preparation.

The test tracer stays in TestKit. Publication of both plugins requires separate maintainer authorization.

Governance policy and agent-skill synchronization belongs in [blackbuild/engineering-baseline](https://github.com/blackbuild/engineering-baseline). This repository may use versioned reusable GitHub workflows where appropriate, but workflow reuse does not move governance ownership here.

See [ADR 0001: Publish shared Gradle convention plugins](docs/adr/0001-publish-shared-gradle-convention-plugins.md)
and the proposed [first multi-Groovy convention-plugin seam](docs/adr/0002-first-multi-groovy-convention-plugin.md)
and [credentials-free project-version convention seam](docs/adr/0003-credentials-free-project-version-convention.md).

The [project-version convention admission brief](docs/version-plugin-production-admission.md) records the selected Takt identity and the remaining production admission work.

## License

Takt is licensed under the [Apache License, Version 2.0](LICENSE). The simplicity-review skill retains its
[MIT license and attribution](.agents/skills/simplicity-review/LICENSE.txt).

The code-review, codebase-design, TDD, and work-orchestrator skill directories under `.agents/skills/`, including
their reference files, contain material from KlumAST covered by the [KlumAST MIT notice](docs/licenses/klum-ast-MIT.txt).
