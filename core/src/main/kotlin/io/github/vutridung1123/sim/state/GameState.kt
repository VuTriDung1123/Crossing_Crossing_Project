package io.github.vutridung1123.sim.state

enum class GamePhase {
    MENU,
    PLAYING,
    PAUSED,
    RESUMING,
    REVIVE_PROMPT,
    DYING,
    GAME_OVER
}

enum class PlayerActionState {
    IDLE,
    CHARGING,
    HOPPING,
    FLYING,
    DYING,
    DEAD
}

enum class MoveDir(val dCol: Int, val dRow: Int, val yawDeg: Float) {
    UP(0, 1, 0f),
    DOWN(0, -1, 180f),
    LEFT(-1, 0, 90f),
    RIGHT(1, 0, -90f)
}

enum class DeathCause {
    NONE,
    CAR,
    TRAIN,
    WATER,
    OUT_OF_BOUNDS,
    EAGLE_CAMERA,
    EAGLE_IDLE,
    CROCODILE,
    TIME_UP
}

enum class GameMode(val id: String) {
    CLASSIC("classic"),
    DAILY_CHALLENGE("daily"),
    TIME_ATTACK("time_attack"),
    GHOST_RACE("ghost_race")
}

enum class DailyModifier(val id: String) {
    NONE("none"),
    NO_LONG_LOGS("no_long_logs"),
    SPEED_1_5X("speed_1_5x"),
    RAILS_AND_RIVERS("rails_and_rivers")
}
