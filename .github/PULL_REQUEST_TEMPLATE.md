## Summary
<!-- Briefly describe what changed and why. Keep this aligned with the final diff. -->

-

## Behavior / Format / Config Changes
<!-- List any UI, config.json, file-format, or breaking changes. Write "None" if not applicable. -->

- None

## Verification
<!-- List the exact commands and manual GUI checks you ran. -->

- [ ] `mvn clean package`
- [ ] `mvn test-compile`
- [ ] Relevant test suite(s) passed (specify): `...`
- [ ] Manual GUI verification performed (if UI changed): `...`

## Checklist

- [ ] Focused on one single feature or bug fix (atomic PR)
- [ ] Based on current `master` with no unrelated diffs or local `pom.xml` hacks
- [ ] Follows `AGENTS.md` (package boundaries, GPL-2.0 headers on new files, preserved error details)
- [ ] Regression test added for bug fix or new domain logic; no existing tests weakened
- [ ] Every changed line reviewed by me (including any AI-assisted edits)
