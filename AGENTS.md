# Shrink Beyond

## Changelog

When a change is something players would notice, add a line to the "Unreleased" section of `CHANGELOG.md` as part of the same change.

- Write for players, in plain words, without class names or internals.
- Leave out refactors, test tooling, and fixes to things that were never released.
- No spoilers: do not say what is found further down. `README.md` shows how much to give away.

## Models

`./gradlew checkModels` looks at every block, item and box model, whole and dug into, and fails when two faces are in the same spot, since those flicker. It is part of `./gradlew build`, so a release cannot go out with one. Run it after changing anything that is drawn. Move one of the two faces by 0.01 pixel or more, do not loosen the check.

It cannot see what a renderer draws by hand, without a model. Look at that in the game.

## Releasing

Only when the user asks for a release.

1. Rename "Unreleased" in `CHANGELOG.md` to the version number, set the same number in `build.gradle`, and start a new "Unreleased" section above it.
2. Commit and push, then push the tag: `git tag v1.1.0 && git push origin v1.1.0`.

GitHub then builds the mod and makes the release (`.github/workflows/release.yml`), and Jlauncher players get it the next time they press Play. Check that the workflow run passed. Do not build or upload release files by hand.

A tag with a dash, such as `v1.1.0-test`, makes a pre-release, which Jlauncher skips.

The same run then uploads that release to CurseForge (`.github/workflows/curseforge.yml`, with the repository secret `CURSEFORGE_TOKEN`) and to Modrinth (`.github/workflows/modrinth.yml`, with `MODRINTH_TOKEN`). Pre-releases do not go there. If only one of those jobs fails, re-run the failed job. Never upload the same version twice, CurseForge would list both.

Both pages show the README. Modrinth gets it with every release. CurseForge has no way to send it there: when the README changed, run `python3 tools/store_page.py curseforge` and paste the result into the project's description there, in Markdown mode. Pictures come from GitHub and need no new paste.

### Minecraft versions

`main` is the mod for Minecraft 1.21.1, the branch `26.4` is the mod for Minecraft 26.4. Both have the same features. A change goes into `main` first and is then merged into `26.4` (`git merge main`). `README.md` is the same text for both, so change it in both.

A release for 26.4 is the same steps on the branch `26.4`, with these differences:

- In `CHANGELOG.md` the section is called "2.2.0 for 26.4". `build.gradle` has only the number.
- The tag is `v2.2.0+26.4`. The plus keeps it from becoming the latest release on GitHub, because Jlauncher installs that one and is on 1.21.1.

The number says what is in it: 2.2.0 for 1.21.1 and 2.2.0 for 26.4 have the same features.

Releases are titled "Shrink Beyond 2.2.0 for 26.4", the same on GitHub, CurseForge and Modrinth and for every Minecraft version, as most big mods do. The workflow makes the title.
