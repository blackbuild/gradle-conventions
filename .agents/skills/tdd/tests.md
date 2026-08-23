# Good and bad tests for Gradle conventions

> Adapted from KlumAST `.agents/skills/tdd/tests.md` at revision `0fa54cee90ae958f7a1e43878faeaac6b87be1cd`.

## Good tests

Test a binary plugin through its public Gradle seam with Gradle TestKit: a fixture applies the plugin and asserts observable tasks, model, outputs, or diagnostics. The fixture is a consumer contract and should survive internal refactoring.

```groovy
def "plugin registers the documented verification task"() {
    given:
    buildFile << "plugins { id 'example.conventions' }"

    when:
    def result = runner("tasks", "--all").build()

    then:
    result.output.contains("exampleVerification")
}
```

Use known expected output or a documented Gradle model result. Keep each test focused on one observable behaviour.

## Bad tests

Avoid reaching into a plugin implementation, asserting internal collaborator calls, or recreating implementation logic in the assertion. Do not verify a fixture by inspecting build-cache internals or a developer's local publication state. These tests pass despite broken consumer behaviour and make refactoring costly.

A unit test may cover isolated logic, but it does not replace the TestKit fixture for a supported plugin seam.
