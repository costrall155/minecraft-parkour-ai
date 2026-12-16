# Minecraft Parkour AI

A client-side Fabric mod for Minecraft 1.21.11. It scans nearby collision surfaces, selects a reachable platform, controls movement locally, and records attempts and strategy context in SQLite.

## Controls
- **K** — Start / Stop
- **L** — Pause / Resume
- **H** — Toggle HUD
- **J** — Toggle detailed statistics

## Build
Use GitHub Actions. The workflow compiles for Java 21 and uploads the remapped mod JAR. The game itself is not needed in CI.

## Data
The database is stored under `config/parkour-ai/parkour.db`. Back up this folder before deleting configuration data.

## Important
The first implementation is a conservative prototype. Parkour physics, server latency, moving platforms, and course-specific mechanics can affect results. Test in a private world first.
