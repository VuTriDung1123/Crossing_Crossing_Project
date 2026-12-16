# Crossy Journey (Endless 3D Arcade Crossing)

A 3D Voxel Endless Arcade Crossing game built with **libGDX 1.14 + Kotlin 2.2** targeting **Android** (Portrait 9:16) and **Desktop** (Windows / macOS / Linux 16:9 with `F9` Portrait preview).

## Architecture Overview

- `core/src/main/kotlin/io/github/vutridung1123/`
  - `sim/` — Pure Kotlin 60Hz fixed-timestep game simulation (zero graphics imports, fully unit-tested): `GameWorld`, `ChunkGenerator` (Zone 0–5 + FTUE), `SolvabilityValidator` (bitmask BFS), `DifficultyCurve`, `InputBufferSystem` (150ms), `CameraSystem` (Dynamic Pacing + Trauma² shake), object pooling (`LaneData`, `LaneEntity`, `CollectibleItem`).
  - `render/` — Origin-relative 3D Voxel Renderer (`WorldRenderer`, `VoxelModelLibrary` with `.glb` override support via `gdx-gltf`), 300-particle `ParticleSystem3D`, Day/Night/Rain/Fog dynamic weather, `SnapshotCapture` (Polaroid PNG), and `AudioManager` (3-layer Adaptive BGM + pitch randomization + 2D spatial audio).
  - `meta/` — Encrypted AES-256 + HMAC-SHA256 `SaveManager` (schema v2 + Cloud Save merge), 27-character `CharacterCatalog` with 5 3D Biomes, `GachaAndShopService` (Pity 10/30 + duplicate Tokens + Lv.1–5 Power-ups + 4h Free Gift), `RetentionEngine` (Daily Login 7/28d, Daily/Weekly Quests + Reroll, 30-Tier Season Pass, 30-player Weekly Leagues), `DailyChallengeProvider`, `InputRecorder` & `GhostPlayer`, and `AdPacingPolicy`.
  - `ui/` — Responsive Scene2D UI (`ExtendViewport`, `gdx-freetype` Vietnamese/English/Japanese fonts, DisplayCutout Safe Area, Instant-Play Menu, Polaroid Game Over, 6 Meta Modals, Colorblind & Reduced Motion support).
  - `platform/` — Clean hardware/SDK interfaces (`HapticService`, `SafeAreaProvider`, `StorageService`, `AdsService`, `IapService`, `AnalyticsService`, `LeaderboardService`, `CloudSaveService`, `ShareService`).
- `lwjgl3/` — Desktop launcher (`1280x720`, press `F9` to toggle `450x800` mobile preview).
- `android/` — Android launcher with vibration Haptics, DisplayCutout support, and ProGuard rules.

## Controls

- **Desktop**: `W / ↑ / Space` (Jump Forward), `S / ↓` (Back), `A / ←` (Left), `D / →` (Right), Hold key to charge squash, `ESC / P` (Pause), `F9` (Toggle 16:9 / 9:16 window).
- **Mobile**: Tap anywhere or Swipe Up (Forward), Swipe Left/Right/Down, Hold to charge squash, Back button / Top-left button (Pause).

## Build, Run & Test

```bash
# Run full JVM unit test suite (simulation, 25,000-row soak test, replay, Gacha pity, AES/HMAC save, QA edge cases)
./gradlew :core:test

# Launch Desktop version
./gradlew :lwjgl3:run

# Build Desktop runnable JAR
./gradlew :lwjgl3:jar

# Build Android Debug APK
./gradlew :android:assembleDebug
```
