# Git version lifecycle decision record

Status: maintainer invariants recorded below. The calculation rules are recommendations pending approval.
This record proposes a focused revision to [ADR 0003](adr/0003-credentials-free-project-version-convention.md).
Its earlier examples of numbering from release tags and requiring an RC before every final describe the prior design.
The [implementation plan](version-plugin-implementation-plan.md) controls slice admission.

## Accepted invariants

- A repository is one product with one lifecycle and version. Root, subprojects, and artifact variants share the identity.
- Ordinary clean identities are reproducible under protected history. A quality build may use `+<full SHA>`.
  A released milestone, RC, or final has no build metadata and has an immutable annotated `v<version>` tag
  pointing to the same commit. Signing is optional future work.
- Distance comes from the applicable stage anchor. Published milestone and RC tags never advance the counter.
- Protect the first-parent history of `main` and each `release/<major>.<minor>.x` line from rewrites. Integrations
  preserve the previous named-line tip as first parent. Merging the line into a feature and fast-forwarding the line
  back into that feature violates this guardrail. Repositories and adapters enforce it.
- Stage entry on `main` uses protected tags and preserves ordinary identities already calculated. Maintenance lines
  support direct finals and can calculate candidates even if no candidate is ever released.
- The shared calculator is pure and local. Engineering Baseline owns shared release choreography and authorization
  policy. Gradle Conventions owns the calculator and its test evidence. Adapters own clean/publish grants, tag
  creation and verification, remote tag and registry uniqueness, release workflows, and adoption.
- The initial ScHelm/KlumAST scope is deterministic ordinary builds and four explicit query modes. It has no
  dependency on exact `release.version` support or a temporary production interface.

## Recommended lifecycle

### Tag grammar and activation

Reserve a dedicated namespace for anchors. A proposed grammar is `stage/<core>/<stage>`, where `core` is a
canonical numeric `X.Y.Z` and `stage` on `main` is `milestone` or `candidate`. Recommend annotated anchors for
consistent local validation, with each anchor immutable and unique for its core and stage. Actual releases use the
disjoint `v<version>` namespace. Example prerelease spellings are `vX.Y.Z-m.N` and `vX.Y.Z-rc.N`, with canonical
positive integers. Finals use `vX.Y.Z`. These examples need spelling approval.

An anchor is eligible only when its target is a **strict first-parent ancestor** of the evaluation commit. The
first subsequent commit has distance 1. Stage entry should tag the protected line tip before its next first-parent
commit becomes visible to ordinary builds. A same-tip anchor adds no ordinary effect at that tip. The adapter must
prevent backdating anchors to an earlier commit once a descendant on that line has been exposed to builds, and must
make the tag available to builds from the first eligible descendant onward. Apply the same timing guardrail to
state-changing final tags under the new rules. A pure reader of current refs cannot detect a late tag on an old
commit, prove refs were present in earlier checkouts, or establish that history protection was followed. Tagger times
and Git-graph heuristics cannot supply those guarantees.

For example, consider first-parent commits A → B → C. Publish the stage anchor at B before exposing C. Rebuilding
A or B yields its previous ordinary identity, and C is numbered 1 in the new stage. Adding the first anchor at B
after C was exposed violates the repository guardrail even though its current local graph looks identical.

### Stages and branch behavior

| Line | Recommended progression | Stage anchor and core |
| --- | --- | --- |
| `main` | Development → optional milestone → candidate → final. Allow development to skip milestone. Require candidate stage for a main final, with no published RC prerequisite. | Development starts at the initial boundary or the preceding completed cycle. Milestone and candidate each have an explicit anchor for the current core. Preserve the existing next-minor default. |
| `release/<major>.<minor>.x` | Development supports candidate and final queries at eligible commits. A direct final works with zero prior candidate tags. | Use the maintenance cycle boundary as the implicit anchor for both development and candidate numbering. The prior final closes its cycle and establishes the next patch cycle's boundary. Start from an existing compatible final, as in VERSION-4. |
| Feature or bug branch | Development only. | Keep VERSION-4's uniquely resolved named-line fork point, inherited core at the fork, and distance from the fork. The fork point anchors feature development. |

Use first-parent distance within the applicable stage even when milestone or RC releases are skipped. A completed
final is a cycle boundary and supplies a subsequent implicit development anchor. This is a fixed lifecycle role,
independent of how many other release tags exist. A final at HEAD leaves that commit in its current cycle under
the proposed strict activation rule. The next first-parent commit starts the next core at distance 1. Preserve
initial untagged main numbering by treating the boundary before the first commit as the implicit initial anchor.

For a core, allow one forward entry per stage. Reject recognized conflicting or out-of-order anchors on the
evaluated line. A candidate anchor ends milestone eligibility for that core. Closing a cycle prevents reuse of
its anchors in the next cycle. Side-parent tags have no effect. If a maintenance line forks at the matching final,
it inherits that completed core and can query releases of the next patch starting with its first subsequent commit.

### Gradle outputs

