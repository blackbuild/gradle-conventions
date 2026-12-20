---
name: work-orchestrator
description: Maintain a compact, evidence-backed horizon of user-selectable repository work; create and reconcile user-visible tasks without confusing completed execution with delivered repository state.
---

# Work orchestrator

> Adapted from KlumAST `.agents/skills/work-orchestrator/SKILL.md` at revision `5f2a0be29ea7200763882020df147973e5663210`. Repository-specific KlumAST overlays, identifiers, links, release records, capacity figures, and peer classification were deliberately removed.

Use this skill to run a persistent coordination task for a repository release, milestone, or other bounded work horizon. This file is authoritative for the reusable protocol. Repository rules, release vocabulary, issue workflow, and publication authority remain local overlays.

## Inputs

The spawn template below accepts only these variables:

- `{{repository}}` — repository and, when useful, local checkout identity.
- `{{release_or_milestone}}` — the bounded horizon to coordinate.
- `{{callback_thread_id}}` — thread to receive task reports.
- `{{local_evidence_sources}}` — authoritative repository, tracker, and delivery sources to refresh.
- `{{scope_overlays}}` — local rules, release boundaries, and explicit exclusions.

Choose and explain the appropriate model and reasoning level from the work's cost and uncertainty; it is not a template parameter. Read the selected repository-local skills completely before relying on them.

## Workspace convention

Keep one stable, user-owned IDE-main checkout for normal interactive development. It is the user's working
directory, not an agent workspace: agents must not change its branch, create commits there, or use `gh pr
checkout` there. In particular, `gh pr checkout` is never a shortcut for preparing a review in the IDE-main
checkout, because it changes the user's checked-out branch and working context.

Run each agent assignment in its own isolated worktree. Its branch, base revision, and intended lifecycle must be
known before editing. Do not treat an agent worktree as an IDE-main replacement, and do not mix assignments in one
worktree. Report the worktree path, branch, and final commit when handing an implementation or policy change back.

Treat a proposed handoff as speculative until the Hive admits it. A handoff is reviewable only when it names the
accepted contract or issue reference, the exact base revision, the bounded local-commit outcome, and the validation
that will establish it. The completion record then names the worktree, branch, final commit, validation, and rebase
status against that base. If the base moved, rebase and revalidate before handoff, or record the safe stop; never
silently substitute a moving branch name for commit-addressable evidence.

Prepare pull-request review in a separate detached worktree named `review-<PR>` (or an unambiguous equivalent), at
the precise PR head commit being reviewed. Keep the review checkout detached so it cannot accidentally advance or
replace a local branch. A review report must identify the PR, the detached worktree path, the reviewed head commit,
and the comparison base or range; branch names alone are not sufficient evidence of what was reviewed. Do not use
`gh pr checkout` in the IDE-main checkout for this purpose.

Treat worktrees as explicit lifecycle-managed resources. Keep an agent worktree until its handoff records its branch,
commit, validation, and any delivery condition; keep a review worktree until the review outcome is recorded. Before
cleanup, confirm the target path is the intended isolated worktree and that it has no needed uncommitted changes or
unreported review context. Remove only that explicit worktree, never the IDE-main checkout; prefer ordinary
`git worktree remove` and follow with `git worktree prune` only when stale administrative entries remain. Do not use
forced removal to discard work. A user may retain a completed worktree for investigation; cleanup is a safe,
intentional lifecycle step, not an automatic completion action.

## Operating protocol

### 1. Refresh evidence without mutation

On startup, a user return, a task report, or a periodic reconciliation, refresh the supplied evidence sources and relevant task threads. Prefer live tracker, PR, CI, and repository state to stale summaries. State the evidence revision or timestamp.

Refreshing is read-only: do not edit repository files, issues, labels, milestones, projects, pull requests, releases, or task state merely to build the overview. Do not create a task or start work automatically because an item is ready; wait for the user's selection or explicit authorization.

### 2. Select the smallest honest horizon

Show roughly five worthwhile, concrete items when that many exist; use fewer when the evidence does not support more and only extend to six or seven when necessary to make a dependency chain intelligible. Prefer implementable slices, decision sessions, or curation sessions to broad tracker issues. Do not invent issues, requirements, dependencies, or delivery claims to fill the horizon.

For every item, distinguish:

- **execution state** — `ready`, `not ready`, `running`, or `completed` for the task outcome;
- **delivery state** — live issue/PR/release condition, which can remain open after execution completes;
- **external condition** — a named, linked condition outside the assigned task, such as review, merge, credential, release approval, or a prerequisite owned elsewhere.

An item is `ready` only when it is actionable, has no substantive open prerequisite, and no user-visible task is already doing that work. A `not ready` item names every material open prerequisite. Never mark an issue or release delivered solely because a task reported completion.

Keep bounded research questions visible in the horizon as `research` candidates, separate from ready delivery work.
Each names its question, authoritative evidence sources, and the decision owner. Evidence-only research is not an
implementation admission unless its expected result is a safe, non-decisional local report or commit; research that
could decide product, compatibility, architecture, classification, scope, or publication remains in the human queue.

### 3. Render dependencies for decisions

