# Takt Project Version

Takt-Version is a plugin to calculate a single, deterministic and reproducible Git-derived version for a Gradle project. It follows the same goals as Nebula Release Plugin, Reckon and their common ancestor, grGit Plugin, with two crucial differences:

- Takt is strictly read-only. My release workflow is set on annotated tags created outside of an automated workflow, Tag creation and publication are two separate steps. Thus, Takt never creates or pushes tags, and never modifies the working tree. It only reads the local git history and derives a version from it. Release workflows, tag creation,
  and publication belong to the consuming repository.
- Takt is upmerge-aware and uses first-parent history for release version calculation. This allows maintenance branches to be merged into mainline without disrupting its version sequence, as long as merges preserve the receiving branch's first-parent history.

Reproducibility and determinism are directly tied to my branching model. Using a different model can result in strange or unexpected (or even wrong) version numbers. 

## How to use

Apply the plugin in the root build script with a publicly verified release version. The
[release runbook](../docs/takt-0.1.1-release.md) records the availability gate for 0.1.1.

```groovy
plugins {
    id 'com.blackbuild.takt.version' version '<verified Takt version>'
}
```

Run `./gradlew --quiet printVersion` to see the calculated version. The plugin reads local Git history and refs,
then assigns the same version to the root and every subproject during application. Replace any existing version
assignment when adopting the plugin.

On GitHub Actions, Takt uses local tracking refs to validate detached branch pushes and synthetic pull
request merges targeting a primary or maintenance branch. Pull request merges have development versions
and cannot select a release version. Set `takt.version.ci=off` to select Git-only calculation.

The [Git version lifecycle](../docs/version-plugin-lifecycle.md) explains the required Git state, branch and tag
rules, `canRelease` local preflight, and the `versionPolicy` extension. 
