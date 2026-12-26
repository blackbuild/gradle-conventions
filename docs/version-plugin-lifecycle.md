# Git version lifecycle decision record

The maintainer accepted these lifecycle rules for Takt's first release.
This record updates the lifecycle and query design in [ADR 0003](adr/0003-credentials-free-project-version-convention.md).
The [implementation plan](version-plugin-implementation-plan.md) controls slice admission.

## Invariants and ownership

One repository is one product with one lifecycle. Root, subprojects, and artifact variants share one version.
Version calculation is reproducible for a commit, its branch context, and its protected lifecycle refs.
Development identities contain `+<full SHA>`. Milestone, RC, and final identities have no build metadata.
A released version has an immutable annotated `v<version>` tag pointing to the same commit. Annotation can
link to qualification evidence. Tag signing is optional future work.

Protect the first-parent history of the primary branch and each `release/<major>.<minor>.x` line. Integrations preserve
the previous named-line tip as first parent. Merging the line into a feature and fast-forwarding that feature
back into the line violates this repository guardrail. Adapters enforce it.

The shared calculator uses local Git and performs read-only checks. Engineering Baseline owns shared release
choreography and authorization policy. Takt owns the calculator and fixture evidence. Adapters
own clean-source and publication grants, tag creation and verification, remote tag and registry uniqueness,
external qualification, workflows, and adoption.

## Why Takt uses first-parent history

