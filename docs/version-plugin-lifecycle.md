# Git version lifecycle decision record

Status: maintainer decisions recorded. VERSION-5 implementation still requires fixture admission.
This record updates the lifecycle and query design in [ADR 0003](adr/0003-credentials-free-project-version-convention.md).
The [implementation plan](version-plugin-implementation-plan.md) controls slice admission.

## Invariants and ownership

One repository is one product with one lifecycle. Root, subprojects, and artifact variants share one version.
Ordinary identities are reproducible under protected history. An ordinary quality build may use `+<full SHA>`.
A released milestone, RC, or final has no build metadata and has an immutable annotated `v<version>` tag
pointing to the same commit. Annotation can link to qualification evidence. Signing is optional future work.

Protect the first-parent history of `main` and each `release/<major>.<minor>.x` line. Integrations preserve
the previous named-line tip as first parent. Merging the line into a feature and fast-forwarding that feature
back into the line violates this repository guardrail. Adapters enforce it.

The shared calculator uses local Git and performs read-only checks. Engineering Baseline owns shared release
choreography and authorization policy. Gradle Conventions owns the calculator and fixture evidence. Adapters
own clean-source and publication grants, tag creation and verification, remote tag and registry uniqueness,
external qualification, workflows, and adoption.

## Tag grammar and timing

- `stage/<core>/<stage>` is the protected, annotated anchor namespace. `<core>` is canonical `X.Y.Z`.
  Named quality stages are `milestone` and `candidate`. `bump` starts development on a higher core.
  `cut` records a pre-final handoff to the matching maintenance line.
- Release tags are `vX.Y.Z-m.N`, `vX.Y.Z-rc.N`, or `vX.Y.Z`, with canonical nonnegative stage distances.
- An optional protected annotated `version-policy/1` tag marks the historical cutover. On histories containing
  it by first parent, lightweight historical release tags qualify only strictly before it. At the marker and
  after it, annotation is required. With no marker, annotation is required throughout. Stage anchors always
  require annotation. Exact-release checks always require the matching annotated release tag.
- Malformed names, invalid tag types, or incompatible states in the reserved namespaces on the evaluated
  first-parent history fail with the tag name and violated rule. The namespaces are `stage/`,
  `version-policy/`, and `v` followed by a digit. Unrelated names and release tags reachable only by a side
  parent do not affect calculation.

For ordinary builds, anchors and final tags take effect on their first subsequent first-parent commit. The
tagged commit keeps its ordinary identity. For quality release calculations an anchor at HEAD is visible at
distance `0`. Adapters protect refs and make a state-changing tag visible before builds see its first eligible
descendant. A pure reader of current refs cannot detect a backdated tag or prove what an earlier checkout saw.

## Stage and line rules

- Development counts from repository start, the last final, or a later `bump`. Initial main development starts
  at `0.1.0-dev.1`. A main final ordinarily advances to the next minor and a maintenance final to the next patch.
  A completed final anchors the **next** cycle. Milestone and RC release tags leave stage distance unchanged.
- For the same core, quality stage progression is forward. `main` may skip milestone. Any supported stage
  anchor can start a strictly higher core from any stage. For example, `stage/2.0.0/candidate` selects
  `2.0.0-rc.0` for the release query at HEAD and `2.0.0-rc.1+SHA` on its first descendant.
  An explicit `bump` selects development and restarts its distance, so its first descendant is
  `2.0.0-dev.1+SHA`. A maintenance bump is in scope only if it can reuse this rule with the declared
  major/minor check. Projects own policies on required stages. Alpha and beta remain future extensions.
- Multiple quality anchors for the same core can share a commit. The release query selects the latest
  stage in stage order. A milestone-to-candidate promotion at HEAD changes the proposal from `m.0` to
  `rc.0` and preserves the ordinary identity. A matching final may coexist at that commit and closes the
  cycle for descendants. Different cores competing at one commit fail.
- A post-final maintenance cut uses the matching final as its implicit candidate anchor. After `v1.4.0`,
  the first main descendant is `1.5.0-dev.1+SHA` and the first `release/1.4.x` descendant is
  `1.4.1-rc.1+SHA`. Candidate numbering continues across unpublished commits.
