# Renovate and the merge gate

How dependency updates arrive and what a pull request must pass before it merges itself. Paths are relative to the repository root. Related: [e2e.md](e2e.md) (the suite the gate runs), [mobile.md](mobile.md) (the Android build), [deployment.md](deployment.md) (release workflows).

## Code map

| Concern              | Where                                                                                           |
| -------------------- | ----------------------------------------------------------------------------------------------- |
| Renovate config      | `renovate.json`                                                                                 |
| Android launch check | `.github/workflows/app-launch.yml` → job `android launch` · `.github/scripts/android-launch.sh` |
| E2E on pull requests | `.github/workflows/e2e.yml` → job `e2e`, which needs the four `suite` jobs                      |
| Lint, types, Go      | `.github/workflows/ci.yml` → jobs `checks`, `go`                                                |

## Rules

- **Renovate merges its own pull requests only through GitHub auto-merge, so the branch protection on `main` is the gate** (`platformAutomerge`).
  - The required checks are `checks`, `go (apps/cli)`, `go (e2e/fakes)`, `e2e` and `android launch`. A required check that never reports blocks the merge, so neither workflow uses path filters on `pull_request`; a job that does not apply is skipped, which GitHub counts as passed.
  - Renovate is the hosted Mend Renovate app installed on the repository; nothing in the workflows runs it.
- **`e2e` runs the full suite on every `renovate/*` branch and on any pull request labelled `e2e`**; other pull requests skip it, because a run takes about 15 minutes of wall time on four runners ([e2e.md](e2e.md)).
- **`android launch` runs on every pull request**: it builds the minified release APK for `x86_64`, installs it on an API 34 emulator, and fails if the app crashes, stops running, or its JavaScript never logs `app started`.
  - It builds the release variant on purpose: R8 is where a library that loads classes by reflection breaks, as WorkManager did ([mobile.md](mobile.md)).
  - A push to `main` that touches the mobile app runs it too, so its Gradle and ccache caches stay warm for pull requests.
- **Two groups never merge themselves** and carry the `dependencies:manual` label, because AGENTS.md §3 makes their bumps a person's job: `ai`, `@ai-sdk/*` and `@mastra/*` together, and `better-auth` with `@better-auth/*`.
- **Expo, React Native and the pinned Metro packages update as one group**, because an Expo SDK moves them together.
- **A release waits three days before Renovate proposes it** (`minimumReleaseAge`), so a version pulled soon after publishing never lands.

## Deliberate limits

- **The launch check does not sign in or reach a server**; it proves the native app and its bundle start. Signed-in flows are covered by the web suite in `e2e`.
- **The desktop app has no launch check in CI**; its Playwright suite runs by hand ([e2e.md](e2e.md)).
