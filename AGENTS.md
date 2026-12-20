# Gradle Conventions agent rules

The root Hive title is exactly **Gradle Conventions Hive**. Do not add a status prefix or retitle it for an issue.

Read [CONTEXT.md](CONTEXT.md) before making design, implementation, issue, or delivery decisions. The Baseline/Conventions/adapter ownership split is mandatory.

## Engineering and tests

Implement reusable behaviour as binary Gradle plugins with small, stable interfaces. Start each behaviour change from an observable Gradle TestKit functional fixture; use unit tests only to complement fixture coverage. Fixtures must exercise the supported consumer-facing seam, not internal implementation details. Do not introduce credentials, publication, or an adapter rollout into a tracer.

## Worktree and task lifecycle

Treat this checkout as an isolated task worktree. Before editing, record its branch and base commit. Do not use a user's IDE-main checkout as an agent workspace or use `gh pr checkout` there. Keep each assignment in its own worktree and retain it until its handoff records the branch, final commit, validation, and delivery condition.

Tasks distinguish execution completion from issue, PR, merge, release, or rollout delivery. A completed worker reports its worktree, branch, base and final commits, validation, and every external condition, then requests Hive reconciliation. It does not self-archive. A safe pause says it is waiting for explicit resume and preserves the same handoff facts.

## Internal subagents and Hive escalation

Internal subagents are always read-only. All local skills are subject to the [declaration rules](.agents/skills/work-orchestrator/SKILL.md#internal-subagent-declarations) for bounded research and independent review. The Hive alone dispatches user-visible work. Internal research must never substitute for substantive repository work that needs its own user-visible assignment.

The assigned user-visible worker alone owns implementation, file edits, commits, validation, delivery, remote mutation, and cross-repository changes within the authority of its original assignment.

The assigned worker may always contact its Hive after completion to request reconciliation, or when blocked, at an authority boundary, or when a material decision or scope is unclear to request direction. A callback does not expand the worker's authority.

## Tracker and delivery lifecycle

Read tracker and PR state before recommending work. Creating or changing an issue, PR, label, milestone, release, workflow, registry, or remote branch is a remote delivery action and requires explicit human authority. Follow the [pull request review order](docs/agents/pull-requests.md#review-order) before opening or marking a PR ready. A PR requires that authority, completed validation, and an accurate tracker relationship: `Closes #n` only if merge fully completes the accepted issue; otherwise use `Related: #n` or no issue reference.

Cross-repository rollout always remains a human decision in each adapter repository. Do not infer authorization from a shared policy, a successful local test, authentication, or a prior delivery channel.
