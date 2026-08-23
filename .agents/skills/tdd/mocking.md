# Test doubles and Gradle convention plugins

> Adapted from KlumAST `.agents/skills/tdd/mocking.md` at revision `0fa54cee90ae958f7a1e43878faeaac6b87be1cd`.

Use real Gradle TestKit fixtures for the plugin-under-test. Mock only a genuine external boundary that cannot be exercised safely or deterministically, such as time, a remote service, or a filesystem capability outside the fixture. Never use credentials, registries, or an adapter checkout as fixture prerequisites.

Inject a narrow interface for such a boundary; do not mock the plugin's own collaborators merely to observe implementation calls. Prefer a deterministic fake when it better reflects the caller-visible contract.
