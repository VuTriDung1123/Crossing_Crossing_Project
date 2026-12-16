package io.github.vutridung1123.platform

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlatformServicesTest {
    @Test
    fun `in memory storage persists and deletes values`() {
        val storage = InMemoryStorageService()
        storage.writeString("save", "{\"ok\":true}")
        assertEquals("{\"ok\":true}", storage.readString("save"))
        storage.delete("save")
        assertEquals(null, storage.readString("save"))
    }

    @Test
    fun `leaderboard anti-cheat rejects impossible score rate`() {
        val board = LocalLeaderboardService()
        val impossible = LeaderboardSubmission(
            mode = "classic",
            score = 5000,
            durationSeconds = 5.0f,
            jumpsCount = 5000,
            seed = 1234L,
            replayHash = "abc123"
        )
        assertFalse(board.submitScore(impossible))

        val legit = LeaderboardSubmission(
            mode = "classic",
            score = 120,
            durationSeconds = 35.0f,
            jumpsCount = 140,
            seed = 1234L,
            replayHash = "abc123"
        )
        assertTrue(board.submitScore(legit))
        assertTrue(board.getTopEntries("classic").any { it.isCurrentUser && it.score == 120 })
    }
}
