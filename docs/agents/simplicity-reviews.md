# Simplicity reviews

- Related: [Gradle Conventions issue #5](https://github.com/blackbuild/gradle-conventions/issues/5)
- Shared source: [Engineering Baseline issue #20](https://github.com/blackbuild/engineering-baseline/issues/20), delivered by [PR #22](https://github.com/blackbuild/engineering-baseline/pull/22)
- Local skill: [`simplicity-review`](../../.agents/skills/simplicity-review/SKILL.md)

## Scope

Simplicity review is the default independent review axis for a substantive Gradle Conventions change. It extends the existing Standards and Spec review; it never replaces, weakens, or supplies their findings. This is a local default, not an upstream always-active global mode, a release gate, or authorization to change an accepted requirement.

Treat a change as substantive when it introduces or substantially revises a plugin seam, public Gradle behavior, dependency, cross-cutting build configuration, review/process policy, or multiple interacting mechanisms. Run Simplicity for every substantive change before declaring it ready for handoff or marking its PR ready. The [pull request review order](pull-requests.md#review-order) allows an authorized early draft while review is pending.

A coordinator may exempt a routine mechanical edit, generated-content update, or small single-purpose documentation correction when a review cannot plausibly improve the outcome. The exemption must be recorded in the review receipt with the exact head and concrete reason. “Too small” alone is not sufficient for a substantive change.

## Fixed invariants and finding routes

Security, compatibility, concurrency, data integrity, public behavior, authorization and ownership, safe diagnostics, meaningful validation, and fail-closed behavior are fixed invariants. A reviewer may simplify their implementation only when the evidence shows the invariant remains true.

| Finding | Route |
| --- | --- |
| `simplify` | Identify the removable complexity, a smaller replacement, preserved invariants, and validation. It enters later normal review reconciliation; it never changes the branch by itself. |
| `keep` | Record the simpler alternative considered and the concrete invariant it cannot meet. No remediation follows. |
| `decision` | State the affected invariant or maintainer-owned semantic/architecture choice as a question. Stop; do not treat it as cleanup. |

Calibration:

- A one-use extension object for an unspecified future convention family is normally `simplify`; direct configuration meets the present requirement.
- A task guard that rejects an unowned or stale release state is normally `keep`; a smaller form is acceptable only if it remains fail-closed.
- Removing an explicit compatibility behavior from a published plugin is `decision`; compatibility disposition belongs to the maintainer.

## Independent review and receipt

When Simplicity participates with Standards and Spec, the coordinator pins one exact head and supplies each axis the same accepted requirements and diff. The axes must not receive one another's findings, suspicions, proposed fixes, or conclusions before reconciliation. The current [`code-review`](../../.agents/skills/code-review/SKILL.md) skill remains a two-axis runner; invoke Simplicity separately rather than changing that contract.

The coordinator records a short receipt in the review report or pull request: reviewed head, requirement source, whether the axis was run or exempted and why, findings by route, and the later reconciliation owner or venue. Findings are advisory inputs; a maintainer or coordinator considers them later through normal review, issue, or follow-up selection. A report-only review is allowed when explicitly requested, and its receipt states that no remediation is being considered in that delivery. If later remediation materially changes the evidence for an axis, rerun that axis against the new exact head. A cosmetic or clearly unrelated change does not require a rerun; record that judgment in the receipt.

Review findings do not grant publication, workflow, credential, release, adapter, or cross-repository authority. Apply normal issue, pull-request, and archive-safe lifecycle rules.

## Provenance

This local skill and policy are a narrower adaptation of Engineering Baseline's scoped package, not a vendored Ponytail skill. The reusable package cites Ponytail v4.9.0 at commit `0a4dd63ad4541f4f655c4108a295916f3c1d8fda`, the MIT license, and copyright Dietrich Gebert. The local retained MIT notice is [LICENSE.txt](../../.agents/skills/simplicity-review/LICENSE.txt).

The local adaptation intentionally excludes an always-active global mode, Baseline's self-application requirement, and any adapter, release, or workflow mechanics. Its default substantive-review rule is a Gradle Conventions choice: it permits recorded local exemptions and does not transfer to another repository. Future changes to external material must retain provenance and license evidence; ordinary changes to this local policy need only preserve those records and validate its links.
