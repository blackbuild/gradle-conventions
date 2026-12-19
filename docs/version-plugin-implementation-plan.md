# Version-plugin implementation plan

- Status: active, ordered implementation plan
- Date: 2026-09-09
- Design authority: [ADR 0003](adr/0003-credentials-free-project-version-convention.md) as updated by the
  [lifecycle decision record](version-plugin-lifecycle.md)
- Tracking design: [#8](https://github.com/blackbuild/gradle-conventions/issues/8) (closed)
- Delivered foundation: VERSION-1 / [#10](https://github.com/blackbuild/gradle-conventions/issues/10), via [#11](https://github.com/blackbuild/gradle-conventions/pull/11) (merged)

## Purpose and boundaries

This is an execution ledger for the credentials-free project-version convention.  Each slice proves one externally
observable rule with a real Git-backed Gradle TestKit fixture before the next rule is admitted. The
[production admission brief](version-plugin-production-admission.md) records the selected Takt identity.
Production marker registration, publication, tag creation, credentials, workflow changes, and consumer
adoption require separate admission or authority from their respective owners.

The calculator stays a deep module: consumers observe a uniform root/subproject `project.version` and later a
`printVersion` and a read-only local release check.  Fixtures observe Gradle behavior rather than implementation classes.  All Git observation is
read-only and fail-closed; no slice may introduce a Git write, network access, credential read, release task, registry,
or workflow orchestration.

## Delivery sequence

| Slice | Narrow outcome | Evidence / completion gate | Explicitly deferred |
| --- | --- | --- | --- |
| VERSION-1 | Test-only binary plugin registration and initial `main`, untagged history | Root and subproject receive `0.1.0-dev.1+<full SHA>` in a real named-branch fixture | Production plugin identity and all non-initial histories |
| VERSION-2 | Tagged `main` history | With `v1.2.3` followed by two commits, root and subproject receive `1.3.0-dev.2+<full SHA>` | RCs, maintenance/feature lines, modes, overrides, and dirty state |
| VERSION-3 | Unsafe repository-state rejection | Delivered detached, shallow, missing-Git, and unborn-HEAD rejection; VERSION-5 supersedes detached rejection with explicit context rules | Any fallback or synthetic version |
| VERSION-4 | Feature/bug lineage and normalized branch identity | Unique nearest eligible first-parent fork point selects `main` or `release/*`; normalized feature/bug suffix and inherited line are proven | Ambiguous/no-line fallback and adapter integration |
| VERSION-5 lifecycle prerequisite | Record the agreed lifecycle and approve fixture expectations | Focused Spec and Standards review, then admission of the first red fixture | Resolver or task implementation |
| VERSION-5 | Stage-aware build identity and `printVersion` | TestKit proves anchor distance zero, branch-cut ownership, release-tag precedence in named and detached checkouts, and tag-policy diagnostics | Local release preflight and final-build selection |
| VERSION-6 | Local `canRelease` preflight and version output | TestKit proves direct maintenance finals, branch-specific RC policy, same-commit annotated RC evidence, and local identity conflicts | Release status reporting, final-build selection, remote checks |
| VERSION-7 | Deferred configuration-time final selection | Separate admission defines the exact input for the adapter preflight handoff and verifies local commit, line, and version consistency | Adapter orchestration, publication, and remote checks |
| VERSION-8 | Dirty development identity | Tracked and untracked changes add the documented marker without permitting a public identity | Repository-specific clean/publish guards |
| VERSION-9 | Compatibility and negative-capability hardening | Fixture matrix establishes supported Gradle/JDK evidence, read-only Git allowlist, no network/credentials/release tasks, and configuration-cache behavior where applicable | Consumer rollout and replacing Nebula in any adapter |
| CUTOVER-1 | Before Takt's first release, use `version-policy/1` to begin the lifecycle at a co-located bump or cut | [Hard cutover fixtures](version-plugin-lifecycle.md#hard-cutover-fixtures) establish floor, collision, and first-parent behavior on Gradle 9.7.1 with Java 17 and 21 | Gradle 8 qualification and independently owned adapter qualification |
| PRIMARY-LINE-1 | Select the [primary branch](version-plugin-lifecycle.md#selecting-the-primary-branch) during plugin application | TestKit covers default `main`, a configured local primary, the combined cutover behavior, and configuration-cache inputs | Adapter qualification and sole ownership of version assignment |

Each slice starts red, turns green with the smallest implementation that satisfies its fixture, and is independently
reviewed against fixed ADR invariants.  A Simplicity review is the default independent axis; findings are considered in
the change's normal decision process rather than adopted automatically.

## Adapter qualification

The KlumAST owner separately admits and runs a fresh Gradle 9 adapter probe after CUTOVER-1 and
PRIMARY-LINE-1. The probe qualifies the adapter's own history, cutover refs, and version outputs on
its actual `master` branch. Sole ownership of version assignment is a separate adapter decision. Gradle 8 remains
unqualified. [Gradle 9 migration readiness](https://github.com/blackbuild/gradle-conventions/issues/4)
tracks the broader adapter evidence.

## Proposed stacked-delivery discipline

The plan document is the common base layer.  Once VERSION-2 is review-ready, consecutive implementation slices may be
opened as a short GitHub pull-request stack: every upper branch is based on the immediately preceding PR's head and all
branches remain in this repository.  Keep at most two or three unmerged implementation layers so that a rejected lower
layer can be revised without obscuring review.

After ordinary PRs exist and explicit delivery authority is given, register their ordered numbers (bottom to top) with
GitHub's Stacks REST API.  This is metadata for a review stack, not implementation authority.  Merge through the normal
review flow from the bottom upward; do not use the asynchronous stack-merge API as part of this plan.

The relevant GitHub reference material is [creating stacked pull requests](https://docs.github.com/en/pull-requests/how-tos/create-pull-requests/creating-stacked-pull-requests), [reviewing stacked pull requests](https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/reviewing-changes-in-pull-requests/reviewing-stacked-pull-requests), and the [Stacks REST API](https://docs.github.com/en/rest/pulls/stacks).

## Admission rules

- Start only the next slice after its preceding slice is delivered or has an explicitly approved stack base.
- A review finding can suggest simplification, preservation, or a maintainer decision; it does not silently alter an
  accepted contract.
- A material new compatibility or consumer requirement returns to design and requires a fresh, bounded admission.
- Do not begin an adapter migration merely because the shared calculator has reached a compatible slice.
