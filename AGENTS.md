# Shrink Beyond

## Changelog

When a change is something players would notice, add a line to the "Unreleased" section of `CHANGELOG.md` as part of the same change.

- Write for players, in plain words, without class names or internals.
- Leave out refactors, test tooling, and fixes to things that were never released.
- No spoilers: do not say what is found further down. `README.md` shows how much to give away.
- On release, rename "Unreleased" to the version number, set the same number in `build.gradle`, and start a new "Unreleased" section above it. The release's entry is the text for the CurseForge changelog box.
