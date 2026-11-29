# Fintrax

## Agent skills

### Issue tracker

Issues and PRDs for this repo live as GitHub issues, managed via the `gh` CLI. See `docs/agents/issue-tracker.md` for ticket operations and CI monitoring.

### Issue labels

Use existing GitHub labels only. See `docs/agents/triage-labels.md` for the canonical-role mapping and unavailable labels.

### Domain docs

Single-context layout: one `CONTEXT.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.

### UI layout

For UI layout or spacing changes, read `docs/ux/layout-guidelines.md`.

## Build

After bumping dependency versions in `build.gradle[.kts]` files, run `./gradlew build` to trigger dependency verification. If source/src jar verification fails, add `<ignore-failure>` entries to `gradle/verification-metadata.xml` for `*-sources.jar` and `*-src.zip` artifacts. Commit the updated metadata.

## Eclipse Store data model

- Use the default `fintrax.storage.path` by default. Set a worktree-specific path only to reproduce or isolate storage compatibility issues; do not share one writable store between incompatible model revisions.
- Before changing persisted types, check [Eclipse Store legacy type mapping](https://docs.eclipsestore.io/manual/storage/legacy-type-mapping/index.html); do not assume class renames or semantic conversions map safely.
- Account for defaults on old records when adding fields (`null`, `0`, `false`); backfill when domain defaults differ.
- Keep renamed or removed classes available until stored references are migrated. `@Deprecated` does not migrate stored data.
- Configure explicit mappings or custom legacy handlers before `EmbeddedStorage.start`; mark a type deleted only after verifying its instances are unreachable.
- Back up before migrations. Test with a fixture written by the previous model version; verify migrated values and a subsequent restart.