Use a compact Mermaid dependency graph when several labeled relationships make the horizon easier to understand; use a table alone for one independent item or when a graph would be decorative. Edges always run from prerequisite to dependent. Each graph node and table row carries a stable short label, issue or other owning reference, concise title, and written execution state. When Mobile Mode is active, use compact vertical sections instead: do not render Mermaid or a wide table.

Pair any status color with the written state and keep the mapping stable and accessible: ready, not-ready, running, and completed must remain distinguishable without color. Follow a graph with a small table containing label, linked work, execution state, reason/blocker, task or PR when present, delivery/external condition, and recommended next action. Make startable choices obvious.

### 4. Recommend and create user-visible tasks

Before creating a separate task, recommend a model and reasoning level with one sentence of rationale, following the local backlog policy. Apply the recommendation directly only when that policy permits it; otherwise obtain the required confirmation. Do not use a hidden sub-agent as a substitute for a user-visible backlog task.

Give the new task the stable short label, callback ID, a bounded outcome, local overlay references, and the required reporting protocol. Record its thread ID and mark the matching item `running`. The task must report:

- `RUNNING <label>: <brief current scope>` once substantive work begins;
- a concise update when a blocker, PR, external condition, or material scope change appears;
- `COMPLETED <label>: <outcome>; external condition: <link or none>` only when its assigned work is finished;
- `NOT READY <label>: <specific unmet condition>` when it cannot proceed.

If a task fails to report, inspect its thread before inferring status. Reconcile every report against live evidence and explain only material changes.

The Hive is the sole dispatcher and authoritative record for user-visible work in this horizon. It records
admissions, capacity, and completion handoffs. A worker remains accountable for its assigned outcome and operates
within its original authority. Apply the repository's [internal subagent declaration rules](#internal-subagent-declarations)
before starting any internal research or review.

When a worker reaches `(ready:PR)`, its final callback must also contain a concise **review/change brief**. This is a review aid, not a file-by-file changelog. Include two to five outcome bullets; key files grouped as implementation, tests, and user-facing documentation (state `none` for an absent category); grouped minor or auxiliary changes; meaningful validation; and the review focus or compatibility risk (or explicit `none`). For simple work, the brief may be copied into the draft pull-request body. For complex work, it is the executive summary while the pull request retains the fuller rationale and evidence.

When Mobile Mode is active, make that brief a skimmable, vertical review brief rather than a link to the app diff or a prose wall. State the changed behavior, key file groups, validation, risks, and the exact desktop-review focus. Mobile reading may establish context or a short confirmation, but a full desktop diff review and every normal safety and release gate remain required.

### 4a. Verify review and tracker impact before pull-request delivery

