# Rosie Home — S1 Launcher Core (production)

Module `:launcher`, package `com.rosie.home`, version `0.1.0-s1`
(versionCode 1). Single Activity, HOME intent + `RoleManager`
`ROLE_HOME` flow, `LauncherApps` app model, Room + DataStore layout
persistence, backup/restore in Rosie's own format, on-device crash
export. See `~/workspace/rosie-home/scratch/S1_BUILD_LOG.md` for the
build/verification record.

## What S1 is

A minimal but real launcher shell: installs, becomes Home, shows the
first-run starter set (Phone / Messages / Camera / Clock) seeded in
code, each launchable on tap. The 7-pane carousel, Rosie dock, Pocket,
drawer, material and flip clock are S2–S4 — not here.

## Layout of the code

- `MainActivity.kt` — single Activity; Home-role flow (checks both
  role-held and preferred activity, Settings fallback); wires the model,
  repository and document pickers.
- `model/AppModel.kt` — `LauncherApps` model: per-profile lists, live
  callbacks, work-profile badges; private-space apps hidden (D-S17).
- `data/LayoutDb.kt` — Room: `home_items` with an explicit
  `order_index` column; schema version 1.
- `data/Prefs.kt` — DataStore flags; the seed stamp records which DB
  schema version the Room seed was written for.
- `data/Backup.kt` — starter-set resolution (system intents, no
  hardcoded package names) + Rosie-only backup format (D-S22).
- `data/LayoutRepository.kt` — Room + idempotent seeding.
- `crash/CrashExport.kt` — on-device crash export only (D-S26);
  `RosieApp` installs the handler.
- `ui/HomeScreen.kt` — the S1 shell UI.

## Icon

The launcher icon is the confirmed maroon-rose home artwork, adapted:
legacy mipmaps are the full-bleed artwork; the adaptive foreground
insets it to the 66dp safe zone over Pearl Sky, so the system mask
never crops the house or the rose.