Each named release line owns its lifecycle. Takt reads stage anchors and release tags along the first-parent
history of the primary or maintenance line. A merge counts as one commit on the receiving line. Commits reachable
only through a side parent, and tags on those commits, cannot reset the stage or replace its anchor.
With the merge convention described above, Git follows the receiving line's previous tip at each merge.
[Git documentation for `--first-parent`](https://git-scm.com/docs/git-log).

For example, `main` is at `1.1.0-rc.5` and `release/1.0.x` releases `1.0.1` with an annotated `v1.0.1` tag.
If the next commit on `main` is an untagged merge of that maintenance line, a clean build reports `1.1.0-rc.6`.
The previous `main` tip is the merge's first parent, so Takt counts one more commit from the existing `1.1.0`
candidate anchor. The side-parent `v1.0.1` cannot become `main`'s predecessor and restart its proposals at
`1.1.0-rc.1`. The rule works the same way when maintenance receives a merge from `main`. The maintenance line
keeps its own patch cycle even when the incoming commits carry newer primary-line tags.

An explicit stage anchor records the intended core, stage, and starting commit. Protected annotated tags record
those anchors and exact release identities. The named checkout or a validated `referenceBranch` on a detached
checkout tells Takt which lifecycle to evaluate. With the same commit, branch context, and protected refs, a clean
branch-derived build can reproduce the version. An eligible annotated release tag at HEAD identifies an exact clean
rebuild independently of branch context. See [checkout context](#checkout-context-and-gradle-surface).

### Why Takt uses its own calculator

- **Nebula Release.** The SemVer strategy in 19.0.6 uses the nearest matching version tags from `git describe`
  without restricting ancestry to first parents. A merged side-parent tag can therefore supply a version base.
  Nebula Release also supplies a Gradle project version. Takt owns that version across the build and deliberately
  [rejects the Nebula Release project plugins](#checkout-context-and-gradle-surface), even when their versions agree.
  [Nebula's version lookup](https://github.com/nebula-plugins/nebula-release-plugin/blob/5bc67fc3bbf437c7cddbe9fb0d77b723124f21ed/src/main/groovy/nebula/plugin/release/git/semver/NearestVersionLocator.groovy#L74-L105),
  [Git arguments](https://github.com/nebula-plugins/nebula-release-plugin/blob/5bc67fc3bbf437c7cddbe9fb0d77b723124f21ed/src/main/groovy/nebula/plugin/release/git/command/GitReadCommand.groovy#L106-L129),
  [version assignment](https://github.com/nebula-plugins/nebula-release-plugin/blob/5bc67fc3bbf437c7cddbe9fb0d77b723124f21ed/src/main/groovy/nebula/plugin/release/git/base/ReleasePluginExtension.groovy#L65-L76).
- **Reckon.** Reckon 2.0.0 offers credential-free version inference from local Git state. It walks the reachable
  commit graph for base selection and counts distance across that graph, so merged side-parent tags and commits
  can affect the result. Reckon also accepts lightweight version tags. Takt requires annotations for its lifecycle tags.
  [Reckon 2.0.0 source archive (`GitInventorySupplier.java`)](https://git.sr.ht/~ajoberstar/reckon/archive/dda750e0952169e3337d9bd43ed5dd130d30fb83.tar.gz).

## Selecting the primary branch

The primary branch defaults to `main`. This setting selects `master` when committed in the root
`gradle.properties`.

```properties
takt.version.primaryBranch=master
```

For a qualification run, `-Ptakt.version.primaryBranch=master` can override the committed value.
Takt reads the effective Gradle project property during root plugin application. Before application
returns, Takt assigns the ordinary version to the root and all subprojects. The root script body and
plugins applied after Takt can read these versions immediately. Code that needs the explicitly
selected final version reads it after the adapter calls `versionPolicy.buildFinal(...)`.

An explicit value must be a case-sensitive literal local-branch short name, such as `master` or
`integration/trunk`. Blank values, whitespace, full refs, revision expressions, globs, and
`release/<major>.<minor>.x` names fail during configuration with a diagnostic naming the property.
In Git-only mode, when branch-derived calculation or release preflight needs that primary line, Takt requires
the corresponding direct local branch ref under `refs/heads/`; a symbolic alias, tag, or remote-tracking
ref cannot satisfy it. Otherwise, such as for an exact annotated detached rebuild, only the property's
syntax is required. When the property is omitted, the default keeps the existing behavior, including
maintenance builds with only their maintenance ref available locally.

The selected branch has the primary lifecycle, including the primary RC policy (`requireMainRc`).
Feature inheritance considers that branch and the eligible maintenance refs. The
[checkout context](#checkout-context-and-gradle-surface) determines which refs can supply that evidence.

## Tag grammar and timing

- `stage/<core>/<stage>` is the protected, annotated anchor namespace. `<core>` is canonical `X.Y.Z`.
  Named quality stages are `milestone` and `candidate`. `bump` starts development on a higher core.
  `cut` records a pre-final handoff to the matching maintenance line.
- Release tags are `vX.Y.Z-m.N`, `vX.Y.Z-rc.N`, or `vX.Y.Z`, with canonical nonnegative stage distances.
- The reserved namespaces are `stage/`, `version-policy/`, and `v` followed by a digit. Validate reserved
  refs on the evaluated first-parent history. Malformed names, invalid tag types, and incompatible states
  fail with the tag name and violated rule. Unrelated tags and tags on side-parent commits are ignored.
- The optional `version-policy/1` tag establishes a hard cutover. Its effect is limited to first-parent
  paths that contain its target. Without it on the evaluated path, validate the full first-parent history
  under the ordinary rules.

For a branch-derived build, an explicit stage anchor at HEAD selects the stage and core at distance `0`. Adding an anchor or
promoting the same commit can therefore change its ordinary identity. This is a deliberate transition recorded
by a protected immutable ref. A final closes the old cycle and anchors the next cycle on its first subsequent
first-parent commit. Adapters make transition refs visible before builds that are meant to observe them. A pure
reader of current refs cannot detect a backdated tag or prove what an earlier checkout saw.

## Migrating an existing repository

The adapter owner chooses a cutover commit and protects two annotated tags on it. The policy tag
`version-policy/1` must peel to a commit and share that commit with exactly one stage anchor.

| Anchor at the marker | Cutover commit | First first-parent descendant |
| --- | --- | --- |
| `stage/2.0.0/bump` on the primary branch | `2.0.0-dev.0+SHA` | `2.0.0-dev.1+SHA` |
| `stage/2.4.0/cut` on the primary branch | `2.5.0-dev.0+SHA` | `2.5.0-dev.1+SHA` |
| The same `stage/2.4.0/cut` on `release/2.4.x` | `2.4.0-rc.0` | `2.4.0-rc.1` |

These are branch-derived versions for clean, untagged builds. A bump starts a primary lifecycle. A cut
also establishes the matching maintenance line and its candidate anchor. The anchor chooses the
starting core independently of all earlier releases and stages. The marker alone, a stage anchor on
another commit, or multiple stage anchors on the marker commit fail validation.

Stages and releases strictly before the cutover commit are excluded from lifecycle validation,
distance, and anchor selection. For example, a historical `v1.0` on an earlier first-parent commit
can remain in place. All local release tag names still reserve their identities for `canRelease`
and `buildFinal`, wherever the tag points. The cutover commit itself and subsequent first-parent
commits use the strict name, annotation, and lifecycle rules. With an active cutover, a reserved ref
that cannot peel to a commit fails because it cannot be placed relative to the cutover.

`version-policy/1` is the sole cutover marker in unreleased Takt. Consumers apply the existing
plugin ID and set `takt.version.primaryBranch` if their primary branch has a name other than `main`.
The adapter owner qualifies the chosen core, visibility of the primary branch and tags, and downstream
versions before adopting, including checking remote and registry identity availability.
Takt reads the local refs and provides TestKit evidence. The adapter owns
creating and protecting the tags and rolling out the change under Engineering Baseline's shared policy.

## Stage and line rules

- Development counts from repository start, the last final, or a later `bump`. Initial primary development starts
  at `0.1.0-dev.1`. A primary final ordinarily advances to the next minor and a maintenance final to the next patch.
  A completed final anchors the **next** cycle. Milestone and RC release tags leave stage distance unchanged.
  An annotated milestone or RC tag must match the first-parent distance from the applicable anchor for
  its own core and stage. This includes implicit maintenance candidate anchors from a cut or matching
  final. With an active cutover, a prerelease tag requires an applicable anchor at or after the marker.
  Under the ordinary full-history rules, a tag without an applicable anchor keeps its exact identity.
  At promotion, a milestone tag
  uses the milestone anchor even if a candidate anchor controls the branch-derived version.
- For the same core, quality stage progression is forward. The primary line may skip milestone. Any supported stage
  anchor can start a strictly higher core from any stage. For example, `stage/2.0.0/candidate` selects
  `2.0.0-rc.0` at HEAD and `2.0.0-rc.1` on its first descendant.
  An explicit `bump` selects development at `2.0.0-dev.0+SHA` and restarts its distance. A maintenance bump is in scope only if it can reuse this rule with the declared
  major/minor check. Projects own policies on required stages. Alpha and beta remain future extensions.
  Once a core enters candidate, a later candidate anchor for that core is invalid. This includes candidate
  cycles started implicitly by a cut or matching final. An explicit candidate anchor can establish the
  cycle before the cut or on the cut commit itself.
- Multiple quality anchors for the same core can share a commit. Branch calculation selects the latest
  stage in stage order. A milestone-to-candidate promotion at HEAD changes the branch-derived version
  from `m.0` to `rc.0`. An eligible release tag at HEAD takes precedence for the build identity. A matching
  final may coexist at that commit and closes the cycle for descendants. Different cores competing at one
  commit fail.
- A post-final maintenance cut uses the matching final as its implicit candidate anchor. After `v1.4.0`,
  the first primary descendant is `1.5.0-dev.1+SHA` and the first `release/1.4.x` descendant is
  `1.4.1-rc.1`. Candidate numbering continues across unpublished commits.
- A pre-final cut requires an annotated `stage/1.4.0/cut` on the cut commit. It transfers release proposals
  for `1.4.0` to `release/1.4.x`. That line inherits any existing candidate anchor for the core, or starts
  candidate at distance zero at the cut. At the cut commit, the branch-derived version on the primary line starts at
  `1.5.0-dev.0+SHA` and the primary line can no longer release the transferred core. Its first descendant starts at
  `dev.1`. The maintenance ref itself has no effect on the primary version calculation.
  Adapters enforce release authority, including for historical checkouts that cannot
  observe the cut on their first-parent history.
- A maintenance branch needs a matching pre-final cut or final tag on its first-parent history before it can
  produce a branch-derived version. A standalone milestone, candidate, or bump anchor does not establish
  the line. An eligible exact release tag can still identify a tagged build without a matching handoff.
- Feature and bug branches remain development-only with VERSION-4 lineage, normalized branch suffix, inherited
  core at the uniquely resolved named-line fork, and distance from that fork. Validate reserved tags on the
  checkout's first-parent history. Calculate the inherited core using the first-parent prefix ending at the
  fork and the cutover policy visible there. A marker after the fork starts the lifecycle for later tag
  validation. The inherited core still comes from the named line at the fork.
  Quality requests require a primary or compatible maintenance branch context.

## Checkout context and Gradle surface

On a clean worktree, an eligible annotated release tag at HEAD supplies the exact build version on both named and detached checkouts.
When several tags represent stages of the same core, final wins over RC, and RC over milestone. Conflicting cores
or different numbers for the same stage at HEAD fail with the tag names. Exact identities come from eligible
annotated release tags.

In Git-only mode with no eligible release tag, a named checkout uses its checked-out branch. A detached checkout requires
`-PreferenceBranch=<branch>`. The named local branch must have HEAD on its first-parent history. Reject a
conflicting `referenceBranch` on a named checkout. At an untagged pre-final cut, the same SHA can rebuild as
`1.5.0-dev.0+SHA` with `referenceBranch=main` or `1.4.0-rc.2` with `referenceBranch=release/1.4.x`.

For example, A has a `stage/1.4.0/candidate` anchor and both `v1.4.0-rc.0` and `v1.4.0`. Both a named
`main` build and a detached build of A report `1.4.0`. The first untagged first-parent successor on `main`
reports `1.5.0-dev.1+SHA`.

### GitHub Actions

`takt.version.ci=auto` is the default. It selects the GitHub reader when `GITHUB_ACTIONS=true` and otherwise
uses Git-only mode. Set `takt.version.ci=github` to require GitHub context or `takt.version.ci=off` to use
Git-only mode regardless of the environment.

For `GITHUB_EVENT_NAME=push`, the reader requires `GITHUB_REF=refs/heads/<branch>`. Its branch must
match `GITHUB_REF_NAME`, any named checkout and any supplied `referenceBranch`. `GITHUB_SHA` must match
the full actual HEAD SHA.

A detached checkout needs a direct local tracking ref `refs/remotes/<remote>/<branch>` whose first-parent
history contains HEAD. Feature inheritance can use direct primary and maintenance refs under
`refs/heads/` or `refs/remotes/`. A local ref and matching tracking refs must agree on their tip.
Matching refs from several remotes are valid when they point to the same commit. Symbolic aliases
provide no evidence. Takt reads refs already present in the checkout. The adapter supplies the required
refs, complete history and lifecycle tags.

For `GITHUB_EVENT_NAME=pull_request`, use the [GitHub merge checkout](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#pull_request).
The reader requires `GITHUB_REF=refs/pull/<id>/merge` with a positive decimal ID without leading zeros,
literal branch names in `GITHUB_BASE_REF` and `GITHUB_HEAD_REF`, and `GITHUB_SHA` equal to the full actual
HEAD SHA. HEAD must have exactly two parents.

The target in `GITHUB_BASE_REF` must be the configured primary branch or a maintenance branch. Any supplied
`referenceBranch` must match the target. At least one direct target tracking ref must be present in the
checkout, and any direct refs for the target must agree on their tip. The merge's first parent must be on
the first-parent history of that tip. The lifecycle core comes from the tested parent, even if the target
tracking ref has advanced.

The root and subprojects use `<core>-dev.pr.<id>+<full HEAD SHA>`, including on a named checkout or at
a valid release tag. A dirty checkout adds `.uncommitted` before `+`. Protected tag validation still
applies. Both `canRelease` and `versionPolicy.buildFinal` reject pull request builds before selecting a
release version. Tag pushes, source-head PR checkouts, feature-branch PR targets and other GitHub event
types are unsupported.

### Dirty checkouts

Tracked changes, including staged changes, and new unignored files mark the ordinary build identity.
For an ordinary development version, insert `.uncommitted` immediately before `+<full SHA>`.
When the selected identity would otherwise be a metadata-free milestone, candidate, or exact tagged version,
use `<selected-core>-dev.uncommitted+<full SHA>`. This preserves the selected core in named and detached
checkouts, including when a final tag closes the cycle. Apply the same version to every project and
`printVersion`. Restoring a clean worktree restores the clean identity. All checkout-context and lifecycle
validation still applies.

The convention invokes `git status` directly, with optional locks and the filesystem-monitor hook disabled.
It assumes trusted Git configuration, including any configured clean filters Git can run when comparing
worktree contents with the index.

Both `canRelease` and `buildFinal` reject a dirty worktree through the same local preflight, without printing
a proposed version or selecting an exact final. `canRelease` checks the worktree when the task runs, and
`buildFinal` checks it when selecting the final version during configuration. This check keeps the identity
consistent with its source. Adapters own clean-source authorization and publication guards.

| Surface | Contract |
| --- | --- |
| `project.version` and `printVersion` | One value for root and subprojects. `printVersion --quiet` prints that value on one stdout line. At an untagged candidate anchor with a clean worktree, the build prints `rc.0`. |
| `canRelease` | Defaults to `final`. `-Pversion.stage=milestone` or `candidate` checks the current release kind. On success, print the proposed metadata-free version on one line. Fail for ineligible stage or line, incorrect required RC evidence, or an existing local tag for the proposed identity, even when it points elsewhere. |
| Root project extension | `requireMainRc` controls the configured primary line (default required). `requireMaintenanceRc` controls maintenance lines (default optional). These settings control local preflight. |

Apply `com.blackbuild.takt.version` to the root project only. Takt assigns the selected version to every
project when applied. After project evaluation, including `afterEvaluate` actions, each project's version
must match the value reported by `printVersion`. Remove or reconcile competing assignments before this
check. Move version assignments out of later lifecycle callbacks. Use full project configuration to verify
every subproject's build logic.

Remove Nebula Release before adopting Takt. Applying `com.netflix.nebula.release`, `nebula.release`, or
`com.netflix.nebula.release-base` to any project fails configuration even if the versions agree. The check
covers these project plugin IDs. Nebula's experimental settings plugin is outside this check.

`canRelease` evaluates the branch lifecycle independently of tag precedence for the build identity.
A named checkout uses its checked-out branch. A detached checkout can supply a validated `referenceBranch`
for Git-only preflight even when a release tag supplies the build version. A validated GitHub branch push
uses the same logical branch for preflight as for version calculation. A tag alone supplies no branch context.

A milestone or candidate request must match the current stage and proposes the branch-derived stage version
at HEAD, including its first-parent distance. A final request proposes the active branch core with no stage
suffix. When RC evidence is required, the expected tag is `v<current candidate version>`. It must be annotated
and point to HEAD. An RC for a different candidate number or an earlier commit does not qualify. The proposed
version's own local tag blocks release even when it points elsewhere. On any failure, print a diagnostic and no
version line.

The VERSION-6 fixtures use these examples. Each row assumes the proposed identity is locally unused unless
the row says otherwise.

| Branch state at HEAD | Request | Expected result |
| --- | --- | --- |
| `main` at the `stage/2.0.0/milestone` anchor | `milestone` | Prints `2.0.0-m.0`. |
| `main` at the `stage/2.0.0/candidate` anchor | `candidate` | Prints `2.0.0-rc.0`. A `milestone` request fails because the current stage is candidate. |
| Same candidate anchor, with only `v2.0.0-m.0` at HEAD | `candidate` | Prints `2.0.0-rc.0` while `printVersion` still reports `2.0.0-m.0`. |
| Same candidate anchor, with annotated `v2.0.0-rc.0` at HEAD | Default (`final`) | Prints `2.0.0`. A `candidate` request fails because its identity is used. |
| Detached at the same RC-tagged commit, with or without a valid `referenceBranch=main` | Default (`final`) | With the branch context, prints `2.0.0`. Without it, fails. In both cases `printVersion` reports `2.0.0-rc.0`. |
| Same candidate anchor, with RC required and the expected tag missing, lightweight, or on another commit | Default (`final`) | Fails and names `v2.0.0-rc.0`. A lightweight tag can fail at configuration under the annotation policy before preflight runs. |
| Same candidate anchor, with both annotated `v2.0.0-rc.0` and an existing local `v2.0.0` | Default (`final`) | Fails because the final identity is used. |
| `main` at `2.0.0-dev.1`, with the main RC requirement disabled | Default (`final`) | Prints `2.0.0`. |
| `release/2.0.x` at `2.0.1-rc.2`, with the default maintenance policy and no RC tag | Default (`final`) | Prints `2.0.1`. |

On the same-commit milestone-to-candidate row, publishing the RC from that commit would need an explicit
exact-build path. The ordinary candidate version is available on the first untagged descendant. An adapter
may allow a maintainer to designate a commit with the RC tag without publishing an RC artifact, for example
after a documentation-only follow-up. The tag is evidence of source identity. The adapter owns qualification
and publication evidence, including burned versions that lack a Git tag. A passing local check grants no
publication authority.

Keep interface details such as the extension name provisional until the fixture is admitted. Defer
`releaseStatus` to a separate follow-up after the calculator and checks are proven. The initial ScHelm/KlumAST
scope has no dependency on a general exact-version override or a temporary production interface.

## Later final-build handoff

The project-owned release entry point, provisionally `buildFinal`, supplies the expected full commit SHA,
named release line, and final version to `versionPolicy.buildFinal(commit, line, version)` during root project
configuration. The adapter configures its RC policy first and calls this method before configuring consumers
of the final version. The convention checks the live checkout and runs the same local final preflight used by
`canRelease`. On success, the root and subprojects receive the preflight proposal, which `printVersion` also
reports. An ordinary invocation continues to use the ordinary build identity.

Final selection requires a named checkout of the expected primary or maintenance line. A detached checkout
with an annotated final tag uses ordinary version selection for rebuilds. The inputs describe the adapter's
expectations. Each selection validates current Git facts and policy in the same invocation, so earlier
`canRelease` output cannot substitute for missing or changed evidence. The task and the mechanism for
supplying the three inputs belong to the adapter.

The adapter owns clean-source and publication grants, artifact selection, remote and registry checks, and
creation of the annotated final tag after successful publication. A preexisting tag is unnecessary for the
first exact final build. It identifies later detached rebuilds.

## TestKit evidence for admission

Agree exact outputs across real Git histories through the existing test-only Gradle seam. Start with an admitted
red fixture proving the same root and child version as `printVersion --quiet` at a candidate anchor (`rc.0`) and
its first descendant (`rc.1`). Preserve earlier fixture expectations outside intentional behavior changes.
Convert the VERSION-4 case that ignores `v9.9.9suffix` to a hard diagnostic and preserve unrelated-tag coverage
with a name outside the reserved namespaces.

### Hard cutover fixtures

Use real Git tags and assert both the Git policy diagnostics and the configured Gradle version.

| History | Expected result |
| --- | --- |
| Malformed `v1.0` before a valid marker and bump | Main starts at `2.0.0-dev.0+SHA` and advances to `dev.1`. The same malformed history fails without the marker. |
| Marker and `stage/2.4.0/cut` after an earlier candidate anchor | Main starts `2.5.0-dev.0+SHA` and maintenance starts `2.4.0-rc.0`. Verify descendants, detached branch references, and exact annotated detached rebuilds. |
| Historical finals use the new core or a higher core | The explicit bump selects its own core. Preflight still rejects a reused local version. |
| Invalid tag names or types, missing or competing cutover anchors, backward transitions, or prerelease tags without the right anchor and distance | Fail with a tag-specific diagnostic. Include the marker commit and later commits. |
| Cutover on a merged side parent, or reserved release and stage tags reachable only by a side parent after cutover | The evaluated line retains its first-parent policy and state. |
| Feature fork before or at the marker | Use the policy visible on the named-line fork prefix for the inherited core. |

| Slice | Fixture evidence |
| --- | --- |
| VERSION-5 | Ordinary stage identity and stdout, same-commit promotion, pre-final cut viewed from both lines, post-final maintenance candidate distance, bump reset and monotonicity, first-parent distance and no reset from prerelease tags, and hard diagnostics. Cover detached rebuild with a local branch context, missing or incompatible refs, and conflicting tags. Assert milestone, RC, and final tag precedence in named and detached checkouts, plus the first untagged successor after a final. |
| VERSION-6 | `canRelease` default and success stdout, the proposal table above, branch-specific RC defaults and overrides, exact RC type and target, and existing identity rejection. |
| VERSION-7 | Adapter-owned final build on main and maintenance, with uniform versions during configuration. Reject mismatched SHA, line, version or release kind, changed RC evidence, detached final selection, and a used final identity. Verify that a tagged detached rebuild still uses ordinary version selection. |
| VERSION-8 | Mark tracked and untracked changes, restore the clean identity, and verify root, subproject, and `printVersion` agreement. Cover ordinary milestone and candidate builds, exact tagged builds including detached checkouts, and dirty rejection through both local preflight entry points. |
| CUTOVER-1 | Replace the VERSION-5 historical tag exception with the hard cutover fixture matrix above. |
| PRIMARY-LINE-1 | Exercise a committed `master` property at the cutover floor and first descendant, application-time root and child versions, fork selection with a decoy `main`, pre-final cuts and release preflight, invalid refs and detached context, and cache invalidation for a `-P` override and changes to the selected ref. |

Use ADR 0003's read-only and no-network assertions on new paths. Ref visibility, remote uniqueness, and
qualification belong to adapter evidence during authorized adoption.

## VERSION-9 compatibility evidence

Run the Gradle **9.7.1** wrapper with both Java 17 and Java 21 installed. The `test` lane launches
TestKit on Java 21 and `testOnJava17` launches it on Java 17. The plugin targets Java 17 bytecode.
The same committed fixture checks the nested Gradle version, its JVM major version, and
`2.0.0-rc.0` for the root, child, and `printVersion` in both lanes.

See the [contributor testing guide](agents/testing.md) for the module verification commands.
The POSIX TestKit audit rejects every Git invocation outside the approved argument forms for
`rev-parse`, `rev-list`, `for-each-ref`, `symbolic-ref`, `show-ref`, `merge-base`, and
`status` with optional locks and the filesystem monitor disabled. The convention disables Git lazy fetching
and allows zero Git transport protocols. Fixtures verify a silent loopback origin, unchanged Git
and source files, and no fixture credential exposure in output, the Git audit, or fixture files.
The fixture compares evaluated models with and without the convention. It verifies that the
plugin adds only `versionPolicy`, `printVersion`, and `canRelease` to the root, with no change
to the child model and no repositories, dependency
configurations, or additional plugins for publication, signing, registries, tagging, or
workflow orchestration. Source review confirms the convention installs no dependency-resolution rules.
The trusted Git configuration assumption above still applies.

On an unchanged checkout, `printVersion` reuses the configuration cache. Changes to HEAD, the
checked-out branch, relevant branch and tag refs, and Git status invalidate the cached configuration
when they change a recorded Git result. The effective `takt.version.primaryBranch` property is also a
configuration input. The ordinary version reflects configuration-time Git state.
`canRelease` still checks for a dirty worktree at task execution, including when a preceding task
changes it after cache reuse. The fixture's adapter-owned final selection reuses configuration on
the same inputs and rejects stale RC evidence or a dirty worktree. Consumer tasks can capture the
configured version as a value. The legacy fixture task that dereferences `Project` from its task
action runs outside configuration cache, as does any consumer task that uses that unsupported
Gradle pattern.
