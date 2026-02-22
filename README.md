# Recall

In-client tick replay recorder and session reviewer for RuneLite.

## Implemented now

- Tick-by-tick recording of actors and selected game events.
- Per-tick combat telemetry (damage to you, damage by you, hitsplat type/category, inferred source/target).
- Per-tick resource snapshot (HP, Prayer, Run energy) and equipment snapshot (item IDs by slot).
- Per-tick combat state snapshot (combat skill levels, spec energy, poison value, active prayers, weight).
- Per-tick local target + world context (base coords, game cycle, map regions, instanced flag) for web replay alignment.
- Per-tick inventory snapshot (slot, item ID, quantity) for consumable/resource timelines.
- In-plugin replay timeline with play/pause, stepping, and speed control.
- External scene replay viewport with timeline sync.
- Tick capture includes actors, projectiles, graphics effects, and replay events.
- Automatic session save on stop recording.
- Saved-session browser (refresh + load).
- Session analysis summary (events, actor counts, movement, damage totals, max hits, type/target breakdowns).
- CSV export for the currently loaded session.
- WEB export (`.web.json`) with precomputed timelines and combat breakdowns for faster website loading.

## Storage paths

- Sessions: `%USERPROFILE%\.runelite\recall\sessions`
- CSV + WEB exports: `%USERPROFILE%\.runelite\recall\exports`

## Web viewer (local test site)

1. In plugin UI, load a session and click `WEB` to export a web report JSON.
2. Serve the local site:

```powershell
.\scripts\serve-web.ps1 -Port 8080
```

3. Open `http://localhost:8080` and load the `.web.json` file from your exports directory.

The viewer can also open raw session JSON files from `%USERPROFILE%\.runelite\recall\sessions`.

## Local development

```powershell
.\gradlew.bat run
```

## Build a sideload jar

```powershell
.\gradlew.bat clean shadowJar
```

Output:

```text
build\libs\recall-1.0-SNAPSHOT-all.jar
```

## Install to sideloaded-plugins

```powershell
.\scripts\install-local.ps1
```

Launch RuneLite with:

```text
--developer-mode
```