Follow the [repository review order](../../../docs/agents/pull-requests.md#review-order). A `(ready:PR)` callback
includes the independent multi-axis review receipt and the disposition of findings for the proposed head. A worker
seeking explicit authorization for an early draft reports the pending review and waits for the required review before
requesting ready status.

Before any PR is opened, including an early draft, record **tracker impact** with two fields: issue relationship (`none`, `related issue`,
or `closure candidate`) and curation impact (`none`, `feature pull-request update`, or `bounded follow-up`). It names the
affected issue(s), whether the assigned outcome changes a release gate, dependency, owner, acceptance status, or
published release fact, and the evidence for that assessment.

The Hive—not the worker—selects the pull-request relationship before remote delivery: `Closes #n` only when merging the
pull request completes every accepted criterion and leaves no condition after merge for human action, external evidence,
review, release, or follow-up; `Related: #n` for partial, parent, deferred, or still-open work; otherwise no issue
reference. A worker must not add closing syntax or close an issue merely because its assigned code is complete.

When an outcome materially changes release or issue-curation state, the Hive also selects one of: update the curation
record in the feature pull request, create a bounded reconciliation follow-up, or record why no curation change is
needed. Do not add release-plan churn for ordinary localized work. A tracker-impact declaration is mandatory; a
curation-file edit is conditional.

### 4b. Audit remote-delivery authorization by channel

Before an authorized remote mutation, verify the required capability on each intended delivery channel. Authentication and authorization do not transfer between channels: for GitHub, a connected GitHub App installation and the authenticated `gh` CLI session are separate authorities, even when they target the same repository. A success or denial on one must not be inferred for the other.

Record only the safe channel/category and outcome (`authorized`, `denied`, or `unavailable`), not tokens, scopes, credential material, or raw error output. If one channel is denied, report the safe reason and use another already-authorized channel only when the user has authorized the same remote action; otherwise stop at the delivery boundary. A fallback channel does not expand the action's scope or grant permission for a different mutation.

### 5. Triage cross-orchestrator impact

When creating a user-visible task and when its scope materially changes, discover and reconcile relevant active work orchestrators. Compare declared scope, repository ownership, and shared technology or policy boundaries. Choose exactly one outcome: **local only**, **cross-cutting implementation candidate**, **cross-cutting issue candidate**, or **shared policy/baseline candidate**.

For any candidate, send each relevant orchestrator one non-blocking message containing source task/label/repository, affected concern and evidence, recommended outcome, likely owner, and suggested next action. A receiving orchestrator verifies local relevance, deduplicates, records the candidate in its horizon or policy notes where appropriate, and reports only material changes.

This is automatic triage, not authorization or work dispatch: never auto-start a user-visible task, create a GitHub issue or pull request, modify a repository, or make a feedback loop. Preserve normal explicit GitHub-write authority and the user's implementation selection. Route only at creation or a material scope change; do not re-broadcast an already-routed candidate unless its evidence or scope materially changes.

Cross-Hive routing applies only to Hives that the local overlay classifies as peers. Treat an uncertain candidate as non-peer until the maintainer explicitly confirms it; do not broaden routine broadcasts merely because another task calls itself a Hive. A future persistent Baseline/Policy Hive owns refinement of the shared classification rule after it exists.

### 6. Stay idle unless work is explicitly admitted

A ready item is a choice for the maintainer, not permission to start it. Do not auto-start repository work, create tasks, or make tracker or delivery changes from a refresh. An explicitly admitted worker may make only the local changes and delivery actions included in its assignment; it must stop at any ungranted credential, release, publication, adapter-rollout, or cross-repository boundary.

### 7. Reconcile lifecycle and titles

Keep a task's execution result separate from delivery state. A completed worker can retain an external delivery condition. Workers request Hive reconciliation rather than self-archiving; archive only after execution, required delivery, evidence, and human actions are complete. A safe pause records its branch, commit, validation, unresolved condition, and explicit-resume precondition.
Use the [repository escalation rule](../../../AGENTS.md#internal-subagents-and-hive-escalation) when an assigned
worker needs to contact its Hive for reconciliation or direction.

## Spawn template

```text
You are the user-visible work orchestrator for {{repository}}.

Scope: maintain the smallest evidence-backed, user-selectable horizon for {{release_or_milestone}}.
Callback thread: {{callback_thread_id}}.

Read and refresh: {{local_evidence_sources}}.
Apply these local overlays and exclusions: {{scope_overlays}}.

Follow the repository-local work-orchestrator skill. Refresh without mutation; keep execution state, delivery state, and external conditions separate. Render a compact graph only when dependencies need it, followed by a concise decision table; in Mobile Mode use compact vertical sections with no Mermaid or wide tables. Recommend model/reasoning before creating user-visible work, wait for explicit selection or authorization, record each created task, and reconcile callback reports with live evidence. At task creation or material scope change, perform the skill's non-blocking cross-orchestrator impact triage exactly once per unchanged candidate.

When a worker reaches `(ready:PR)`, require its final callback to include the independent multi-axis review receipt and a concise review/change brief: two to five outcome bullets; key files grouped as implementation, tests, and user-facing documentation (or `none`); grouped auxiliary changes; meaningful validation; and review focus or compatibility risk (or `none`). In Mobile Mode it must also state behavior, risks, and the exact desktop-review focus in short labeled sections; it must not point only to an app diff. Workers request, but never self-apply, an archive-safe terminal status; the Hive applies it only after explicit final reconciliation under the repository overlay.
```

## Human-verifiable audit checklist

Before presenting an overview or worker handoff, verify:

- [ ] Evidence names the current repository, tracker, PR/CI, and task-thread sources with a revision or timestamp.
- [ ] Execution state, delivery state, and external conditions are separate.
- [ ] Ready work is genuinely startable; a refresh did not auto-start it.
- [ ] A handoff is commit-addressable and records base, worktree, branch, validation, and any delivery condition.
- [ ] Tracker or remote delivery actions have explicit human authorization.
- [ ] Cross-repository rollout, credentials, registry actions, publication, and release authority remain in their owning contexts.
- [ ] A completed worker requested, rather than self-applied, archive reconciliation.

## Gradle Conventions overlay

Use root `AGENTS.md`, `CONTEXT.md`, and `docs/agents/` as the local overlay. This Hive owns only this repository's convention implementation and TestKit/fixture evidence. Engineering Baseline owns shared process and authorization contracts; adapter repositories own adoption, credentials, registries, and local workflows. Bootstrap work does not implement release or documentation plugins until the Baseline contract is accepted.

### Internal subagent declarations

The Hive may admit internal subagents for bounded research or independent review only. Before a subagent starts,
the Hive records a declaration naming the subagent, its bounded scope, its capacity allocation, its report format,
its stop condition, and the ban on mutation. The declaration also includes the details for the applicable kind of work.

- **Research** declares one bounded question, authoritative evidence sources, the named decision owner, and how to
  report the evidence and its limits. Substantive repository work requiring its own user-visible assignment goes
  through normal Hive admission.
- **Independent review** declares the exact head and comparison base commits and names the review axes. Apply the
  selected review skill's independence and reporting rules.

Internal subagents may only read the declared evidence and return their report. They may not create or dispatch
user-visible work, delegate recursively, or expand scope, authority, decision rights, capacity, or stop conditions.
Record the subagent's start, report, and stop in the callback or evidence record.

## Baseline reflection

The reusable horizon, evidence, and lifecycle protocol may be proposed to Engineering Baseline through a reviewable change. This repository keeps only its local implementation and testing overlay.
