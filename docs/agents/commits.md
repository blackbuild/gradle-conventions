# Commits

Keep commits small, reviewable, and green. A commit message states the observable convention or governance outcome and references a local issue only when that relationship is real.

For TestKit-backed implementation work, commit the red-to-green vertical slice together after the fixture passes; do not commit an intentionally failing test as a standalone change. Do not place credentials, tokens, generated secret material, or publication results in commits.
