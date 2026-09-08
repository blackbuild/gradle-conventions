# Credentials-free project-version convention seam

- Status: Proposed for issue #8 reconciliation; implementation is not admitted by this record
- Date: 2026-09-08
- Related: [Gradle Conventions #8](https://github.com/blackbuild/gradle-conventions/issues/8),
  [Gradle Conventions #4](https://github.com/blackbuild/gradle-conventions/issues/4), and
  [KlumAST #455](https://github.com/klum-dsl/klum-ast/issues/455)

## Outcome

The credentials-free version convention should be one deep binary Gradle plugin in the Gradle Conventions suite. Its
small interface is one optional exact-version property, `release.version`, local Git state, and one read-only handover
task, provisionally named `printReleaseVersion`. Its ordinary observable behavior is assigning one identical
development `project.version` to the root project and every subproject. The handover task prints the calculated version
for a requested `dev`, `candidate`, or `final` mode and performs no release operation.

An exact `release.version` is accepted only as `X.Y.Z` or `X.Y.Z-rc.N` with `N >= 1`, on a named compatible line branch.
Without that input, the plugin derives a development version from complete, local, first-parent Git history and the
named branch. It never treats a tag as release authorization: the task is a calculation handover, not a publishing or
tagging command. This matches the current protected flows, where a repository-owned flow decides whether to publish or
create a tag.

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
The proposed contract below retains only behavior evidenced in those four consumers and the explicitly bounded
Agronomist adoption candidate below; it is not a compatibility wrapper for either Nebula version.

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

### Potential adopter: Agronomist

[Agronomist PR #203](https://github.com/blackbuild/agronomist/pull/203), at
[`8c571a0`](https://github.com/blackbuild/agronomist/commit/8c571a0e789199c4335ab707f70b5714b723c91f), is a deliberately
local provisional version-provider seam. It assigns every Gradle project
`0.1.0-dev.<all-reachable-commit-count>.<12-character-sha>[.dirty]`, exposes its value/revision/publishable fields to
Agronomist build logic, and projects the value into artifact names, staged Helm metadata, Jib's default image tag, and a
CLI version string. It does not inspect branches or tags, traverse first parents, provide release candidates, or offer a
handover query. Its `jib` task rejects a dirty remote-image push; local image tar creation remains permitted.

That makes it a potential adapter, not evidence that the shared convention must retain Agronomist's hard-coded initial
base, all-history distance, image/Helm wiring, Jib task selection, or map-shaped provider. The reusable seam can replace
only Git observation and the version identity. Agronomist retains its output projection and its own dirty-image guard.

Across the four existing consumers and the bounded Agronomist candidate, the supported shared need is smaller than
Nebula Release:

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

The proposed module separates these concerns. It is strict about incomplete inference inputs, first-parent tag
selection, branch/version compatibility, and detached checkouts, and it has no write path.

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

The plugin accepts a deliberately narrow branch grammar:

- `main` is the main development line;
- `release/<major>.<minor>.x` is a maintenance line; and
- every other named branch is a development-only feature or bug branch. Its branch name is retained in a normalized
  artifact suffix, while its release line is derived from a named line-branch fork point as defined below.

Branch normalization is a compatibility rule: lowercase the name, replace each maximal run of non-alphanumeric
characters with one `-`, trim leading and trailing `-`, and reject an empty result. The full SHA remains in the value, so
normalization is for readable identity rather than a uniqueness mechanism.

The property `release.version` may supply one exact `X.Y.Z` or `X.Y.Z-rc.N` value, where all numeric identifiers are
canonical decimal values and `N >= 1`. It is accepted only on `main` or on a matching `release/<major>.<minor>.x` branch;
it cannot turn a feature branch, an incompatible line, or a detached checkout into a release-capable identity.

In its ordinary development mode, the project root must be a non-shallow local Git worktree on a named branch with at
least one commit. Inputs are the symbolic branch name, full HEAD SHA, canonical tags named `vX.Y.Z` or
`vX.Y.Z-rc.N` on the relevant first-parent history, first-parent distance, and whether tracked or untracked files make
the worktree dirty. For a feature or bug branch, the resolver examines the local `main` and `release/*` branch refs. A
candidate line/fork-point pair is formed from every result of `git merge-base --all <line-ref> HEAD`; its fork point must
lie on the feature branch's first-parent path. The source line is the uniquely nearest eligible pair by first-parent
distance from `HEAD` to its fork point. No eligible pair, or a tie at that distance (including a criss-cross history with
multiple merge bases), fails configuration; a tag from a merged side branch cannot establish the line. Tags for the
feature version are then selected only from the source line's first-parent history at or before that fork point.

The one handover task requires `release.mode=dev`, `candidate`, or `final` through Gradle's normal property mechanism and
writes exactly the resolved version to standard output under `--quiet`. A missing or other mode fails without output. It
neither changes `project.version` away from the ordinary mode nor records, tags, publishes, signs, pushes, or authorizes
anything. `candidate` and `final` are available only on `main` and matching maintenance branches. Supplying both
`release.version` and `release.mode` is an ambiguous request and fails configuration; the query is always a Git-derived
calculation, never an exact-value echo.

No extension, environment variable, remote name, credential, registry, clock, network result, custom Git root, custom
tag pattern, arbitrary prerelease channel, or pluggable version strategy is part of the interface.

### Calculation

The version resolver follows only first-parent history. For `main` and release branches, it starts at `HEAD`; for a
feature or bug branch, it starts at the resolved source-line fork point. A tag reachable only through a merge's second
parent is not a candidate. It considers canonical tags in the resolved line only. This is the decisive difference from
Nebula's nearest-graph behavior: if `main` contains `v1.1.0-rc.5` on its first-parent path and receives a merge whose
side branch carries `v1.0.1`, the next `main` candidate is `1.1.0-rc.6`, not `1.1.0-rc.1`.

For `main`, a selected RC continues its core; a selected final starts the next minor core. For
`release/<major>.<minor>.x`, the branch-declared line is authoritative: a selected final starts its next patch core and a
selected RC continues that core. A selected tag or exact input outside that line is a configuration failure. A feature
or bug branch is development-only and inherits the one compatible line identified by its unique nearest line-branch fork
point; ambiguous or absent lineage is a failure, not a fallback strategy.

For a clean named feature or bug branch, the development value is
`<core>-dev.<normalized-branch>.<distance>+<full-lowercase-head-sha>`; a dirty worktree adds `.uncommitted` before the
build metadata. The normalized branch portion gives separately developed artifacts a human-readable identity, while the
full SHA keeps the value immutable and collision-resistant. A tag at HEAD therefore still produces a development value;
a tag never silently turns an ordinary build into an exact public version.

The handover calculation is pure. `dev` returns that development value and `candidate` returns the next RC in the
resolved line. `final` returns `X.Y.Z` only when the latest matching canonical tag on the branch's first-parent path is
an RC for exactly that core; without such an RC it fails rather than inventing a final. The task does not make a
calculated value publishable.

### Observable outputs

- Root `project.version` is a string containing the ordinary development value or a valid exact override.
- Every subproject receives exactly the same value before its publication or archive metadata is finalized.
- The plugin adds only the read-only `printReleaseVersion` handover task; it adds no release, publication, signing,
  registry, tag, rollback, or orchestration task, extension, configuration, repository, status value, or outgoing
  artifact.
- A successful configuration writes no file and changes no Git object, ref, index, config, or remote state.

`project.version`, the accepted branch grammar, and the handover task's stdout are the complete compatibility surface.
An internal value object or Git reader may support the implementation and its unit tests, but neither is another public
interface.

## Supported Git states and fail-closed behavior

| State | Behavior |
| --- | --- |
| Valid exact `release.version` on `main` or the matching `release/<major>.<minor>.x` branch | Supported only when the exact version agrees with the branch-resolved line. Repository-owned release guards remain responsible for authorization, availability, and cleanliness. |
| Empty, malformed, incompatible, or feature-branch `release.version` | Fail configuration and name the accepted final/RC forms and compatible branch requirement. Never fall back to Git. |
| Named full clean worktree with commits and canonical first-parent tags | Supported; calculate the branch-aware development version. |
| Named full clean worktree with commits and no canonical first-parent tags | Supported only when its line can be resolved unambiguously; calculate the initial line from `0.1.0` and first-parent distance. |
| Dirty full worktree | Supported only as an explicitly marked development version with `.uncommitted`; exact publication policy remains outside the module. |
| Detached checkout, even with a full history or exact property | Fail configuration before any task executes. It never produces a named version or permits a Gradle publication path. CI must create a named local branch before applying this convention. |
| Shallow repository | Fail configuration with a diagnostic requiring complete first-parent history on a named branch; never guess from an incomplete tag graph. |
| Missing Git repository or unborn HEAD | Fail configuration with a diagnostic requiring a committed, named Git worktree. |
| Partial/corrupt graph or failed read-only Git command | Fail configuration with the failed input category and safe command name; do not print command environment or repository contents. |
| Malformed unrelated tags | Ignore them. Only the two canonical tag forms enter calculation. |
| No unique nearest first-parent feature/bug fork point, or canonical tags that disagree with a declared release line | Fail configuration with the branch and conflicting line facts. |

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
| One initial clean commit on `main`, no tags | All projects report the documented initial-line development value. |
| Final `v1.2.3`, then two commits on `main` | All projects report a `1.3.0`-line development value. |
| Final `v1.2.3`, RC `v1.3.0-rc.2`, then one commit on `main` | All projects report a `1.3.0`-line development value. |
| `release/1.2.x`, final `v1.2.3`, then two commits | All projects report a `1.2.4`-line development value. |
| Named `Feature/Improve__Docs` forked from `main` after `v1.2.3` | The version contains exactly `feature-improve-docs` and the `1.3.0` development core; punctuation normalization cannot change the SHA-based uniqueness guarantee. |
| Named bug branch forked from `release/1.2.x` after `v1.2.3` | The version has the `1.2.4` development core and the normalized bug identity. |
| Named feature/bug branch with no eligible local `main` or `release/*` fork-point pair | Configuration fails with no fallback version. |
| Named feature branch equally near to two local line-branch fork points | Configuration fails instead of selecting one line or using a side-branch tag. |
| Criss-cross history with multiple equally near eligible merge bases | Configuration fails instead of accepting a Git-default merge base. |
| `main` with `v1.1.0-rc.5` on its first-parent history, merging a side branch tagged `v1.0.1` | `printReleaseVersion -Prelease.mode=candidate --quiet` prints `1.1.0-rc.6`. |
| Missing or unsupported `release.mode` | `printReleaseVersion` fails without output. |
| Matching `v1.1.0-rc.5` as the latest first-parent tag | `printReleaseVersion -Prelease.mode=final --quiet` prints `1.1.0`. |
| No matching RC as the latest first-parent tag | `printReleaseVersion -Prelease.mode=final --quiet` fails without printing a final value. |
| Candidate/final handover request on a feature branch or mismatching maintenance line | Configuration fails before it prints a version. |
| HEAD tagged `v1.3.0-rc.3` on the matching line | Ordinary mode reports a development value, never the exact RC. |
| HEAD tagged `v1.3.0` on `main` | Ordinary mode reports a `1.4.0`-line development value, never the exact final. |
| Detached full-history checkout, with or without exact property | Configuration fails before a task or named version is available. |
| Dirty tracked file and new untracked file | Both states report `.uncommitted`; restoring the tree restores the clean value. |
| Valid exact final or RC override on a matching named line | The exact value is used in root and subprojects. |
| `release.version` and `release.mode` supplied together | Configuration fails as an ambiguous exact-versus-query request. |
| Empty/invalid override, detached checkout, shallow clone, no Git, unborn HEAD, incompatible branch, or unreadable graph | Configuration fails with the documented actionable category and no fallback version. |
| Subproject application | Configuration fails and directs application to the root project. |

### Explicit no-side-effect assertions

Every successful and failing case snapshots Git refs, HEAD, index checksum, config, object count, status, and worktree
paths before and after Gradle execution and requires equality except for fixture-authored dirty files. A Git shim records
every invocation, permits only the implementation's reviewed read-only command/argument combinations, and fails the test
if it sees `tag`, `commit`, `push`, `fetch`, `pull`, `remote`, `checkout`, `switch`, `merge`, `reset`, or a write option.

The fixture also:

- points `origin` at a local request-recording endpoint and asserts zero connections;
- runs with sentinel credential environment variables and asserts the shim, build output, and generated files contain
  none of their names or values;
- checks the task model contains only the documented `printReleaseVersion` query task and no candidate, final, snapshot,
  immutableSnapshot, devSnapshot, publish, signing, registry, tag, rollback, or orchestration task contributed by the
  plugin;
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
| KlumCast | Replace version assignment only after the owner replaces Nebula `candidate`/`final` tag-and-push use with an explicitly authorized local mechanism. Keep all release tasks and guards local. Change shallow ordinary CI to full history. |
| AnnoDocimal | Preserve protected `release.version` mapping and every publication/rehearsal guard. Change shallow ordinary CI to full history before removing Nebula. |
| jenkins-groovy-lib-utils | First establish a repository-owned release contract and verify whether any unpublished consumer depends on Nebula 17 task names or inferred strings. Change shallow CI to full history. Do not infer release authority from existing tags. |
| Agronomist | Replace its local root version provider only after owner-local proof that the branch-aware development output remains suitable for Gradle artifacts, Helm charts, and Jib image metadata. Retain its dirty-source marking and Jib push guard as Agronomist-specific adapters; this convention neither publishes an image nor governs Helm. |

Each adapter pins an exact convention-suite version, proves its publication/archive metadata parity locally, and removes
Nebula only in the same green adapter change. Reverting that adapter commit is the rollback path. Each rollout remains a
separate human decision; this record changes no adapter or workflow.

The deliberate differences from Nebula are migration-visible: one read-only handover task instead of release or snapshot
tasks; no tag/push behavior; explicit first-parent tag selection; branch-aware development metadata; no timestamped
version, alpha/beta/milestone channel, custom strategies, or synthetic fallback outside Git; and strict shallow or
detached-checkout rejection. Repositories must not claim a drop-in plugin substitution.

## Explicit non-goals

- Selecting a production plugin ID, publication coordinate, repository endpoint, or release number before the fixture.
- Creating or changing tags, commits, branches, remotes, pushes, GitHub Releases, issues, pull requests, or workflows.
- Reading or managing credentials, secrets, signing keys, environments, registry state, or release authorization.
- Applying publication, signing, Nexus, Plugin Portal, Maven repository, documentation, or deployment plugins.
- Registering candidate, final, snapshot, release, publication, rollback, or orchestration tasks. The single handover
  query task does not perform or authorize any of those operations.
- Checking remote version/tag availability or deciding whether an identity is burned, retryable, promoted, or final.
- Selecting a projected product release, RC number, maintenance branch, changelog section, or semantic change scope.
- Reproducing the complete Nebula Release interface or preserving behavior without consumer evidence.
- Implementing, publishing, or rolling out the convention as part of this design.

## Decisions and prerequisites before implementation admission

The maintainer has accepted the branch-aware development contract: natural feature and bug branch names are retained in
development artifacts; `main` and `release/<major>.<minor>.x` determine release lines; feature/bug lines come only from
the unique nearest first-parent fork point of a local named line branch; first-parent tags, not nearest graph tags,
determine candidate progression; and a
detached checkout fails before any Gradle task or named version is available. This means adapters that use detached or
shallow ordinary CI must change those inputs during separately authorized adoption. The evidence supports this
fail-closed choice; silently retaining incomplete-history or detached calculation would defeat the contract.

The maintainer has also accepted two output rules: feature/bug branch normalization is lowercase ASCII-alphanumeric
segments separated by one dash, and `final` handover requires the latest matching first-parent tag to be an RC for the
same core. A feature/bug line comes from its unique nearest local named line-branch fork point, and an exact override
cannot be combined with a handover mode. Every Git merge base participates in the fork-point comparison, and a tied
nearest pair fails. These rules are TestKit compatibility behavior, not release authorization.

After that decision, implementation still waits for:

1. Engineering Baseline acceptance of the release choreography/capability, authorization/credential,
   versioned-documentation, and release-budget/Central-resilience contracts named in `CONTEXT.md`;
2. issue #4's accepted Gradle 9 line and any explicitly required transition cell; and
3. an admitted red TestKit fixture using the unnamed test harness, followed by a green implementation and independent
   review.

Only then may a maintainer select the production plugin ID and publication coordinates. A passing local fixture grants
no publication, workflow, credential, remote-delivery, or adapter-rollout authority.
