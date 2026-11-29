# Fintrax

## Agent skills

### Worktree workflow

Create new worktrees with `git worktree add <dir> <branch>` — never clone. Name them `<project>-<issue-number>-<task>` under `/Users/markus/development/sources/`. The main repo is at `/Users/markus/development/sources/fintrax`.

### Issue tracker

Issues and PRDs for this repo live as GitHub issues, managed via the `gh` CLI. See `docs/agents/issue-tracker.md` for ticket operations and CI monitoring.

### Issue labels

Use existing GitHub labels only. See `docs/agents/triage-labels.md` for the canonical-role mapping and unavailable labels.

### Domain docs

Single-context layout: one `CONTEXT.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.

### UI layout

For UI layout or spacing changes, read `docs/ux/layout-guidelines.md`.

## Eclipse Store data model

- Use the default `fintrax.storage.path` by default. Set a worktree-specific path only to reproduce or isolate storage compatibility issues; do not share one writable store between incompatible model revisions.
- Before changing persisted types, check [Eclipse Store legacy type mapping](https://docs.eclipsestore.io/manual/storage/legacy-type-mapping/index.html); do not assume class renames or semantic conversions map safely.
- Account for defaults on old records when adding fields (`null`, `0`, `false`); backfill when domain defaults differ.
- Keep renamed or removed classes available until stored references are migrated. `@Deprecated` does not migrate stored data.
- Configure explicit mappings or custom legacy handlers before `EmbeddedStorage.start`; mark a type deleted only after verifying its instances are unreachable.
- Back up before migrations. Test with a fixture written by the previous model version; verify migrated values and a subsequent restart.

## Testing

Run Gradle/TestFX checks serially; separate Gradle test processes can overwrite shared `ui/build/test-results/test` XML. Combine `--tests` filters into one invocation when possible.

For changes under `ui/` (Java, FXML, or tests), read `docs/agents/ui-tests-podman.md`. Focused method, class, or package UI tests are allowed during implementation and review via `./scripts/ui-tests-podman.sh test <Gradle --tests pattern> [<pattern> ...]`; multiple patterns are allowed, and shell globs must be quoted. Do not run the full UI suite locally or wait on its GitHub PR check while PR review, Sonar analysis, or fixes are still in progress. After all review and Sonar findings are resolved and pushed, wait for the GitHub PR check running the full UI suite as the final verification before merge. Host-only TestFX runs are not a substitute. If Podman cannot run focused tests, state why; the final Linux/Xvfb CI check must pass. See the UI test guide for the Apple Silicon emulation caveat.
