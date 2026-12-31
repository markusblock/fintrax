# Isolated demo profile and simulated bank sync

Status: accepted

`--demo` selects a fixed local profile under `~/.fintrax-demo`, separate from the regular Fintrax config, Eclipse Store data, and backups. Demo mode rejects all `fintrax.*.path` overrides and prevents UI path changes; backup setup failure exits demo rather than redirecting its backup destination.

On each launch without `--demo`, Fintrax checks for an existing regular-profile configuration (including the legacy `backup.properties` file), configured store location, or configured backup location before initializing either profile. Any existing path is evidence of a regular profile and starts normal mode; if the check cannot complete safely, startup reports an error and stops. With no regular-profile footprint, show the personal-setup/demo choice; choosing demo does not persist a mode or onboarding-complete marker, so the choice appears again on the next regular launch until personal setup creates a regular-profile footprint. Starting demo from Settings closes the normal session and relaunches the same installed app with `--demo` as a one-shot argument; the next ordinary launch follows regular-profile detection and starts normal mode when a regular profile exists.

Initialize fictional demo data once for a new demo profile and preserve it across launches. Demo sync uses a local simulator, never FinTS, network access, or bank credentials. Its per-account cursor advances through non-overlapping date ranges only after successful sync; retries return the same batch, and exhausted feeds return no new transactions. The regular profile continues to use the production FinTS sync path.

Resetting both Accounts, transactions, sync history, and activity log and Categories, rules, and labels in Settings → Reset data schedules restoration of sample data and the initial sync cursor on the next demo launch. The trigger is independent of Stored bank credentials and Application settings. Resetting only one seed-bearing group remains selective and does not schedule reseeding. Store the reseed marker outside resettable application settings; the current session stays reset until restart. Reuse the existing Reset data UI.

## Consequences

- Demo settings, data, and backups cannot collide with the regular profile through normal launch arguments or UI settings.
- Demo history is pre-classified and labeled; demo sync does not auto-apply category rules, matching production sync behavior.
- Demo-specific startup, seeding, and sync behavior require tests alongside unchanged normal-mode behavior.
