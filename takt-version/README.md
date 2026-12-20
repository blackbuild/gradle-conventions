# Takt Project Version

Apply the plugin in the root build script. This example uses the first planned Plugin Portal version.

```groovy
plugins {
    id 'com.blackbuild.takt.version' version '0.1.0'
}
```

Run `./gradlew --quiet printVersion` to see the calculated version. The plugin reads local Git history and refs,
then assigns the same version to the root and every subproject during application. Replace any existing version
assignment when adopting the plugin.

The [Git version lifecycle](../docs/version-plugin-lifecycle.md) explains the required Git state, branch and tag
rules, `canRelease` local preflight, and the `versionPolicy` extension. See
[why Takt uses first-parent history](../docs/version-plugin-lifecycle.md#why-takt-uses-first-parent-history)
for how primary and maintenance releases keep independent version sequences. Release workflows, tag creation,
and publication belong to the consuming repository.
