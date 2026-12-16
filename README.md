# 🐔 Crossy Journey — Endless 3D Arcade Crossing

![Kotlin](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF?logo=kotlin&logoColor=white)
![libGDX](https://img.shields.io/badge/libGDX-1.14.0-E74A45)
![Platforms](https://img.shields.io/badge/Platforms-Android%20%7C%20Desktop%20(Win%2FmacOS%2FLinux)-2ec4b6)
![Tests](https://img.shields.io/badge/Unit%20%26%20QA%20Tests-33%20Passed-success)

**Crossy Journey** là trò chơi **Endless 3D Arcade Crossing** xây dựng bằng **libGDX + Kotlin**, kết hợp đồ họa **3D Voxel góc nhìn Isometric/Perspective**, vật lý lưới sắc nét 60Hz và hệ thống Meta-Game hoàn chỉnh (27 nhân vật, 5 Biome 3D, Gacha Pity, Nhiệm vụ, Season Pass, 4 chế độ chơi, Ghost Replay, và mã hóa Save AES-256/HMAC-SHA256).

---

## ✨ Tính năng nổi bật

### 🎮 Core Gameplay & Cảm giác điều khiển (Game Feel)
- **Grid Physics chuẩn xác 60Hz**: Quỹ đạo nhảy parabol `0.12s`, hoạt ảnh **Squash & Stretch** (nén lấy đà khi giữ phím/chạm, duỗi khi bật nhảy, nén nhẹ khi tiếp đất), xoay theo hướng nhảy và phản hồi cụng vật cản.
- **Input Buffering (`150ms`) & Smart Snap**: Tự động đệm lệnh nhảy trong cửa sổ `65%–99%` cú nhảy và tự nắn góc đáp an toàn khi nhảy từ gỗ trôi nhanh lên bờ cỏ.
- **Camera thông minh**: Tự động cuộn tăng dần theo điểm kết hợp **Dynamic Pacing** (giảm tốc công bằng khi đang chờ tàu hỏa), bám mượt đàn hồi và rung màn hình theo **Trauma²**.
- **Origin-Relative 3D Rendering**: Khử hoàn toàn sai số dấu phẩy động trên GPU ngay cả khi điểm số vượt quá `10.000+`.

### 🌍 Bản đồ vô tận & Hệ thống Địa hình (Zone 0 → Zone 5)
- **Procedural Chunk Generator + Solvability Validator**: Sinh địa hình theo cụm 1–6 làn kèm kiểm chứng **BFS bitmask** bảo đảm 0% ngõ cụt, khoảng cách xe `G_min ≥ 2.2` và khoảng cách gỗ `G_max ≤ 4.5`.
- **Kịch bản FTUE (Zone 0)**: 15 hàng đầu tiên hướng dẫn tự nhiên cách né xe, đi trên gỗ, nhảy bèo và nhặt Power-up đầu tiên.
- **Đầy đủ thực thể & làn đặc biệt**:
  - **Road & Expressway**: 5 loại phương tiện (Xe máy, Sedan, Van, Xe tải, **Xe Cảnh sát** có còi + cảnh báo sớm `1.0s`), đường cao tốc 2 chiều có dải phân cách.
  - **River**: Gỗ ngắn/trung/dài, Bèo tĩnh, **Bèo vỡ** (chìm sau `1.2s`), **Đàn rùa lặn** (FSM 4 trạng thái), **Cá sấu** (thân an toàn, hàm há gây chết).
  - **Railroad**: Chu kỳ `IDLE → WARNING (1.5s, đèn chớp + rào chắn + chuông) → PASSING → COOLDOWN`, mở khóa đường ray đôi ở Zone 4+.
  - **Special Lanes**: **Làn Băng trơn** (trượt thêm 1 ô) & **Làn Bùn lầy** (tăng thời gian hồi nhảy lên `0.30s`).
- **Chu kỳ Thời tiết & Ngày/Đêm**: Tự động chuyển mượt mỗi 100 điểm giữa *Ban ngày → Đêm (đèn pha hình nón 3D + đèn quanh nhân vật) → Mưa → Sương mù (Zone 4+)*.

### ⚡ Power-ups, Fever Combo & 4 Chế độ chơi
- **5 Power-ups nâng cấp Lv.1 → Lv.5**: `Bubble Shield`, `Coin Magnet`, `Hourglass Slow-Mo`, `Rocket / Wings` (bay bất tử 15–25 hàng & tự tìm ô đáp an toàn), `2x Score Star`.
- **Flow / Fever System**: Nhảy tiến liên tục 15 bước (`≤ 0.65s`/bước) kích hoạt **FEVER (5s)** — hào quang vàng, thưởng xu mỗi bước và nâng tông nhạc theo thang âm.
- **4 Chế độ chơi**:
  1. **Classic Endless** — Chế độ vô tận kinh điển.
  2. **Daily Challenge** — Seed & Modifier toàn cầu cố định 24h theo ngày UTC (*Không gỗ dài*, *Tốc độ 1.5x*, *Toàn đường ray & sông*).
  3. **Time Attack** — Đua tốc độ 60 giây, vượt cổng Checkpoint mỗi 30 hàng cộng `+10s`.
  4. **Ghost Race** — Đua song song với bóng ma phát lại kỷ lục cá nhân (PB) đồng bộ từng tick.

### 🏆 Meta-Game, Kinh tế, Âm thanh & Tiếp cận
- **27 Nhân vật & 5 Biome 3D**: 4 bậc hiếm (*Common 60%*, *Rare 25% + Trail VFX*, *Epic 12% đổi Biome: Đồng cỏ / Mặt trăng / Làng Sakura / Thành phố Neon / Đền Vàng*, *Legendary/Secret 3%* với điều kiện mở khóa ẩn).
- **Gacha Pity & Kinh tế kép**: Bảo hiểm Rare+ sau 10 lần quay, Epic+ sau 30 lần quay, hoàn mảnh **Token** khi quay trùng; Quà 4 giờ, Daily Login 7/28 ngày, 3 Nhiệm vụ ngày + 5 Nhiệm vụ tuần + Đổi nhiệm vụ, Season Pass 30 mốc, Bảng hạng tuần 30 người.
- **Âm thanh & VFX**: 300 hạt 3D + sóng nước, **Adaptive BGM 3 tầng** (Cơ bản → Trống Zone 2+ → Synth Arpeggio Fever), pitch randomization và **2D Spatial Audio**.
- **UI/UX & Bảo mật**: Instant-Play Menu, **Polaroid Death Snapshot** (chụp khoảnh khắc chết + Chia sẻ), đa ngôn ngữ **Tiếng Việt / English / 日本語**, chế độ **Mù màu**, **Giảm rung màn hình**, và file save mã hóa **AES-256-CBC + HMAC-SHA256**.

---

## 🕹️ Điều khiển (Controls)

| Hành động | Desktop (Keyboard) | Mobile (Touch) |
|---|---|---|
| **Nhảy tiến** | `W` / `↑` / `Space` | Chạm nhẹ bất kỳ (Tap) hoặc Vuốt lên |
| **Nhảy lùi / Trái / Phải** | `S` `A` `D` hoặc `↓` `←` `→` | Vuốt xuống / Trái / Phải (deadzone 24dp) |
| **Lấy đà (Charge Squash)** | Nhấn giữ phím di chuyển | Nhấn giữ màn hình trước khi thả |
| **Tạm dừng** | `ESC` / `P` | Nút `||` góc trên trái / Nút Back |
| **Đổi khung 16:9 ↔ 9:16** | `F9` *(giả lập Mobile ngay trên PC)* | — |

---

## 🏗️ Kiến trúc Hệ thống

```mermaid
flowchart LR
    Input["CrossyInputController\n(Keyboard + Touch)"] --> Sim["sim/ GameWorld\n(Pure Kotlin 60Hz, Zero-Alloc)"]
    Sim -->|"Read-only State + EventBus"| Render["render/ WorldRenderer\n(3D Origin-Relative + Particles + Audio)"]
    Sim -->|"Run Stats & Replay"| Meta["meta/\n(AES/HMAC Save, Gacha, Quests, Modes)"]
    Meta --> UI["ui/ Scene2D\n(ExtendViewport, FreeType VI/EN/JP)"]
    Platform["platform/ Interfaces"] -.->|"Android / Desktop Impl"| Render
    Platform -.-> Meta
```

### Cấu trúc thư mục
```text
Crossing_Crossing/
├── core/src/main/kotlin/io/github/vutridung1123/
│   ├── CrossyJourneyGame.kt       # Entry point điều phối toàn bộ vòng đời game
│   ├── sim/                       # Pure Kotlin simulation (zero graphics imports)
│   │   ├── engine/                # FixedStepLoop, GameEventBus, SeededRng, SimplePool
│   │   ├── state/                 # GamePhase, PlayerActionState, MoveDir, DeathCause, GameMode
│   │   ├── model/                 # GameConfig, LaneModels, PlayerState, PowerUpLevels
│   │   ├── systems/               # InputBufferSystem, CameraSystem
│   │   ├── generator/             # DifficultyCurve, SolvabilityValidator, ChunkGenerator
│   │   └── world/                 # GameWorld (vật lý, va chạm, pooling, hồi sinh)
│   ├── meta/                      # Economy, Gacha, Quests, SeasonPass, Replay, AdPacing, Save (AES/HMAC)
│   ├── render/                    # VoxelModelLibrary, WorldRenderer, ParticleSystem3D, AudioManager, SnapshotCapture
│   ├── ui/                        # UiTheme (FreeType), Localization (VI/EN/JP), CrossyInputController, GameUiController
│   └── platform/                  # Hardware & SDK service interfaces + Default/Desktop implementations
├── core/src/test/kotlin/          # 33 JUnit 5 tests (Core, 25k-row Soak, Replay, Meta/Crypto, QA Checklist)
├── lwjgl3/                        # Desktop launcher (Windows / macOS / Linux)
├── android/                       # Android launcher (Haptics, DisplayCutout, ProGuard rules)
└── assets/
    ├── fonts/                     # BeVietnamPro (VI/EN) & KosugiMaru (JP)
    └── audio/                     # 16 SFX + 3-layer synced Adaptive BGM (.wav)
```

---

## 🚀 Cài đặt, Chạy thử & Build

### Yêu cầu môi trường
- **JDK 17+** (khuyến nghị JDK 17 hoặc JDK 21)
- **Android SDK** (compileSdk 35, minSdk 21) nếu build cho Android

### Các lệnh Gradle thường dùng

```bash
# 1. Chạy toàn bộ 33 Unit & QA Tests (bao gồm soak test 25.000 hàng)
./gradlew :core:test

# 2. Chạy trực tiếp bản Desktop (bấm F9 để chuyển thử màn hình dọc 9:16)
./gradlew :lwjgl3:run

# 3. Đóng gói file JAR chạy độc lập cho Desktop
./gradlew :lwjgl3:jar
# Output: lwjgl3/build/libs/CrossingCrossing-1.0.0.jar

# 4. Đóng gói file Android Debug APK
./gradlew :android:assembleDebug
# Output: android/build/outputs/apk/debug/android-debug.apk
```

*(Trên Windows PowerShell dùng `.\gradlew.bat` thay cho `./gradlew`.)*

---

## 🔧 Mở rộng Asset 3D & Tích hợp SDK Thương mại

- **Thay model 3D `.glb` tùy chỉnh**: Đặt file `.glb` (từ MagicaVoxel / Blender) vào `assets/models/char_<id>.glb` (ví dụ: `assets/models/char_chicken.glb`). `VoxelModelLibrary` sẽ tự động ưu tiên nạp `.glb` qua `gdx-gltf` mà không cần sửa code.
- **Thay âm thanh / nhạc nền**: Ghi đè trực tiếp các file `.wav` tương ứng trong `assets/audio/` (`bgm_layer1..3.wav` cần cùng độ dài loop để đồng bộ nhịp).
- **Gắn SDK thật (AdMob, Google Play Billing, Play Games Cloud Save, Firebase Analytics)**: Chỉ cần thay các adapter mặc định trong `android/src/main/kotlin/io/github/vutridung1123/android/AndroidPlatformBridge.kt` implement đúng các interface trong `platform/PlatformServices.kt`.
