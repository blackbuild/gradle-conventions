# ADR 0001: Publish Shared Gradle Convention Plugins

- Status: Accepted for phased investigation
- Date: 2026-07-16

## Context

Related libraries need common build behavior, but copied build scripts drift and make upgrades opaque. This repository should provide small, stable, published convention plugins with a deliberate compatibility lifecycle. The multi-Groovy investigation tracked by [klum-ast#455](https://github.com/klum-dsl/klum-ast/issues/455) is complete; its first proposed extraction seam is recorded in [ADR 0002](0002-first-multi-groovy-convention-plugin.md).

## Decision

Executable build behavior will be referenced as published Gradle plugins rather than synchronized as copied scripts. The suite will have independent releases, compatibility tests, changelog evidence, and controlled downstream upgrades. Exact plugin IDs and implementation structure remain open until the existing-build inventory and the multi-Groovy investigation provide evidence.

Potential seams include source-set and test-lane conventions, testing and compatibility behavior, publishing/signing/release behavior, and genuinely common documentation conventions. These are boundaries for investigation, not a commitment to one plugin per concern. Each consumer retains repository-specific configuration and overlays for legitimate differences.

Every plugin should have functional coverage, including Gradle TestKit tests where useful, plus representative consumer fixtures that exercise supported Gradle/Groovy compatibility lanes. Versioning and migration expectations must be documented: releases need compatibility evidence, downstream changes should upgrade in controlled slices, and breaking behavior needs an explicit migration path.

## Relationship to the engineering baseline

[blackbuild/engineering-baseline](https://github.com/blackbuild/engineering-baseline) owns governance policy and agent-skill synchronization. Its policy files and skills are rendered or synchronized locally through reviewable pull requests; executable workflow logic may instead be referenced through versioned reusable workflows. This repository owns published Gradle executable behavior and is consumed through normal versioned dependency upgrades. The two lifecycles should remain independent.

## Consequences and deferrals

Consumers get reusable behavior with a clear release boundary, while this repository must maintain API stability, compatibility evidence, and migration notes. The initial design must inventory the three existing builds, reconcile findings with [klum-ast#455](https://github.com/klum-dsl/klum-ast/issues/455), and propose the smallest useful plugin family. [ADR 0002](0002-first-multi-groovy-convention-plugin.md) supplies that proposal while still deferring implementation and the exact plugin-ID scheme.