- A pre-final cut requires an annotated `stage/1.4.0/cut` on the cut commit. It transfers release proposals
  for `1.4.0` to `release/1.4.x`. That line inherits any existing candidate anchor for the core, or starts
  candidate at distance zero at the cut. At and after the cut, the local release check on `main` rejects
  proposals for the transferred core. The first main descendant starts `1.5.0-dev.1+SHA`. Naming or
  fetching a branch never changes an ordinary main identity. Adapters enforce the protected cut and release
  authority, including for historical checkouts that cannot observe the cut on their first-parent history.
  Before fixture admission, pin whether a pure query on `main` at the cut commit reports the mathematical
  proposal for the transferred core or fails as ineligible. In either case `canRelease` fails there for that core.
- Feature and bug branches remain development-only with VERSION-4 lineage, normalized branch suffix, inherited
  core at the uniquely resolved named-line fork, and distance from that fork. Quality requests require a named
  main or compatible maintenance checkout.

## Gradle surface

| Surface | Contract |
| --- | --- |
| Ordinary `project.version` | Uniform SHA-bearing stage identity for root and subprojects. On a stage anchor, cut, or release tag commit it keeps the ordinary identity that preceded the tag. |
| `printReleaseVersion --quiet` | Prints one metadata-free line for the current quality-stage proposal, including `.0` at a quality anchor. Maintenance cycles supply implicit candidate proposals. `-Prelease.mode=final` explicitly requests the final core. Earlier stages are represented by their release tags once published. |
| `canRelease` | Defaults to `final`. `-Pversion.stage=milestone` or `candidate` requests a check of that release kind. Fail on ineligible stage or line, incorrect required RC evidence, or an existing local tag for the proposed identity, even when it points elsewhere. |
| Root project extension | Two RC-before-final settings, one for `main` (default required) and one for maintenance lines (default optional). These settings affect `canRelease` only. |

When RC is required for a final, the expected annotated RC tag must point to the exact candidate commit at
HEAD. The adapter may allow a maintainer to designate that commit with the RC tag without publishing an RC
artifact, for example after a documentation-only follow-up. The tag is evidence of source identity. The
adapter owns any separate qualification and publication evidence, including burned versions that lack a Git
tag. A local query or passing check grants no publication authority.

Keep interface details such as the extension name provisional until the fixture is admitted. Defer
`releaseStatus` to a separate follow-up after the calculator and checks are proven. The initial ScHelm/KlumAST
scope has no dependency on exact `release.version` or a temporary production interface.

## Later exact-build handoff

The adapter binds the query proposal to its source line and full commit SHA. A future exact build pins the
same source. It can locally recompute the expected identity and require a matching annotated tag at HEAD
before assigning the exact value uniformly. Reject a mixed exact-plus-query request. The adapter verifies
cleanliness, authorization, remote refs, registry availability, and any approved tag sequencing. Exact mode
and sequencing remain separately admitted in VERSION-7. Adapters that tag after publishing would need a
sequencing decision before using this path.

## TestKit evidence for admission

Agree exact outputs across real named Git histories through the existing test-only Gradle seam. Start with an
admitted red fixture that rebuilds an anchor tip before and after tagging, asserts identical ordinary root and
child versions, and proves query `.0` and descendant ordinary `.1`. Preserve the prior fixture expectations outside the
intentional tag validation change. Convert the VERSION-4 case that ignores `v9.9.9suffix` to a hard diagnostic
and preserve unrelated-tag coverage with a name outside the reserved namespaces. Fixtures using lightweight
historical finals need the explicit cutover or annotated fixture tags.

| Slice | Fixture evidence |
| --- | --- |
| VERSION-5 | Stable anchor-tip versions, single-line quality query, same-commit promotion, distinct ownership and distance through a pre-final cut, post-final maintenance candidate distance, bump reset and monotonicity, first-parent and no-release-tag-reset behavior, historical marker boundary and hard diagnostics. |
| VERSION-6 | Final query and `canRelease` default, direct maintenance final, branch-specific RC defaults and overrides, exact RC type and target, existing identity rejection, same-commit RC/final and next-cycle identity. |
| VERSION-7, separately admitted | Exact-mode sequencing and rejection of missing, lightweight, or wrong-commit tags, incompatible or detached checkouts, and mixed query/override inputs. |

Use ADR 0003's read-only and no-network assertions on new paths. Ref visibility, remote uniqueness, and
qualification belong to adapter evidence during authorized adoption.
