# <img src="docs/assets/takt-logo.svg" alt="Takt" width="200">
## for Gradle

Takt is a step to centralize common behaviour and conventions for my various projects (like KlumAST and ScHelm) into a single set of Gradle plugins. The first plugin is the common lifecycle and version handling, with more to follow.

Extracted from my existing projects, these plugins tend to be heavily opinionated and not very customizable. They work for me and are grounded in solid concepts, but will certainly not fit every use case.

Use in other projects is welcome. Contributions and feature requests are considered against my own projects and supported environments. [KlumAST](https://github.com/klum-dsl/klum-ast) and
[ScHelm](https://github.com/schelm-io/schelm) are intended early qualification partners and adopters.

| Plugin | What it does |
| --- | --- |
| [Version](takt-version/README.md) | Apply `com.blackbuild.takt.version` to calculate one project version from local Git history. |
| [IDE preparation](takt-ide/README.md) | Apply `com.blackbuild.takt.ide` to collect opt-in IDE setup under `prepareIde`. |

Use the Gradle Plugin Portal to resolve either plugin independently. The 0.1.1 release plan requires the matching
marker and implementation artifacts in Maven Central, which backs the Portal's Maven endpoint when it redirects.
The [release runbook](docs/takt-0.1.1-release.md) records the current availability and release gates.
Both plugins share one release version. The exercised support line is Gradle 9.7.1 with Java 17 or Java 21.
The plugins target Java 17 bytecode.

## What's in the name

Takt is German for rhythm or cadence. The name was chosen to reflect the rhythm of a build and the cadence of releases. It is pronounced /takt/ in German, but feel free to pronounce it in English, we don't judge...

## License and provenance

Takt is licensed under the [Apache License, Version 2.0](LICENSE).
The repository retains the [KlumAST MIT notice](docs/licenses/klum-ast-MIT.txt) for adapted contributor skills and the
[MIT license and attribution](.agents/skills/simplicity-review/LICENSE.txt) for the adapted simplicity-review skill.
