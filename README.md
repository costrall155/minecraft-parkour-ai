# Minecraft Parkour AI

Client-side Fabric mod for Minecraft 1.21.11. It scans nearby collision shapes in 3D, plans routes over multiple platforms, controls movement and camera locally, learns from attempts, and stores strategies and statistics in SQLite.

## Requirements
- Minecraft 1.21.11
- Fabric Loader 0.20.1 or newer
- Fabric API 0.141.7+1.21.11
- Java 21 runtime

## Controls
Default keys are registered under the "Minecraft Parkour AI" category and can be rebound in Options > Controls > Key Binds.

| Key | Action |
| --- | --- |
| K | Start / stop the AI |
| L | Pause / resume (also used by vanilla Advancements; rebind if needed) |
| H | Toggle the HUD |
| J | Open the statistics screen |
| G | Toggle training mode (configurable) |

When the bot is stopped, paused, a screen is open, the player dies, loses control, is teleported, or the world changes, it releases all keys it owns. It never changes normal movement keys while inactive. Sprint is used only for jumps that need it and is always released near narrow platforms and when the run ends.

## Features
- Dynamic scan of nearby blocks within a radius. The scan is cached and refreshes on movement or every few ticks.
- Platform grouping for slabs, stairs, narrow platforms, headroom and multiple landing surfaces.
- Target evaluation in 8 horizontal directions, including behind when a forward route does not exist, plus above/below height differences.
- Multi-step route planning with takeoff and landing points, landing safety, previous platform exclusion, and memory preference.
- Modular movement types: normal, sprint, short, long, diagonal, sideways, stair, ascend, descend, slab, narrow landing, consecutive jumps, delayed block waiting, controlled stop, recovery.
- Smooth camera control with acceleration, deceleration, variable turn speed, small corrections, predictive aim, configurable sensitivity and turn limit. Most large turns are done on the ground.
- Movement profiles: Conservative, Balanced (default), Skilled, Experimental.
- Contextual learning by gap, height, direction, landing size, movement type, slab/stair and headroom. Failed attempts change parameters; verified successful plans are protected.
- Singleplayer training mode with sessions, checkpoints, finish and boundaries, delayed blocks, repeating laps, and optional local course reset.
- Statistics screen with overall/session rates, per-movement and per-obstacle rates, landing accuracy, average ticks, best strategy, most common failure, improvement, verified strategies, and database status.
- SQLite storage with WAL, safe transactions, schema migrations, background writes, automatic and manual backups, restore, and cleanup that never deletes verified strategies.

## Training mode
Press G to toggle training mode, then K to start. Training works locally in Singleplayer and does not need a server or internet connection. Active sessions are saved every few seconds and recovered after restarting Minecraft (restored paused; press K to resume).

Configure your course in `config/parkour-ai/config.properties`:

```properties
course.name=my-course
course.start=0.5,64.0,0.5
course.checkpoints=10.5,64.0,0.5;20.5,66.0,0.5
course.finish=30.5,64.0,0.5
course.bounds=-5,50,-5,40,90,20
course.markerRadius=1.5
course.repeat=true
course.useBoundaries=false
course.resetMode=NONE
```

- Point format: `x,y,z`. Checkpoints are separated by `;`.
- Bounds format: `minX,minY,minZ,maxX,maxY,maxZ`.
- `resetMode`: `NONE`, `TELEPORT_TO_START`, or `CUSTOM`.
- `TELEPORT_TO_START` sends a fixed local Singleplayer command `tp @s x y z` using the numeric start marker. It does not run on servers.
- `CUSTOM` never runs `course.resetCommand` automatically. Use the `CourseResetHandler` interface for your own local reset integration.

Delayed platforms are supported by waiting for new platforms when no route is available, and by waiting briefly for a selected block that disappears.

## Configuration
`config/parkour-ai/config.properties` contains profile, camera sensitivity/max turn speed/acceleration/deceleration/noise/predictive aim, scan interval/radius, route steps, backup settings and course markers. Invalid values fall back to defaults. The statistics screen can cycle profiles, request a backup, restore the latest backup, clean unverified strategies, and toggle training mode.

## Data and backups
- Database: `config/parkour-ai/parkour.db`
- Backups: `config/parkour-ai/backups/`
- Automatic backups run at the configured interval; the newest `backup.maxBackups` files are kept.
- Verified strategies are never deleted by cleanup or overwritten by failed experiments.
- Restore latest copies the newest backup over the database and reloads it. Manual restore of a specific backup is available through `SqliteStore.restoreFrom`.

## Build and tests
Development is done in GitHub Actions (`.github/workflows/build.yml`): Java 21 compilation, full Gradle build, JUnit tests, bytecode/nested SQLite checks, and JAR artifact upload.

The automated tests include a deterministic simulated parkour environment. Simulated results prove the learning loop and parameter adjustment logic; they are not real Minecraft gameplay tests. Real Minecraft physics, server latency, moving blocks and command-block timing must be checked in-game.

## Install
1. Open the latest successful GitHub Actions run on the repository.
2. Download the `minecraft-parkour-ai-jars` artifact.
3. Put the `minecraft-parkour-ai-0.1.0.jar` file into your Minecraft `mods` folder.
4. Start Minecraft with Fabric Loader for 1.21.11 and Fabric API installed.

## Limitations
- Client-side input control depends on local player physics; servers with anticheat, latency, vehicles, water, elytra, or moving platforms are not supported as learning targets.
- Course reset only supports the fixed Singleplayer teleport mode. Custom reset mechanisms must implement the local integration interface.
- Target visibility is limited to the configured scan radius and vertical range.
- Real Minecraft results are not yet verified by an automated in-game test.
