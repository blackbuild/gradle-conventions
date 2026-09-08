# Credentials-free project-version convention seam

- Status: Proposed for issue #8 reconciliation; implementation is not admitted by this record
- Date: 2026-09-08
- Related: [Gradle Conventions #8](https://github.com/blackbuild/gradle-conventions/issues/8),
  [Gradle Conventions #4](https://github.com/blackbuild/gradle-conventions/issues/4), and
  [KlumAST #455](https://github.com/klum-dsl/klum-ast/issues/455)

## Outcome

The credentials-free version convention should be one deep binary Gradle plugin in the Gradle Conventions suite. Its
entire interface is one optional, existing Gradle property, `release.version`, plus local Git state when that property is
absent. Its only observable product behavior is assigning one identical `project.version` to the root project and every
subproject. It registers no tasks and exposes no release-lifecycle extension.

An exact `release.version` is accepted only as `X.Y.Z` or `X.Y.Z-rc.N` with `N >= 1`. Without that input, the plugin
derives a development version from complete, local, reachable Git history. It never treats a tag as release
authorization: even at a tagged commit, an ordinary build remains a development build unless the caller supplies the
exact version. This matches the current protected flows, where artifact publication receives an exact version before a
maintainer creates the tag.

The module is incapable by construction of creating tags or commits, pushing or fetching, contacting a remote, reading
credentials, publishing, signing, selecting a registry, registering release tasks, or orchestrating a workflow. Those
behaviors remain with Engineering Baseline or the repository adapter that owns them.

No production plugin ID or publication coordinate is selected here. The first fixture must prove the seam before either
name becomes compatibility surface.

## Evidence boundary

The inventory was refreshed read-only on 2026-09-08. Source was inspected from immutable Git objects at the exact
default-branch revisions below with `git show`, `git grep`, and read-only graph queries. No target repository was checked
out, executed, or changed.

| Repository | Exact revision | Wrapper | Version evidence at that revision |
| --- | --- | --- | --- |
| KlumAST | [`ab7a3ea`](https://github.com/klum-dsl/klum-ast/commit/ab7a3ea42aa7100960ecb79098a38244226ce36a) | 8.14.4 | Nebula Release 19.0.6; nearest final `v4.0.0`, six commits behind the inspected head; one root version is consumed by all publications and plugin-marker metadata. |
| KlumCast | [`484be45`](https://github.com/klum-dsl/klum-cast/commit/484be45bf77b693e4571a9710961c4aa9c7773ae) | 8.14.4 | Nebula Release 19.0.6 on root and subprojects; nearest final `v0.4.0`, two commits behind head; all three artifacts use one version. |
| AnnoDocimal | [`3940e49`](https://github.com/blackbuild/anno-docimal/commit/3940e49255842bea96c792bdcfa5e4f21799092a) | 8.14.5 | Nebula Release 19.0.6; nearest final `v1.0.0`, five commits behind head; six artifacts and two plugin markers are checked against one exact version. |
| jenkins-groovy-lib-utils | [`905983e`](https://github.com/blackbuild/jenkins-groovy-lib-utils/commit/905983e3f2ce033f4f5c20ac967dfb5a1113f798) | 7.6 | Nebula Release 17.1.0; nearest final `v0.1.0`, twenty commits behind head; the calculated version is written into plugin marker resources. |

The 19.0.6 implementation was inspected at upstream commit
[`5bc67fc`](https://github.com/nebula-plugins/nebula-release-plugin/commit/5bc67fc3bbf437c7cddbe9fb0d77b723124f21ed),
which is both the `v19.0.6` tag target and the full change recorded in the published artifact manifest. The older 17.1.0
dependency used by jenkins-groovy-lib-utils is pinned by upstream tag
[`f6791d1`](https://github.com/nebula-plugins/nebula-release-plugin/commit/f6791d1e9886d42c690c73279de784eddcdedf5e).
The proposed contract below retains only behavior evidenced in the four consumers; it is not a compatibility wrapper for
either Nebula version.

Tracker state was also refreshed. Gradle Conventions #8 is open and owns this design. KlumAST
[#488](https://github.com/klum-dsl/klum-ast/issues/488) and KlumCast
[#38](https://github.com/klum-dsl/klum-cast/issues/38) are closed after delivering their repository-local release
contracts. AnnoDocimal [#45](https://github.com/blackbuild/anno-docimal/issues/45) remains open because its first
authorized public release evidence is still external. No jenkins-groovy-lib-utils tracker item defines a replacement
release contract. These states do not authorize implementation or rollout.

## Current behavior actually relied on

| Consumer | Inputs and output relied on | Git and manual-tagging relationship | CI, shallow clone, and observed failure posture |
| --- | --- | --- | --- |
| KlumAST | Ordinary builds obtain `project.version` from local Git. Protected publication supplies exact `-Prelease.version` and assigns it to all projects. Candidate/final shapes are separately validated. | The protected build deliberately does not invoke Nebula's tag-producing tasks. After public proof, a maintainer creates an annotated `v<version>` tag and GitHub Release at the exact source SHA. | Ordinary CI checks out full history (`fetch-depth: 0`). Protected publication also uses full history. Release guards reject malformed input, mismatched build version, dirty/composite state, wrong source line, and missing authorization. |
| KlumCast | Root and subprojects share Nebula's version. Protected publication supplies exact `-Prelease.version` plus the repository-owned channel and verifies equality with `project.version`. | Publication and public resolve-back happen first. A maintainer later invokes Nebula `candidate` or `final` with the same exact version to create and push the annotated tag. | Ordinary CI uses the checkout action's shallow default. The protected release checkout is full. Release guards reject malformed channel/version, dirty/composite state, wrong JDK, or missing authorization. |
| AnnoDocimal | Root `project.version` and every publication must equal exact `-Prelease.version` for a protected run; the same value feeds local consumer and rehearsal evidence. | Publication, public proof, and repository-owned documentation gates precede manual creation of the annotated `v<version>` tag and GitHub Release. | Most ordinary CI jobs use the shallow checkout default; the Sonar job and protected release use full history. Protected guards reject malformed or mismatched identity, dirty/composite state, non-current source, used public identity, and missing authorization. |
| jenkins-groovy-lib-utils | Nebula supplies the project version and that value becomes artifact/plugin-marker metadata. No source or tracker evidence asserts a particular development-version string. | The repository has annotated final and RC tags, but its inspected source contains no release workflow or current runbook defining who creates them or when. | CI uses the checkout action's shallow default and simply runs `build`. It therefore tolerates Nebula calculating from incomplete local history; that is evidence of permissiveness, not evidence that the resulting shallow-clone version is correct. |

Across all four repositories, the supported shared need is smaller than Nebula Release:

- one version is propagated through a multi-project build and into produced metadata;
- an explicit exact RC/final version can override development inference;
- ordinary development builds obtain a non-release version from local commits and canonical `v`-prefixed tags; and
- current release policy accepts only immutable `X.Y.Z-rc.N` and `X.Y.Z` public identities.

There is no consumer test, runbook, or source assertion relying on Nebula's feature-branch text in build metadata,
timestamps, `release.scope`, `release.useLastTag`, alpha/beta/milestone calculation, custom strategies, `git.root`, or the
exact spelling of an inferred development version. Snapshot task names are mentioned only as development channels in
KlumCast's runbook; no inspected workflow invokes them. Those mechanisms are not copied.

## Why the current failure posture is insufficient

Nebula 19.0.6 silently assigns `0.1.0-dev.0.uncommitted` when it cannot find a Git repository. With no reachable version
tag it starts from `0.0.0`, and a shallow checkout can therefore calculate a plausible but history-incomplete version
instead of reporting that its input is insufficient. Its default development strategy also includes branch and
abbreviated-commit metadata, so the same commit can receive a different string in a branch checkout and a detached CI
checkout. Release tasks add dirty-tree and remote checks, tag creation, and pushes to the same plugin that calculates the
version.

The proposed module separates these concerns. It is strict about incomplete inference inputs, branch-independent for a
given commit, and has no write path to disable or guard.

## Ownership split

| Owner | Retained responsibility |
| --- | --- |
| Engineering Baseline | Shared release choreography and capability contract, authorization and credential policy, versioned-documentation contract, Central-resilience policy, and shared process guidance. |
| Gradle Conventions | The binary version-calculation implementation, its small interface, deterministic/fail-closed behavior, TestKit fixtures, supported Gradle/JDK evidence, and the convention suite's own versioned releases. |
| Repository adapters | Projected release choice, RC number selection, source-line policy, clean/allowed-source checks for publication, tag and GitHub Release creation, changelog, credentials, signing, registries, publishing, workflows, retries, rollback, adoption, and removal of old Nebula tasks. |

The version module may validate the syntax and deterministically calculate a string. It cannot decide that a version is
authorized, available remotely, publishable, or recoverable. In particular, `release.version` is only a calculation
input; its name does not grant release authority.

## Suite placement, not a separate release-plugin lifecycle

The evidence favors Gradle Conventions suite placement:

- the output is Gradle model configuration consumed by four builds, exactly the product category owned here;
- the module has no lifecycle tasks, credentials, workflow, registry, or release-orchestration dependency that would need
  a separate cadence;
- this repository already owns binary-plugin TestKit evidence and controlled downstream upgrades; and
- no `blackbuild/black-release-plugin` repository is visible to the authenticated evidence query, while creating one
  would add its own build, compatibility, release, publication, dependency-update, and adapter-migration lifecycle before
  a second product boundary has appeared.

A separate black-release-plugin would currently be a shallow module: it would either contain the same version assignment
under another release coordinate, or it would absorb repository-owned lifecycle behavior excluded by this issue. The
deletion test favors the suite: deleting this module would recreate tag parsing, graph selection, shallow detection,
dirty-state marking, override validation, and multi-project propagation in four callers.

Reconsider a separate lifecycle only after an accepted requirement introduces independently useful release behavior
with its own consumers and compatibility cadence. That would be a new product decision, not a reason to move this
credentials-free calculator now.

## Proposed module interface

### Application

One binary Gradle plugin is applied to the root project. Applying it to a subproject fails with an actionable diagnostic.
Its production plugin ID and implementation package are deliberately unnamed until the fixture proves this seam.

### Inputs

The interface has exactly two mutually exclusive modes:

1. **Exact mode:** the optional Gradle property `release.version` supplies one exact `X.Y.Z` or `X.Y.Z-rc.N` value,
   where all numeric identifiers are canonical decimal values and `N >= 1`. Exact mode needs no Git repository and does
   not infer authorization, stage, tag, or source policy.
2. **Development mode:** when `release.version` is absent, the project root must be a non-shallow local Git worktree
   with at least one commit. Inputs are the full HEAD SHA, reachable annotated or lightweight canonical tags named
   `vX.Y.Z` or `vX.Y.Z-rc.N`, commit graph distance, and whether tracked or untracked files make the worktree dirty.

No extension, task option, environment variable, branch name, remote name, credential, registry, clock, or network result
is part of the interface. Custom Git roots, custom tag patterns, arbitrary SemVer prerelease channels, and pluggable
version strategies have no evidenced second use and are excluded.

### Calculation

Exact mode validates and returns the supplied value unchanged.

Development mode selects the nearest reachable canonical version tag by shortest commit-graph distance. A distance tie
selects the highest SemVer precedence, then the lexically smallest tag name. The target core version is:

- `0.1.0` when no canonical version tag is reachable;
- the nearest-any tag's `X.Y.Z` core when that tag is an RC whose core is greater than the nearest final tag; or
- the nearest final tag with its minor number incremented and patch reset to zero otherwise.

The result is `<core>-dev.<distance>+<full-lowercase-head-sha>` for a clean worktree and
`<core>-dev.<distance>.uncommitted+<full-lowercase-head-sha>` for a dirty worktree. When no tag is reachable, distance is
the count of commits reachable from HEAD. A tag at HEAD therefore produces `dev.0`; a tag never silently turns an
ordinary build into an exact public version. The full SHA and omission of branch metadata make the committed result
identical in named-branch and detached checkouts.

This preserves the evidenced Nebula defaults that matter: next-minor development, continuation of an already selected RC
core, commit distance, an explicit dirty marker, and an exact override. It intentionally makes the previously untested
development string deterministic and branch-independent.

### Observable outputs

- Root `project.version` is a string containing the calculated value.
- Every current and later-created subproject receives exactly the same value before its publication or archive metadata
  is finalized.
- The plugin adds no task, extension, configuration, repository, publication, signing rule, status value, or outgoing
  artifact.
- A successful configuration writes no file and changes no Git object, ref, index, config, or remote state.

`project.version` is the complete compatibility surface. An internal value object or Git reader may support the
implementation and its unit tests, but neither is another public interface.

## Supported Git states and fail-closed behavior

| State | Behavior |
| --- | --- |
| Exact valid `release.version`; Git present, absent, shallow, or detached | Supported; return the exact value without consulting Git. Repository-owned release guards remain responsible for source identity and cleanliness. |
| Empty or malformed `release.version` | Fail configuration and name the accepted final/RC forms. Never fall back to Git. |
| Full clean worktree with commits and canonical tags | Supported; calculate the branch-independent development version. |
| Full clean worktree with commits and no canonical tags | Supported as the initial line; calculate from `0.1.0` and the total reachable commit count. |
| Dirty full worktree | Supported only as an explicitly marked development version with `.uncommitted`; exact publication policy remains outside the module. |
| Detached full-history checkout | Supported; it produces the same committed version as a named-branch checkout at the same HEAD. |
| Shallow repository in development mode | Fail configuration with a diagnostic requiring full history or explicit `release.version`; never guess from an incomplete tag graph. |
| Missing Git repository or unborn HEAD in development mode | Fail configuration with a diagnostic requiring a committed Git worktree or explicit `release.version`. |
| Partial/corrupt graph or failed read-only Git command | Fail configuration with the failed input category and safe command name; do not print command environment or repository contents. |
| Malformed unrelated tags | Ignore them. Only the two canonical tag forms enter calculation. |
| Multiple canonical tags at the nearest distance | Use the deterministic precedence/tie rule above. |

The implementation uses an allowlist of read-only Git commands through Gradle's process/provider facilities. It does not
invoke a shell. Any non-zero or unparsable result fails rather than substituting a synthetic version. Adding JGit or an
abstract Git adapter would be speculative: the current consumers already require the Git executable, and there is no
second runtime implementation.

## TestKit-first fixture plan

Implementation starts with one observable TestKit fixture and no production plugin declaration. The first red fixture
loads the plugin-under-test through a test-harness registration that has no published marker or compatibility promise.
Only after this seam is green may a maintainer select a production plugin ID and coordinate; the same fixture must then
be repeated through that ID before publication.

The fixture creates real temporary Git repositories and asserts the public Gradle model rather than internal calculator
classes:

| Fixture state | Required observation |
| --- | --- |
| One initial clean commit, no tags | All projects report `0.1.0-dev.1+<full-sha>`. |
| Final `v1.2.3`, then two commits | All projects report `1.3.0-dev.2+<full-sha>`. |
| Final `v1.2.3`, RC `v1.3.0-rc.2`, then one commit | All projects report `1.3.0-dev.1+<full-sha>`. |
| HEAD tagged `v1.3.0-rc.3` | Ordinary mode reports `1.3.0-dev.0+<full-sha>`, never the exact RC. |
| HEAD tagged `v1.3.0` | Ordinary mode reports `1.4.0-dev.0+<full-sha>`, never the exact final. |
| Same full-history HEAD on a branch and detached | The two reported versions are byte-identical. |
| Dirty tracked file and new untracked file | Both states report `.uncommitted`; restoring the tree restores the clean value. |
| Merge graph with equidistant canonical tags | The documented SemVer/tie ordering selects one repeatable result. |
| Valid exact final or RC override | The exact value is used in root and subprojects, including a source directory without `.git`. |
| Empty/invalid override, shallow clone, no Git, unborn HEAD, or unreadable graph | Configuration fails with the documented actionable category and no fallback version. |
| Subproject application | Configuration fails and directs application to the root project. |
| Subproject created after root application | It receives the root's exact calculated string before archive/publication metadata is queried. |

### Explicit no-side-effect assertions

Every successful and failing case snapshots Git refs, HEAD, index checksum, config, object count, status, and worktree
paths before and after Gradle execution and requires equality except for fixture-authored dirty files. A Git shim records
every invocation, permits only the implementation's reviewed read-only command/argument combinations, and fails the test
if it sees `tag`, `commit`, `push`, `fetch`, `pull`, `remote`, `checkout`, `switch`, `merge`, `reset`, or a write option.

The fixture also:

- points `origin` at a local request-recording endpoint and asserts zero connections;
- runs with sentinel credential environment variables and asserts the shim, build output, and generated files contain
  none of their names or values;
- checks the task model contains no `candidate`, `final`, `snapshot`, `immutableSnapshot`, `devSnapshot`, `release`,
  publish, signing, registry, or tag task contributed by the plugin;
- runs offline and verifies no repository or dependency-resolution rule was added;
- runs configuration twice with `--configuration-cache` and requires reuse; and
- exercises the accepted Gradle/JDK cells from issue #4, including the same committed output on each cell.

A small unit test may cover SemVer ordering and merge-distance tie cases after the functional fixture is green. It does
not replace the TestKit assertions across the plugin seam.

## Versioning and migration implications

The first convention-suite release containing this module should remain pre-1.0 until the fixture and two separately
authorized adapter migrations prove the interface. Once 1.0 is reached, changing accepted exact-version forms,
development calculation, failure modes, multi-project propagation, or the absence of side effects is breaking behavior.

Adapter migration is deliberately not transparent:

| Consumer | Required owner-local decision before adoption |
| --- | --- |
| KlumAST | Replace only version assignment. Keep protected exact-version, stage, source-line, documentation, authorization, publication, and manual-tag records local. Its full-history CI is compatible with development inference. |
| KlumCast | Replace version assignment only after the owner replaces Nebula `candidate`/`final` tag-and-push use with an explicitly authorized local mechanism. Keep all release tasks and guards local. Change shallow ordinary CI to full history or supply an exact non-release input through a separately designed adapter policy. |
| AnnoDocimal | Preserve protected `release.version` mapping and every publication/rehearsal guard. Change shallow ordinary CI to full history or an explicitly owned input before removing Nebula. |
| jenkins-groovy-lib-utils | First establish a repository-owned release contract and verify whether any unpublished consumer depends on Nebula 17 task names or inferred strings. Change shallow CI or provide an owned input. Do not infer release authority from existing tags. |

Each adapter pins an exact convention-suite version, proves its publication/archive metadata parity locally, and removes
Nebula only in the same green adapter change. Reverting that adapter commit is the rollback path. Each rollout remains a
separate human decision; this record changes no adapter or workflow.

The deliberate differences from Nebula are migration-visible: no release or snapshot tasks, no tag/push behavior, no
branch-name metadata, no timestamped version, no alpha/beta/milestone channel, no custom strategies, no synthetic
fallback outside Git, and strict shallow-clone rejection. Repositories must not claim a drop-in plugin substitution.

## Explicit non-goals

- Selecting a production plugin ID, publication coordinate, repository endpoint, or release number before the fixture.
- Creating or changing tags, commits, branches, remotes, pushes, GitHub Releases, issues, pull requests, or workflows.
- Reading or managing credentials, secrets, signing keys, environments, registry state, or release authorization.
- Applying publication, signing, Nexus, Plugin Portal, Maven repository, documentation, or deployment plugins.
- Registering `candidate`, `final`, snapshot, release, publication, rollback, or orchestration tasks.
- Checking remote version/tag availability or deciding whether an identity is burned, retryable, promoted, or final.
- Selecting a projected product release, RC number, maintenance branch, changelog section, or semantic change scope.
- Reproducing the complete Nebula Release interface or preserving behavior without consumer evidence.
- Implementing, publishing, or rolling out the convention as part of this design.

## Decisions and prerequisites before implementation admission

The maintainer must accept one product decision: whether the branch-independent development string and strict
shallow-clone failure above are the intended compatibility contract, knowing that KlumCast, AnnoDocimal, and
jenkins-groovy-lib-utils must change their shallow ordinary-CI inputs during separately authorized adoption. The evidence
supports this fail-closed choice; silently retaining incomplete-history calculation would defeat the deterministic seam.

After that decision, implementation still waits for:

1. Engineering Baseline acceptance of the release choreography/capability, authorization/credential,
   versioned-documentation, and release-budget/Central-resilience contracts named in `CONTEXT.md`;
2. issue #4's accepted Gradle 9 line and any explicitly required transition cell; and
3. an admitted red TestKit fixture using the unnamed test harness, followed by a green implementation and independent
   review.

Only then may a maintainer select the production plugin ID and publication coordinates. A passing local fixture grants
no publication, workflow, credential, remote-delivery, or adapter-rollout authority.
