# First multi-Groovy convention-plugin seam

- Status: Proposed for issue #1 reconciliation; implementation is not admitted by this record
- Date: 2026-08-31
- Related: [Gradle Conventions #1](https://github.com/blackbuild/gradle-conventions/issues/1),
  [Gradle Conventions #4](https://github.com/blackbuild/gradle-conventions/issues/4), and
  [KlumAST #455](https://github.com/klum-dsl/klum-ast/issues/455)

## Outcome

The first multi-Groovy convention family should start with **one binary Gradle plugin**. Its interface accepts the three
repository-owned Groovy/Spock selections. Its implementation hides the Java-17 production setup, the stable `test`,
`groovy4Tests`, and `groovy5Tests` suites, their dependency and output isolation, and their `check` integration.

This is the smallest deep module supported by the evidence. Deleting it would recreate the same suite registration,
dependency mapping, output isolation, diagnostics, and lifecycle wiring in three repositories. Splitting it into a Java
base plugin, a lane plugin, and a verification plugin would expose ordering and coordination without a current independent
use for any of those pieces.

Exact plugin IDs and publication coordinates remain deferred until the TestKit tracer proves the application and
configuration interface. This record proposes no implementation, publication, workflow change, or adapter rollout.

## Evidence boundary

The inventory was refreshed read-only on 2026-08-31. Each repository was inspected at the exact current default-branch
revision below; no checked-out consumer repository was changed.

| Repository | Exact revision | Wrapper | Relevant delivered evidence |
| --- | --- | --- | --- |
| KlumAST | [`ad306416`](https://github.com/klum-dsl/klum-ast/commit/ad30641659c5037c72d0dfe083fbfebecc9899e0) | 8.14.4 | Local multi-Groovy convention, lane-isolation verification, Groovy fixture recompilation, explicit descriptor compilation, and [successful head checks](https://github.com/klum-dsl/klum-ast/actions/runs/32402430950) |
| KlumCast | [`484be45`](https://github.com/klum-dsl/klum-cast/commit/484be45bf77b693e4571a9710961c4aa9c7773ae) | 8.14.4 | Groovy 3–5 migration, lane isolation, Gradle/Maven published-consumer and JPMS fixtures, and [successful head release evidence](https://github.com/klum-dsl/klum-cast/actions/runs/31590216487) |
| AnnoDocimal | [`3940e49`](https://github.com/blackbuild/anno-docimal/commit/3940e49255842bea96c792bdcfa5e4f21799092a) | 8.14.5 | Local convention TestKit coverage, isolated lanes, Java-only test fixtures, supported-Gradle/configuration-cache checks, and [successful head compatibility evidence](https://github.com/blackbuild/anno-docimal/actions/runs/31584767192) |
| Gradle Conventions | [`831f912`](https://github.com/blackbuild/gradle-conventions/commit/831f912e218f5188c93007d624fc42a4ac057592) | 9.7.1 | Java-17 plugin artifact baseline, JDK-17/JDK-21 fixture execution, and the credential-free binary-plugin tracer |

The accepted decision source is KlumAST's
[ADR 0011 at the inspected revision](https://github.com/klum-dsl/klum-ast/blob/ad30641659c5037c72d0dfe083fbfebecc9899e0/docs/adr/0011-shared-multi-groovy-compatibility-contract.md).
Its reference correction, [KlumAST #496](https://github.com/klum-dsl/klum-ast/issues/496), and the first downstream
implementation, [KlumCast #13](https://github.com/klum-dsl/klum-cast/issues/13), are closed. AnnoDocimal's relevant
configuration-cache and diagnosable-CI work in [#35](https://github.com/blackbuild/anno-docimal/issues/35) and
[#46](https://github.com/blackbuild/anno-docimal/issues/46) is also closed. The inventory therefore describes delivered
behavior rather than a speculative KlumAST-only pattern.

## Universal contract and intentional overlays

### Shared requirements

Every consumer of the future plugin must receive these behaviors:

| Concern | Required behavior |
| --- | --- |
| Production | Compile one production artifact set to Java 17, once, against the repository-selected Groovy 3 dependency. Do not create a production artifact per Groovy lane. |
| Baseline | Keep `test` as the fast Groovy-3 development lane. |
| Compatibility | Register `groovy4Tests` and `groovy5Tests`; compile the same ordinary Groovy test sources with matching Groovy and Spock generations; make `check` depend on all three lanes. |
| Isolation | Give every lane distinct compiled test output, runtime classpath, test classes, and JUnit results. Reject another lane's compiled test or Groovy fixture output with an actionable diagnostic. |
| Coordinates | Resolve Groovy 3 from `org.codehaus.groovy`; resolve Groovy 4 and 5 from `org.apache.groovy`. Keep the repository-selected module (`groovy`, `groovy-all`, or an evidenced equivalent) and patch version rather than imposing an organization-wide patch lockstep. |
| Evidence | Preserve standard lane task and JUnit result names so Groovy 4 and 5 are independently auditable. Baseline coverage may remain the single production-coverage measure. |
| Lifecycle | Complete all lanes before a repository's separately owned signing or publication path. The convention plugin itself neither signs nor publishes. |

### Repository-owned overlays

| Repository | Intentional overlay kept outside the plugin interface |
| --- | --- |
| KlumAST | Recompile its Groovy `testFixtures` sources in every lane; provide project-specific test dependencies; aggregate lane coverage; compile explicit descriptors against Groovy 4 while keeping Groovy 3 on the classpath; run schema, adapter, and source-mirror fixtures. |
| KlumCast | Apply lanes only where Groovy compiler behavior exists; verify compiler activation and POM behavior through Gradle and Maven consumers; exercise automatic-module/classpath fixtures; keep release-evidence topology and its complete-product gate local. |
| AnnoDocimal | Share its Java-only test fixture variant; preserve capture/source-projection and publication smoke suites; verify its supported Gradle range and configuration cache; keep Gradle-plugin shading and `localGroovy()` behavior local. |

Those overlays use ordinary Gradle source-set, suite, dependency, task, and fixture seams after the plugin is applied. An
overlay becomes a candidate for a second binary plugin only after two consumers need the same additional behavior and a
TestKit fixture can describe its consumer-facing interface.

## Proposed module interface

The module's external seam has three parts:

1. **Application:** one binary plugin application. Its exact ID is deliberately not selected here.
2. **Required input:** exactly three typed lane selections. Each selection supplies a Groovy dependency provider and a
   matching Spock version/provider for generation 3, 4, or 5. Accepting the full Groovy dependency provider, rather than
   only a version string, preserves the evidenced `groovy` versus `groovy-all` difference and avoids coupling the plugin
   to any version-catalog alias.
3. **Observable output:** the stable tasks `test`, `groovy4Tests`, and `groovy5Tests`; standard lane-specific JUnit
   locations; fail-closed isolation through `check`; and one Java-17 production JAR. The implementation may use a
   dedicated verification task, but its name is not compatibility surface until a consumer needs direct invocation.

The implementation should provide one generation-neutral shared-test dependency bucket for dependencies that are safe in
all lanes. It must not extend Groovy-4/5 configurations from `testImplementation`, because that would import the Groovy-3
framework selection. Consumers keep generation-specific or fixture-specific additions on the standard suite
configurations.

Illustrative configuration may look like the following, but the extension and method names are not frozen until the
fixture is green:

```groovy
multiGroovy {
    lane(3, libs.groovy.v3, libs.versions.spock.g3)
    lane(4, libs.groovy.v4, libs.versions.spock.g4)
    lane(5, libs.groovy.v5, libs.versions.spock.g5)
}
```

The plugin implementation should:

- apply and configure the standard Java library, Groovy, and JVM test-suite capabilities;
- set Java toolchains and emitted production bytecode to Java 17;
- add only the generation-3 Groovy selection to production `compileOnly` and the baseline test lane;
- create the two compatibility suites from ordinary `src/test/groovy`, `src/test/java`, and `src/test/resources` inputs;
- select matching Spock and Groovy coordinates for each lane;
- isolate compiled output, classpaths, test classes, and result directories and verify those invariants lazily;
- wire the lanes and fail-closed isolation verification into `check`; and
- remain configuration-cache compatible without project-capturing task actions or task-graph inspection.

The plugin should not expose Gradle's incubating `JvmTestSuite` types as its own public interface. They are an internal
implementation tool behind the typed lane selection and observable task seam. This concentrates any future Gradle API
adaptation in this repository.

## Source-coordinate and JPMS consequences

The Groovy generation selects two distinct identities:

| Generation | Maven group | JPMS module exposed by Groovy |
| --- | --- | --- |
| 3 | `org.codehaus.groovy` | `org.codehaus.groovy` |
| 4 | `org.apache.groovy` | `org.apache.groovy` |
| 5 | `org.apache.groovy` | `org.apache.groovy` |

The plugin validates the resolved Maven group for each lane. It must not publish a Groovy-3 dependency as a consumer
version selector: an ordinary Maven POM cannot express a conditional replacement with the Groovy-4/5 group. Libraries
with Groovy-facing SPI keep consumer selection and POM correction in their own publication contract.

The plugin also must not create, edit, or infer `module-info.java`, inject module-path workaround flags, or promise that
one explicit descriptor can require both Groovy module names. The current evidence supports two repository overlays:

- KlumAST's explicit descriptors are compiled against `org.apache.groovy`; named-module support is a Groovy-4/5 contract,
  while Groovy 3 remains supported on the ordinary classpath.
- KlumCast and AnnoDocimal use stable automatic-module packaging and consumer fixtures that select the matching Groovy
  module where a named consumer requires Groovy.

The convention guarantees matching source coordinates and isolated lanes. Each artifact owner retains descriptor,
automatic-module, package export, and consumer module-path decisions.

## TestKit and representative-fixture plan

Implementation starts with an observable TestKit fixture, not with a port of any `buildSrc` script.

### Core functional fixture

Apply the binary plugin through its eventual ID in a temporary consumer build and configure all three dependency
providers. The fixture should:

- compile one Java-17 main source set and one JAR, with no Groovy-4/5 production compile or artifact tasks;
- compile and execute the same Groovy specification in all three lanes and have it record the running Groovy generation;
- compile ordinary Java test helpers and copy resources into each suite through standard suite behavior;
- assert the resolved Groovy group and Spock generation, disjoint classes/resources, exact test classes, and standard
  `build/test-results/<lane>` output for every lane;
- run `test` alone as the small baseline and run `check` to prove all three lanes and fail-closed isolation;
- run the supported verification twice with `--configuration-cache` and require reuse; and
- add another lane's output to `groovy4Tests` in a negative fixture and require a fail-closed, copyable isolation message.

Run that same fixture with the selected Gradle 9 distribution under JDK 17 and JDK 21. Compile the plugin and fixture
artifacts to Java 17 in both cells. Java 21 support means the build and plugin run on JDK 21 while preserving Java-17
artifact compatibility; it does not introduce a Java-21 artifact line.

### Overlay fixtures

Keep overlay proof separate so it cannot silently enlarge the core interface:

- a KlumAST-shaped fixture adds raw Groovy test-fixture sources to every lane and proves they are recompiled rather than
  shared as Groovy-3 output;
- an AnnoDocimal-shaped fixture shares only a Java test-fixture variant and proves `check` accepts it;
- a KlumCast-shaped fixture applies the plugin to one Groovy-bearing subproject while Java-only siblings remain ordinary
  Java libraries.

The core fixture asserts the generation-to-coordinate/module mapping and that the plugin adds no module-path workaround
flags. Exact explicit-descriptor and automatic-module parity fixtures remain in the owning adapters because their
packaging and module-path contracts are not Gradle Conventions behavior.

Gradle/Maven publication consumers, project-specific compiler activation, source projection, coverage, Sonar, and release
graphs remain consumer tests in their owning repositories. They are migration parity evidence, not Gradle Conventions
unit tests.

## Gradle and JDK assumptions

The target is one preferred Gradle 9 line, Java 17 baseline, and Java 21 support. The current Gradle Conventions wrapper is
9.7.1, but [issue #4](https://github.com/blackbuild/gradle-conventions/issues/4) must accept the exact preferred Gradle 9
version before implementation or publication. No Gradle 8.x or Gradle 7.3.3 support promise is created by this design.
One explicitly named transition version may be added only if #4 produces evidence that the convergence plan requires it.

This is consistent with Gradle's [Java compatibility matrix](https://docs.gradle.org/current/userguide/compatibility.html),
which supports running current Gradle on Java 17 and 21, and its
[Gradle 9 upgrade guide](https://docs.gradle.org/current/userguide/upgrading_major_version_9.html), which identifies the
Java-17 runtime floor and the embedded Groovy-4 migration. The standard
[JVM test-suite plugin](https://docs.gradle.org/current/userguide/jvm_test_suite_plugin.html) supplies the suite mechanism,
but its incubating status is another reason to keep it behind the binary plugin.

Issue #4 currently identifies these owner-local obstacles; none should become shared-plugin interface or an expanded
suite matrix:

| Owner | Gradle-9 obstacle to resolve before its adapter |
| --- | --- |
| KlumAST | Audit release, license, versions, plugin-publish, Sonar, Nexus, documentation, source-mirror/TestKit, and credential-free guards; coordinate its AnnoDocimal plugin dependency. |
| KlumCast | Fix the unqualified `XmlSlurper` reference under Gradle's embedded Groovy 4; treat its existing configuration-cache findings as a separate local track. |
| AnnoDocimal | Replace or migrate Nebula Release 19.0.6 and audit old build plugins, `buildSrc` Groovy/`localGroovy()` shading, TestKit, and release logic; make a deliberate owner decision about documented Gradle 7.3.3 support. |

Each repository owner supplies an exact JDK-17 Gradle-9 probe, admission decision, and rollback boundary before changing
its wrapper or adopting this convention. A passing convention fixture does not resolve those repository-local risks.

## Publication and version policy

Gradle Conventions owns one independently versioned plugin suite. A suite release contains the binary plugin and its
marker metadata once; there is no plugin artifact or release per Groovy lane.

Recommended lifecycle:

1. Keep the first implementation pre-1.0 while the TestKit fixture and at least two independently authorized consumer
   migrations prove the seam.
2. Publish only from a separately authorized release flow after the Engineering Baseline contract, selected Gradle 9
   line, repository checks, and compatibility fixtures are accepted. This design grants no such authority.
3. Record in every release's changelog the exact Gradle, JDK, Groovy, and Spock fixture versions; interface changes;
   migration notes; and any known overlay constraints.
4. Treat the plugin application ID, required lane-selection interface, three lane task names, result locations, Java
   baseline, and isolation behavior as compatibility surface. Internal verification task names remain implementation
   details. After 1.0, breaking changes require a major release and an explicit migration path.
5. Let consumers pin an exact convention-suite version and their own tested Groovy/Spock patch selections. Upgrades are
   reviewable adapter changes, never automatic cross-repository rollout.

Exact Maven coordinates, plugin IDs, repository endpoints, signing, release choreography, credentials, and registry
configuration are deferred to the separately authorized implementation/release work.

## Reconciliation and migration

Gradle Conventions owns the central divergence record in this ADR until the first plugin release. Reconciliation is
event-driven rather than calendar ceremony:

- after any material local change to one of the three lane conventions, record the exact revision, public applicability,
  intentional overlay, and compatibility evidence here before using it as central design input;
- before implementation admission, reconcile all three exact heads and issue #4's selected Gradle line;
- before every convention-suite release, validate the suite-owned TestKit contract and record material interface or
  overlay-compatibility changes in the changelog or migration guide; consult adapter evidence only when the release
  changes a shared contract or known overlay constraint; and
- before each adapter upgrade, that repository owner compares its local overlay and parity fixtures with the exact suite
  release. The adapter owner, not this repository, decides and performs rollout or rollback.

No existing repository is the canonical provider. Before publication, the accepted contract plus the three exact
inventories are authority. After publication, Gradle Conventions' TestKit fixture and versioned interface become the
canonical implementation; repository fixtures remain parity and overlay evidence.

Recommended migration slices, each requiring separate owner authority, are:

1. Implement the fixture-first plugin locally in Gradle Conventions after #4 selects the preferred Gradle 9 line.
2. Use KlumCast's single Groovy-bearing subproject as the smallest first adapter candidate while leaving its publication,
   Maven/Gradle consumer, JPMS, CI, and release gates untouched.
3. Migrate AnnoDocimal's Groovy-bearing libraries while retaining its Java-only fixture, Gradle-range,
   configuration-cache, projection, shading, and publication overlays.
4. Migrate KlumAST last, after the raw Groovy fixture and explicit-descriptor fixtures prove parity; retain its coverage,
   schema, source-mirror, and adapter overlays.
5. Remove repository-local lane orchestration only in the same green adapter change that pins the convention release and
   passes the repository's complete parity evidence. Reverting that adapter commit is the rollback path.

The order is a risk recommendation, not rollout authorization. A repository owner may choose another order after
recording equivalent evidence.

## Explicit non-goals

- Selecting final plugin IDs or publication coordinates in this design.
- Implementing, publishing, signing, releasing, pushing, or changing any workflow, registry, secret, or credential.
- Changing any consumer repository or authorizing an adapter rollout.
- Replacing the published KlumAST consumer dependency-selection plugin.
- Publishing a Groovy selector in a library POM or creating an artifact/release per Groovy generation.
- Owning JPMS descriptors, automatic module names, package exports, source mirrors, compiler activation, source
  projection, coverage, Sonar, publication smoke tests, or release gates.
- Copying any existing `buildSrc` convention as the central implementation.
- Promising a broad Gradle matrix, preserving Gradle 7.3.3 in the shared plugin, or adding a transition Gradle line
  without #4 evidence.
- Requiring organization-wide Groovy/Spock patch lockstep or prescribing one repository's CI job topology.
- Adding a second plugin or extension point for a one-repository overlay before a second use and consumer-facing fixture
  exist.

## Bounded decision still owned by issue #4

Before implementation admission, the maintainer must select the exact preferred Gradle 9 version and decide whether
evidence requires one named transition version. The current 9.7.1 wrapper is a candidate, not a compatibility declaration.
No other design decision lacks evidence at this stage.
