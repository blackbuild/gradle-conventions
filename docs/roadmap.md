# Bootstrap roadmap

## Required Engineering Baseline contract

The following Baseline-owned prerequisites must be accepted before Conventions implementation starts:

1. Shared release choreography and capability contract.
2. Release authorization and credential boundary.
3. Versioned documentation contract.
4. Release-budget and Central-resilience policy.

## First Conventions tracer

After those prerequisites are accepted, admit one tiny binary Gradle plugin and one Gradle TestKit fixture that exercises its public plugin application seam. The tracer has no credential handling, publication, workflow change, or adapter rollout. Its purpose is to prove the local implementation-and-fixture path, not to select a product family or release a plugin.

## Multi-Groovy planning evidence

The proposed [first multi-Groovy convention-plugin seam](adr/0002-first-multi-groovy-convention-plugin.md) records the
evidence-led product design related to issue #1. It does not admit its implementation, publication, or adapter rollout;
those remain subject to the ownership and prerequisite boundaries above and to the Gradle-9 readiness decision in issue
#4.

## Project-version planning evidence

The proposed [credentials-free project-version convention seam](adr/0003-credentials-free-project-version-convention.md)
records the read-only inventory and fixture-first design related to issue #8. It proposes only deterministic assignment
of one project version from an exact override or complete local Git metadata. Release authorization, tagging,
publication, workflows, credentials, registries, and adapter rollout remain outside the module and outside this design's
authority. Implementation still requires the Baseline admission contract and issue #4's Gradle-version decision.