| Surface | Recommended meaning |
| --- | --- |
| Ordinary `project.version` | Uniform version with the active stage and its distance, plus the full HEAD SHA. Examples are `X.Y.Z-dev.D+SHA`, `X.Y.Z-m.D+SHA`, and `X.Y.Z-rc.D+SHA`. An actual release tag at HEAD does not select exact mode. Retain the feature suffix and defer dirty marking to its planned slice. |
| `printReleaseVersion --quiet -Prelease.mode=dev` | Prints the ordinary value, including any stage suffix and metadata. |
| `milestone` | Prints the metadata-free milestone for the active main milestone stage. |
| `candidate` | Prints the metadata-free RC for the active main candidate stage or the current maintenance cycle. |
| `final` | Prints the metadata-free core on eligible main candidate-stage commits and eligible maintenance commits, including direct maintenance finals. |

A successful query prints one version line. An unsupported or ineligible request fails before version stdout.
Queries leave the ordinary project model unchanged. A query is deterministic at a commit, including after creation
of its matching release tag. The same final may be proposed at several eligible commits. A conflicting local tag
for the exact proposal must fail the exact-build validation. Query output supplies neither reservation nor
publication authorization.

### Query and exact-build handoff

1. **Query.** From a named checkout with complete local history and the required refs, calculate one proposal.
   The adapter binds it to the full commit SHA and source line. A successful query proves the proposal follows
   the calculator's rules for the refs observed locally.
2. **Exact build.** Recommend deferring `release.version` to a later, separately admitted slice. For this future
   path, the adapter pins the same commit and line, checks clean and authorized source, and ensures the matching
   annotated tag is present before exact mode. The calculator can recompute the expected identity from the
   requested value's kind, confirm matching local `v<version>` tag type and peeled HEAD, reject absent or
   conflicting local evidence, and assign the exact value uniformly. A query and exact override in the same
   invocation remain ambiguous and fail. The adapter verifies protected remote refs, uniqueness and registry
   availability, secures the publish grant, and performs tag and release operations under its approved policy.
   Local evidence cannot establish any of those external facts. An adapter that presently tags after publishing
   needs a separately approved sequencing decision before using this proposed exact path.

Keep the interface at one version assignment and one version-only query. The adapter binds its own evidence to a
commit and line using Git. The calculator needs no provenance object, publication status, or policy switches.

## Maintainer decisions before implementation

1. Approve the anchor namespace, exact stage tokens, and canonical milestone spelling. Confirm annotated anchors
   and whether existing lightweight release tags are eligible solely as historical bootstrap inputs. New released
   identities require annotation.
2. Approve main transition skips, main final eligibility without a published RC, and the proposed activation rule
   for anchors and final boundaries. Confirm the adapter's no-backdating and ref-visibility guardrail.
3. Decide whether a completed final can supply an implicit anchor for the **next** cycle, as recommended, or
   whether every new cycle needs a dedicated anchor independent of release tags. If a separate anchor is required,
   approve its grammar and how maintenance cycles start before VERSION-5.
4. Approve a single historical-input rule that keeps the delivered VERSION-1 through VERSION-4 expectations.
   Those fixtures use lightweight historical finals. Confirm whether any supported history requires keeping
   final-at-HEAD behavior. Approve the next core policy, including any major-core change needed by the first
   cohort beyond the existing next-minor default.

Exact-build sequencing and exact override support can wait for VERSION-7. The first consumer cohort requires
approval of the ordinary and query contract through VERSION-6.

## Functional evidence for admission

Agree exact expected strings against real Git histories across the existing test-only Gradle seam. Start
VERSION-5 implementation only after an admitted red TestKit fixture fails for the intended missing behavior.
Stage the remaining cases red-first with the behavior they admit.

| Slice | Fixture evidence |
| --- | --- |
| VERSION-5 | Rebuild a main commit before and after a same-tip anchor is added and assert identical root/child versions. Verify the first descendant is numbered 1. Repeat across milestone → candidate. Place a real annotated prerelease on the path and another tag on a merged side parent. Assert stage distance across unpublished commits, no reset from release tags, exact single-line query stdout, and unchanged project versions. Cover maintenance candidates with no RC tags, malformed or unavailable mode, feature quality-query rejection, and conflicting anchors. Preserve the VERSION-1 through VERSION-4 regression cases. |
| VERSION-6 | A maintenance commit with no prior RC returns its exact patch under `final`. A main final follows the approved prerequisite. Adding the matching final at HEAD leaves ordinary and query identities unchanged under the proposed activation rule; its next first-parent commit starts the next cycle. Include an ineligible checkout and an incompatible maintenance line. |
| VERSION-7, separately admitted | Exact value succeeds only with compatible local evidence. Reject missing, lightweight, or wrong-commit tags, incompatible or detached checkouts, and mixed query/override inputs. An ordinary build at the same tagged commit retains its SHA-bearing value. |

Use ADR 0003's read-only and no-network assertions on the new query paths. The activation fixtures prove behavior
with the correct local refs. Backdate prevention and ref distribution need adapter evidence during authorized adoption.
