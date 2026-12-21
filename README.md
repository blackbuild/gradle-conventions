# Takt for Gradle

<img src="docs/assets/takt-logo.svg" alt="Takt logo with handwritten version numbers on a musical staff" width="420">

Takt provides opinionated Gradle convention plugins for the maintainer's projects. The name is pronounced
/takt/ in German and means rhythm or cadence. English pronunciation is expected in everyday use.

Takt covers conventions shared by these builds. Each consuming project owns its release workflow and publication
decisions. Use in other projects is welcome. Contributions and feature requests are considered against the
maintainer's projects and supported environments. [KlumAST](https://github.com/klum-dsl/klum-ast) and
[ScHelm](https://github.com/schelm-io/schelm) are intended early qualification partners and adopters.

| Plugin | What it does |
| --- | --- |
| [Version](takt-version/README.md) | Apply `com.blackbuild.takt.version` to calculate one project version from local Git history. |
| [IDE preparation](takt-ide/README.md) | Apply `com.blackbuild.takt.ide` to collect opt-in IDE setup under `prepareIde`. |

The Gradle Plugin Portal is the sole distribution target. The two plugins can be applied independently and are
released together under one Takt version. The exercised support line is Gradle 9.7.1 with Java 17 or Java 21.
The plugins target Java 17 bytecode.

## License and provenance

Takt grew out of the Gradle Conventions project and is licensed under the [Apache License, Version 2.0](LICENSE).
The repository retains the [KlumAST MIT notice](docs/licenses/klum-ast-MIT.txt) for adapted contributor skills and the
[MIT license and attribution](.agents/skills/simplicity-review/LICENSE.txt) for the adapted simplicity-review skill.
