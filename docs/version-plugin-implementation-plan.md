# Version-plugin implementation plan

- Status: active, ordered implementation plan
- Date: 2026-09-09
- Design authority: [ADR 0003](adr/0003-credentials-free-project-version-convention.md)
- Tracking design: [#8](https://github.com/blackbuild/gradle-conventions/issues/8) (closed)
- Delivered foundation: VERSION-1 / [#10](https://github.com/blackbuild/gradle-conventions/issues/10), via [#11](https://github.com/blackbuild/gradle-conventions/pull/11) (merged)

## Purpose and boundaries

This is an execution ledger for the credentials-free project-version convention.  Each slice proves one externally
observable rule with a real Git-backed Gradle TestKit fixture before the next rule is admitted.  It does not authorize a
production plugin ID, publication coordinate, publication, tag creation, credentials, workflow changes, or consumer
adoption.  Repository adapters keep those decisions.

The calculator stays a deep module: consumers observe a uniform root/subproject `project.version` and, later, one
read-only handover task.  Fixtures observe Gradle behavior rather than implementation classes.  All Git observation is
read-only and fail-closed; no slice may introduce a Git write, network access, credential read, release task, registry,
or workflow orchestration.

## Delivery sequence

| Slice | Narrow outcome | Evidence / completion gate | Explicitly deferred |
| --- | --- | --- | --- |
| VERSION-1 | Test-only binary plugin registration and initial `main`, untagged history | Root and subproject receive `0.1.0-dev.1+<full SHA>` in a real named-branch fixture | Production plugin identity and all non-initial histories |
| VERSION-2 | Tagged `main` history | With `v1.2.3` followed by two commits, root and subproject receive `1.3.0-dev.2+<full SHA>` | RCs, maintenance/feature lines, modes, overrides, and dirty state |
| VERSION-3 | Unsafe repository-state rejection | Detached, shallow, missing-Git, and unborn-HEAD fixtures fail during configuration with actionable diagnostics | Any fallback or synthetic version |
| VERSION-4 | Feature/bug lineage and normalized branch identity | Unique nearest eligible first-parent fork point selects `main` or `release/*`; normalized feature/bug suffix and inherited line are proven | Ambiguous/no-line fallback and adapter integration |
| VERSION-5 | Read-only `dev` and `candidate` handover calculation | Mode validation, RC progression, and a merged maintenance-side tag prove first-parent merge-order awareness | `final`, exact override, publishing or tag creation |
| VERSION-6 | Read-only `final` handover calculation | A final is returned only from the latest matching first-parent RC; otherwise it fails | Any release authorization or mutation |
| VERSION-7 | Exact `release.version` validation | Canonical final/RC input succeeds only on its compatible named line; feature, detached, malformed, and mode-combined inputs fail | Availability, authority, and publication validation |
| VERSION-8 | Dirty development identity | Tracked and untracked changes add the documented marker without permitting a public identity | Repository-specific clean/publish guards |
| VERSION-9 | Compatibility and negative-capability hardening | Fixture matrix establishes supported Gradle/JDK evidence, read-only Git allowlist, no network/credentials/release tasks, and configuration-cache behavior where applicable | Consumer rollout and replacing Nebula in any adapter |

Each slice starts red, turns green with the smallest implementation that satisfies its fixture, and is independently
reviewed against fixed ADR invariants.  A Simplicity review is the default independent axis; findings are considered in
the change's normal decision process rather than adopted automatically.

## VERSION-2 admission

VERSION-2 is now admitted as the next isolated work package.  Its sole new fixture state is a real named `main` branch
with canonical final tag `v1.2.3` and two subsequent commits.  The expected ordinary value is exactly
`1.3.0-dev.2+<full-lowercase-HEAD-SHA>` at both the root and child project.  The implementation may add only the
minimum read-only Git observation needed to select that first-parent final tag and count the two commits after it.

It must not select a production plugin ID, add a public marker, add a task, interpret release candidates, inspect
feature or maintenance branches, change dirty handling, or make adapter changes.  Completion requires the red/green
fixture, the repository's supported JDK validation, the full check, and clean diff checks.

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
