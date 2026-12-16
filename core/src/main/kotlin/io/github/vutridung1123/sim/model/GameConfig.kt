package io.github.vutridung1123.sim.model

object GameConfig {
    const val TILE_SIZE = 1.0f

    // 9 playable columns: -4..+4 centered on 0 (symmetric for Portrait 9:16 & Landscape 16:9)
    const val PLAYABLE_MIN_COL = -4
    const val PLAYABLE_MAX_COL = 4
    const val PLAYABLE_COLS = PLAYABLE_MAX_COL - PLAYABLE_MIN_COL + 1

    // 2 hard border columns each side (-6,-5 and +5,+6) plus decorative terrain out to +-16
    const val HARD_BORDER_MIN_COL = -6
    const val HARD_BORDER_MAX_COL = 6
    const val TERRAIN_MIN_COL = -16
    const val TERRAIN_MAX_COL = 16
    const val TERRAIN_COLS = TERRAIN_MAX_COL - TERRAIN_MIN_COL + 1

    // Wrapping extents for moving vehicles/logs (wide enough for 16:9 landscape)
    const val ENTITY_WRAP_MIN_X = -15.5f
    const val ENTITY_WRAP_MAX_X = 15.5f

    // Fixed Timestep Simulation
    const val FIXED_DT = 1f / 60f
    const val MAX_FRAME_DELTA = 0.1f
    const val MAX_FIXED_STEPS_PER_FRAME = 6

    // Player Movement & Hop Physics (GDD 2.2)
    const val HOP_DURATION = 0.12f
    const val MUD_HOP_COOLDOWN = 0.30f
    const val HOP_MAX_HEIGHT = 0.45f
    const val INPUT_BUFFER_TTL = 0.15f
    const val INPUT_BUFFER_MIN_PROGRESS = 0.65f
    const val LAND_SQUASH_DURATION = 0.05f
    const val BUMP_ANIM_DURATION = 0.10f
    const val SMART_SNAP_MAX_DIST = 0.65f

    // Hitboxes & River Forgiveness (GDD 3.1C & 3.2)
    const val PLAYER_HITBOX_HALF_W = 0.325f
    const val PLAYER_RIVER_FOOT_HALF_W = 0.275f
    const val RIVER_EDGE_FORGIVENESS = 0.15f
    const val COIN_PICKUP_RADIUS = 0.75f

    // River bounds: center outside [-4.5, 4.5] drifts off playable area -> death
    const val RIVER_BOUNDS_MIN_COL = -4.5f
    const val RIVER_BOUNDS_MAX_COL = 4.5f

    // Surface elevations (world Y)
    const val SURFACE_SAFE_Y = 0.0f
    const val SURFACE_ROAD_Y = -0.04f
    const val SURFACE_RIVER_WATER_Y = -0.35f
    const val SURFACE_LOG_Y = -0.05f
    const val SURFACE_RAIL_Y = -0.02f

    // Camera Tracking & Forced Scroll (Refined GDD 2.3 — fair during train wait!)
    const val CAMERA_BASE_SPEED = 0.65f
    const val CAMERA_MAX_BONUS = 0.75f
    const val CAMERA_SCORE_FACTOR = 0.004f
    const val CAMERA_TRAIN_PACING_FACTOR = 0.35f
    const val CAMERA_LEAD_THRESHOLD = 2.0f
    const val CAMERA_BOTTOM_DEATH_BEHIND = 4.2f
    const val IDLE_EAGLE_TIMEOUT = 7.0f

    // Viewport & Streaming window
    const val LANES_AHEAD = 26
    const val LANES_BEHIND_KEEP = 8

    // Railroad Timings (GDD 3.1D)
    const val TRAIN_IDLE_MIN = 4.0f
    const val TRAIN_IDLE_MAX = 9.0f
    const val TRAIN_WARNING_DURATION = 1.5f
    const val TRAIN_SPEED_MIN = 25.0f
    const val TRAIN_SPEED_MAX = 35.0f
    const val TRAIN_LENGTH_MIN = 12.0f
    const val TRAIN_LENGTH_MAX = 18.0f

    // Cracked Lily & Turtle & Crocodile Timings (GDD 3.1C)
    const val CRACKED_LILY_DURATION = 1.2f
    const val TURTLE_FLOAT_TIME = 3.5f
    const val TURTLE_WARN_TIME = 1.2f
    const val TURTLE_SUBMERGE_TIME = 1.8f
    const val TURTLE_SURFACE_TIME = 0.5f
    const val CROC_CLOSED_TIME = 2.6f
    const val CROC_OPEN_TIME = 1.6f

    // Emergency Vehicle Warning
    const val POLICE_WARN_TIME = 1.0f

    // Flow / Fever (GDD 5.2)
    const val STREAK_WINDOW_SECONDS = 0.65f
    const val FEVER_REQUIRED_STREAK = 15
    const val FEVER_DURATION = 5.0f

    // Revive & Shield Invincibility
    const val SHIELD_SAVED_INVINCIBLE = 1.5f
    const val REVIVE_INVINCIBLE = 2.0f
    const val DYING_ANIM_DURATION = 0.75f
    const val RESUME_COUNTDOWN_DURATION = 3.0f

    // Time Attack (GDD 5.3)
    const val TIME_ATTACK_INITIAL_SECONDS = 60.0f
    const val TIME_ATTACK_CHECKPOINT_ROWS = 30
    const val TIME_ATTACK_BONUS_SECONDS = 10.0f

    // Pool capacities (GDD 8.4)
    const val POOL_LANES = 48
    const val POOL_ENTITIES = 240
    const val POOL_COLLECTIBLES = 64
}
