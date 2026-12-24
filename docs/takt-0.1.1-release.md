# Takt 0.1.1 release runbook

The maintainer selected 0.1.1 as the immutable successor to the incomplete 0.1.0 bootstrap.
On 2026-12-23, anonymous requests for the 12 bootstrap payloads through the Plugin Portal Maven
endpoint redirected to the matching Maven Central paths and ended in HTTP 404. Both 0.1.0 Portal
version pages reported the version missing. The operator reported two submissions. The Portal
account or Gradle support must establish their status. Preserve the 0.1.0 source, refs, submissions,
and retained artifacts as incident evidence.

The 0.1.1 plan requires all four coordinates on Maven Central and both listings on the Gradle
Plugin Portal. Consumers use `gradlePluginPortal()` in `pluginManagement.repositories` (the Gradle
default). The Portal may serve an artifact itself or redirect the Maven request to Central. A
successful Central deployment and a Portal listing each need independent verification.
[Gradle's fallback behavior](https://blog.gradle.org/portal-jcenter-impact) ·
[Gradle's publishing and approval guide](https://plugins.gradle.org/docs/publish-plugin)

## 1. Pin the source and check authority

- Record the full approved source SHA on the first-parent history of current `origin/main`, the
  reviewed change, Gradle 9.7.1, the exact Java 17 compile and Javadoc toolchain, and the Java 17
  and 21 qualification results. Use a fresh, clean release checkout of that SHA with complete first-parent
  history and current refs. In that checkout verify `git rev-parse HEAD`, an empty
  `git status --porcelain --untracked-files=all`, and the SHA's presence in `git rev-list --first-parent origin/main`.
  Repeat the clean checkout and source checks before signing and each registry action.
- Check the local and remote refs for `stage/0.1.1/candidate`, `v0.1.1-rc.N`, and `v0.1.1`.
  Check all four GAVs in Central, including private deployments, and both plugin IDs and exact versions
  in the Portal publisher account, including pending or accepted submissions. Reconcile any occupied
  or uncertain identity before acting. Anonymous HTTP absence covers public availability only.
- Confirm the Sonatype Central Portal operator can upload, validate, and publish under a verified
  namespace covering `com.blackbuild.takt`, `com.blackbuild.takt.version`, and
  `com.blackbuild.takt.ide`. Confirm the Portal publisher controls both IDs and coordinate namespaces
  and can meet the first-release review requirements, including domain proof if requested. Resolve
  the 0.1.0 submission status with the Portal and confirm the planned order for the 0.1.1 Central
  and Portal actions with the release owner. Obtain registry support guidance if ownership,
  queued versions or duplicate-coordinate handling is unclear.
  [Central namespaces](https://central.sonatype.org/register/namespace/) ·
  [Plugin Portal approval](https://plugins.gradle.org/docs/publish-plugin#approval)
- Record explicit maintainer authority for each tag action, signing, Central upload/validation and
  final publication, and Portal submission. Agree on a finite attempt budget, polling interval, and
  deadline before contacting the registries. A successful local task supplies qualification evidence.

## 2. Qualify the candidate and promote its source

For the first authorized candidate, the maintainer creates annotated `stage/0.1.1/candidate` at
the approved SHA. The candidate there is `0.1.1-rc.0`. Keep that anchor if a later commit requires
another candidate. Use `git rev-list --first-parent --count "$stage_sha..$source_sha"` for
`N` after confirming the anchor is on the candidate's first-parent history. Record both SHAs and
the chosen identity. A pre-tag local rehearsal can evaluate `0.1.1-rc.0` for the proposed anchor SHA.
The suite build accepts the explicit version from the operator and uses `0.1.1-SNAPSHOT`
for ordinary development. Git identity, dirtiness, and registry checks are operator steps
in this bootstrap recovery. See the [tag rules](version-plugin-lifecycle.md#tag-grammar-and-timing).

Run with a credential-free Gradle user home and cached dependencies. Pin the toolchain paths in
that Gradle user home's `gradle.properties` for both lanes. Use the same physical Java 17
installation for compilation and Javadoc in each lane. Gradle can otherwise prefer the launcher
JDK on one lane and discover a different Java 17 patch on the other.

```properties
org.gradle.java.installations.auto-detect=false
org.gradle.java.installations.auto-download=false
org.gradle.java.installations.paths=/absolute/path/to/jdk-17,/absolute/path/to/jdk-21
```

Run the first command below once with each pinned JDK launching Gradle. Check the four POMs, two
Gradle module files, and six JARs. Compare the payload SHA-256 manifests from the two builds.
The tests resolve each generated
marker to its own implementation. Check the advertised JVM variants, Java 17 class files, sources,
Javadoc, Apache 2.0 license in each JAR, and the production plugin descriptor in each binary.

```sh
candidate=0.1.1-rc.0
./gradlew --offline "-Ptakt.releaseVersion=$candidate" check validatePlugins \
  jar sourcesJar javadocJar generatePomFileForPluginMavenPublication \
  generateMetadataFileForPluginMavenPublication \
  :takt-version:generatePomFileForProjectVersionPluginMarkerMavenPublication \
  :takt-ide:generatePomFileForIdePluginMarkerMavenPublication

./gradlew --offline --dry-run "-Ptakt.releaseVersion=$candidate" \
  publishAllPublicationsToCentralBundleRepository
./gradlew --offline --dry-run -Ptakt.releaseVersion=0.1.1 \
  :takt-version:publishPlugins :takt-ide:publishPlugins
```

After candidate qualification, the maintainer creates annotated `v0.1.1-rc.N` on the exact
qualified source. Verify the stage and RC tag types with `git cat-file -t <tag>` (expected `tag`)
and the targets with `git rev-parse '<tag>^{commit}'`. RCs are local qualification identities for
this recovery. Promote the same qualified commit by repeating the checks and artifact generation
with `-Ptakt.releaseVersion=0.1.1`. Record a separate final payload manifest because the final
coordinates differ. The final tag follows public resolve-back.

## 3. Freeze the signed final payload

Use the approved signing key and fingerprint, with the public key retrievable on a
[Sonatype-supported keyserver](https://central.sonatype.org/publish/requirements/gpg/#distributing-your-public-key).
Inject `SIGNING_KEY` and `SIGNING_PASSWORD` through the operator's secret store, or use external
[Gradle signatory configuration](https://docs.gradle.org/current/userguide/signing_plugin.html#sec:signatory_credentials).
Keep the values outside the checkout and disable the configuration cache for credentialed commands.
The same four Gradle signing tasks cover the Portal and Central publications. Real signing requires
a configured signatory. `--dry-run` only inspects the task graph.

After signing authorization, run the following in the qualified checkout with the signatory supplied.
The Gradle destination is a local Maven file repository at `build/central-repository/0.1.1/`.
Start with that directory absent in the release checkout and preserve the generated repository and
the underlying Gradle publication outputs for the release.

```sh
./gradlew --offline --no-configuration-cache -Ptakt.releaseVersion=0.1.1 \
  publishAllPublicationsToCentralBundleRepository
```

The ZIP root is the Maven repository root. The following stems are relative to that root and to
the eventual [Central Maven endpoint](https://repo.maven.apache.org/maven2/) and
[Plugin Portal Maven endpoint](https://plugins.gradle.org/m2/).

| Exact stem for 0.1.1 | Payload suffixes |
| --- | --- |
| `com/blackbuild/takt/takt-version/0.1.1/takt-version-0.1.1` | `.pom`, `.module`, `.jar`, `-sources.jar`, `-javadoc.jar` |
| `com/blackbuild/takt/takt-ide/0.1.1/takt-ide-0.1.1` | `.pom`, `.module`, `.jar`, `-sources.jar`, `-javadoc.jar` |
| `com/blackbuild/takt/version/com.blackbuild.takt.version.gradle.plugin/0.1.1/com.blackbuild.takt.version.gradle.plugin-0.1.1` | `.pom` → `com.blackbuild.takt:takt-version:0.1.1` |
| `com/blackbuild/takt/ide/com.blackbuild.takt.ide.gradle.plugin/0.1.1/com.blackbuild.takt.ide.gradle.plugin-0.1.1` | `.pom` → `com.blackbuild.takt:takt-ide:0.1.1` |

Both markers use `pom` packaging and have exactly one dependency. The two implementation
POMs advertise Gradle module metadata. All four POMs carry project name, description, canonical
project URL, Apache 2.0 license and repository distribution, developer identity, and read/write
SCM connections. Each of the 12 payloads has a detached `.asc`, required `.md5` and `.sha1`
checksums, and Gradle's optional `.sha256` and `.sha512` sidecars. Verify every checksum against
its payload and every detached signature against the approved fingerprint. Confirm the payload
hashes match qualification. [Central artifact and POM requirements](https://central.sonatype.org/publish/requirements/)

From the local repository, ZIP only the four version directories. The expected set is 72 files
with all optional checksum sidecars present. The receiver maintains repository indexes.

```sh
bundle_dir=$(mktemp -d)
(
  cd build/central-repository/0.1.1
  zip -q -X -D -r "$bundle_dir/takt-0.1.1.zip" \
    com/blackbuild/takt/takt-version/0.1.1 \
    com/blackbuild/takt/takt-ide/0.1.1 \
    com/blackbuild/takt/version/com.blackbuild.takt.version.gradle.plugin/0.1.1 \
    com/blackbuild/takt/ide/com.blackbuild.takt.ide.gradle.plugin/0.1.1
)
unzip -Z1 "$bundle_dir/takt-0.1.1.zip"
```

Freeze the ZIP and its SHA-256, the manifest of payloads and sidecars, source SHA, tag identities,
toolchain identity, signing fingerprint and operator approval. Preserve the artifact outputs and
detached signatures used by Plugin Publish. Re-signing can change signature bytes even when the
payload is identical.

## 4. Deliver and reconcile the registries

1. With Central upload authority, submit the ZIP through the
   [Central Publisher Portal](https://central.sonatype.org/publish/publish-portal-upload/) as one
   user-managed deployment. Retain the deployment ID and verify `VALIDATED` for all four components.
   Use the separate approved publish action, then verify `PUBLISHED` and public resolve-back. The
   interactive flow uses the authorized account. An approved API route would require an external
   publisher token and `USER_MANAGED`. [Central deployment states](https://central.sonatype.org/publish/publish-portal-api/)
2. With Portal authority, submit the authorized modules from the same checkout and preserved
   outputs (or follow the specific Gradle support disposition). Use `GRADLE_PUBLISH_KEY` and
   `GRADLE_PUBLISH_SECRET` from the external secret store and the same approved signatory. Verify
   the local Central files still match the frozen manifest. After the publication dependencies run,
   each `publishPlugins` task compares its five implementation payloads and five signatures with
   the corresponding local Central files before upload. Preserve the Central files if a dependency
   regenerates an output. Restore the frozen Gradle publication outputs or stop and reconcile any
   mismatch. Verify markers independently at resolve-back because the Portal client sends the
   implementation publication and plugin declarations. Run one module at a time and record each
   response and review state. `--validate-only` also requires the Portal credentials.
   [Portal credentials](https://plugins.gradle.org/docs/publish-plugin#local-setup)

```sh
./gradlew --no-configuration-cache -Ptakt.releaseVersion=0.1.1 :takt-version:publishPlugins
./gradlew --no-configuration-cache -Ptakt.releaseVersion=0.1.1 :takt-ide:publishPlugins
```

On rejection, timeout, unexpected bytes, or partial delivery, stop and reconcile accepted,
pending, and absent identities with the registry operators. Keep the original ZIP and manifest.
With explicit approval, resume an authoritatively absent submission using the same qualified
payload and signing evidence. Escalate an occupied identity with different bytes, a signature
mismatch, or an expired polling budget. An immutable coordinate that needs different payload
bytes requires a new maintainer-selected version. [Central immutability](https://central.sonatype.org/publish/requirements/immutability/)

## 5. Verify the public release and tag

- Use anonymous HTTPS GETs against direct Central and through the Portal for all 12 payloads
  and signatures. Follow redirects, record destinations and terminal status, and verify payload
  hashes against the manifest and signatures against the approved key. Independently validate the
  Central checksum sidecars and both Portal listings. Where a registry generates a different
  representation, obtain the registry's explanation and maintainer acceptance before closing the gate.
- Use fresh Gradle homes and separate minimal root builds to resolve and apply each exact 0.1.1
  plugin ID using only `gradlePluginPortal()` for plugin management. In a clean Git fixture with a
  commit and known branch, run `printVersion` for the version plugin. In the IDE fixture, run
  `:prepareIde` and verify the attached producer. Record public-only resolution and task output.
- Only after full public proof, the maintainer creates annotated `v0.1.1` pointing to the same SHA
  as the qualified RC. Verify the tag type and peeled local and public target. A GitHub Release
  tied to that tag and any self-adoption or external adapter rollout each need their own owner decision.
