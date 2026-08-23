# Gradle Conventions context

This repository owns reusable, versioned binary Gradle convention plugins and the tests and fixtures that establish their supported behaviour. It is deliberately a product repository: it does not own organization-wide process or any consuming repository's local deployment decisions.

## Ownership

- **Engineering Baseline** owns the shared release choreography and capability contract, authorization policy, versioned documentation contract, Central-resilience policy, and shared skill/process guidance.
- **Gradle Conventions** owns plugin implementation, plugin interfaces, Gradle TestKit functional coverage, compatibility fixtures, and its independent versioned release evidence once the Baseline contract is accepted.
- **Repository adapters** (including library and Jenkins utility repositories) own their local workflows, credentials, registries, configuration, and decisions to adopt or roll out a convention release.

No boundary transfers credentials or authority. Cross-repository rollout, remote delivery, publication, releases, and changes to workflows, registries, secrets, or environments require explicit human authorization in the owning context.

## Current admission boundary

Bootstrap is the only admitted work. Do not implement release or documentation convention plugins until Engineering Baseline has accepted the shared contract covering:

1. release choreography and plugin capability;
2. release authorization and credential boundary;
3. versioned documentation;
4. release budget and Central-resilience policy.

The first admitted tracer after that acceptance is a tiny binary plugin with a Gradle TestKit fixture. It handles no credentials, publication, or adapter rollout.
