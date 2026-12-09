# Shrink Beyond

## Changelog

When a change is something players would notice, add a line to the "Unreleased" section of `CHANGELOG.md` as part of the same change.

- Write for players, in plain words, without class names or internals.
- Leave out refactors, test tooling, and fixes to things that were never released.
- No spoilers: do not say what is found further down. `README.md` shows how much to give away.

## Releasing

Only when the user asks for a release.

1. Rename "Unreleased" in `CHANGELOG.md` to the version number, set the same number in `build.gradle`, and start a new "Unreleased" section above it.
2. Commit and push, then push the tag: `git tag v1.1.0 && git push origin v1.1.0`.

GitHub then builds the mod and makes the release (`.github/workflows/release.yml`), and Jlauncher players get it the next time they press Play. Check that the workflow run passed. Do not build or upload release files by hand.

A tag with a dash, such as `v1.1.0-test`, makes a pre-release, which Jlauncher skips.

CurseForge is not automatic: upload the jar from the GitHub release there, with that version's changelog entry.
