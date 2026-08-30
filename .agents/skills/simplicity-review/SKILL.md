---
name: simplicity-review
description: Independently review a substantive Gradle Conventions change for unnecessary complexity while preserving accepted requirements and fixed invariants. This is the default review axis for substantive changes; recorded exemptions are allowed and it does not replace Standards or Spec review.
license: MIT; see LICENSE.txt.
---

# Simplicity review

Review the exact accepted head, its bounded requirements, and the affected consumer flow. Challenge the implementation, not the accepted requirements.

Security, compatibility, concurrency, data integrity, public behavior, authorization and ownership, safe diagnostics, meaningful validation, and fail-closed behavior are fixed invariants. A proposal that changes one is a `decision` finding, not simplification.

For each mechanism, ask:

1. Does it serve a current concrete requirement?
2. Would direct code or configuration be clearer?
3. Does Gradle, the JVM, or an existing dependency already provide the capability?
4. Does the abstraction have a current second use rather than speculative flexibility?

Challenge one-use abstractions, duplicated platform capability, speculative extension points, parallel representations, unnecessary dependencies or configuration, and assurance ceremony without independent confidence benefit. Do not trade one abstraction for another merely to shorten the diff.

Report only reviewable findings:

- `simplify:` location, complexity to remove, simpler replacement, invariants preserved, and validation that proves it.
- `keep:` challenged complexity, simpler alternative considered, and the concrete invariant it cannot satisfy.
- `decision:` proposed invariant, architecture, security, or semantic change and the exact maintainer question. Do not recommend it as ordinary remediation.

End with a disposition that separates safe simplifications, justified complexity, and decision stops. A clean review may say `Lean already. Ship.` after retaining material `keep` findings.

This skill is the default independent axis for substantive changes. A coordinator may record a proportionate exemption under [the local policy](../../../docs/agents/simplicity-reviews.md). Follow its exact-head, no-priming, receipt, and reconciliation rules. Do not apply fixes during this review; findings enter later normal consideration.

> Adapted for Gradle Conventions from Engineering Baseline's `simplicity-review` package delivered by [blackbuild/engineering-baseline#22](https://github.com/blackbuild/engineering-baseline/pull/22), itself a scoped MIT-attributed adaptation of Dietrich Gebert's Ponytail and Ponytail Review guidance. It is not an upstream Ponytail import or an always-active review mode. See [LICENSE.txt](LICENSE.txt) and the policy provenance record.
