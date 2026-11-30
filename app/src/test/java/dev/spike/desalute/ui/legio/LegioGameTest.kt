package dev.spike.desalute.ui.legio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegioGameTest {
    private fun LegioGame.run(seconds: Float, everyFrame: LegioGame.() -> Unit = {}) {
        var t = 0f
        while (t < seconds && state == LegioGame.State.RUNNING) {
            everyFrame()
            step(1f / 60f)
            t += 1f / 60f
        }
    }

    private fun started() = LegioGame(seed = 7).apply { jump(); run(0.8f) } // land after the start jump

    @Test
    fun firstTapStartsWithAJumpThatLandsAgain() {
        val g = LegioGame(seed = 1)
        assertEquals(LegioGame.State.READY, g.state)
        g.jump()
        assertEquals(LegioGame.State.RUNNING, g.state)
        g.step(1f / 60f)
        assertTrue(g.playerY > 0f)
        g.run(0.8f)
        assertTrue(g.onGround)
    }

    @Test
    fun noDoubleJumpInTheAir() {
        val g = started()
        g.restart()
        g.jump()
        g.step(0.1f) // capped to 1/30 s
        val y = g.playerY
        g.jump()
        g.step(1f / 60f)
        assertTrue(g.playerY >= y - 1f) // still on the first arc, no new boost
    }

    private fun amphora(x: Float = 140f) = LegioGame.Obstacle(LegioGame.Kind.AMPHORA, x, 0f, 24f, 40f)
    private fun pilum(x: Float = 140f) = LegioGame.Obstacle(LegioGame.Kind.PILUM, x, LegioGame.PILUM_BOTTOM, 56f, 6f)

    @Test
    fun runningIntoAnAmphoraEndsTheMarch() {
        val g = started()
        g.place(amphora())
        g.run(2f)
        assertEquals(LegioGame.State.OVER, g.state)
    }

    @Test
    fun jumpingClearsAnAmphora() {
        val g = started()
        g.place(amphora(x = 200f))
        // Jump when the amphora is close.
        var cleared = false
        g.run(2f) {
            val a = obstacles.firstOrNull()
            if (a == null || a.x + a.width < LegioGame.PLAYER_X) cleared = true
            if (onGround && a != null && a.x < 150f && a.x > LegioGame.PLAYER_X) jump()
        }
        assertEquals(LegioGame.State.RUNNING, g.state)
        assertTrue(cleared)
    }

    @Test
    fun standingTallIsHitByAPilum() {
        val g = started()
        g.place(pilum())
        g.run(2f)
        assertEquals(LegioGame.State.OVER, g.state)
    }

    @Test
    fun duckingPassesUnderAPilum() {
        val g = started()
        g.place(pilum())
        g.duck(true)
        g.run(1.5f)
        assertEquals(LegioGame.State.RUNNING, g.state)
    }

    @Test
    fun theLegionSpeedsUpAndScoresPaces() {
        val g = LegioGame(seed = 3)
        g.jump()
        val start = g.speed
        // Survive by jumping every amphora and ducking every pilum.
        g.run(20f) {
            val next = obstacles.firstOrNull { it.x + it.width > LegioGame.PLAYER_X }
            duck(next?.kind == LegioGame.Kind.PILUM && next.x < 160f)
            if (onGround && next?.kind == LegioGame.Kind.AMPHORA && next.x < 150f) jump()
        }
        assertTrue(g.speed > start)
        assertTrue(g.score > 100)
    }

    @Test
    fun tapAfterACrashStartsAgain() {
        val g = started()
        g.place(amphora())
        g.run(2f)
        g.jump()
        assertEquals(LegioGame.State.RUNNING, g.state)
        assertEquals(0, g.score)
        assertTrue(g.obstacles.isEmpty())
    }

    @Test
    fun sameSeedSameRoad() {
        fun road(seed: Long) = LegioGame(seed).apply { jump(); run(5f) { duck(true) } }.let { it.state to it.score }
        assertEquals(road(42), road(42))
    }
}
