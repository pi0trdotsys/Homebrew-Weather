# Contributing

*Po polsku w skrócie: tytuł PR musi być w formacie Conventional Commits (`feat:`, `fix:`...), bo z niego powstaje wersja i changelog; przed PR uruchom lokalnie komendy z CI.*

## PR title = commit message

PRs are squash-merged, so the **PR title becomes the commit** on `main`. [release-please](https://github.com/googleapis/release-please) reads those commits to build `CHANGELOG.md` and to pick the next version. The `PR title` check fails if the title is not a [Conventional Commit](https://www.conventionalcommits.org/):

`feat:`, `fix:`, `perf:`, `docs:`, `ci:`, `chore:`, `refactor:`, `test:` - for example `fix: widget shows stale temperature`. Add `!` (`feat!: ...`) or a `BREAKING CHANGE:` footer for a breaking change.

## What triggers a release

| Type | Effect |
| --- | --- |
| `feat` | minor bump |
| `fix` | patch bump |
| `feat!` / `BREAKING CHANGE:` | major bump |
| `perf`, `docs`, `ci`, `chore`, `refactor`, `test` | no release |

This project is in beta (`versioning: prerelease`, `beta` suffix), so releasable commits move the `-beta.N` counter, see [`release-please-config.json`](release-please-config.json).

After a releasable commit lands on `main`, the `Release Please` workflow opens (and keeps updating) a release PR. The workflow adds one extra commit that raises `versionCode`. Merging the release PR creates the tag and GitHub release and runs the signed build ([`release.yml`](.github/workflows/release.yml)). Nobody edits `package.json` version, `.release-please-manifest.json` or `CHANGELOG.md` by hand.

## Checks before a PR

Same as [CI](.github/workflows/ci.yml):

```bash
bun install
bun x tsc --noEmit -p .
bun test
bun scripts/gen-jokes.ts && git diff --exit-code -- src/lib/jokes.generated.ts src/lib/wellbeing.generated.ts
# widget (Android) unit tests
bun run build:capacitor && bun x cap sync android
cd android && ./gradlew testDebugUnitTest --no-daemon
```

More background is in [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md). Never commit keystores, `keystore.properties` or other secrets.
