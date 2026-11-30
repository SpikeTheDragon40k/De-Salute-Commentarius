package dev.spike.desalute.ui.legio

import kotlin.random.Random

/**
 * Legio Currit: a legionary runs along a Roman road, jumping over amphorae and ducking under
 * flying pila. Pure game logic in world units (ground at y = 0, y grows upwards), so it can be
 * tested without a screen; [LegioScreen] only draws it and feeds it taps and frame times.
 */
class LegioGame(private val seed: Long = System.nanoTime()) {

    enum class Kind { AMPHORA, PILUM }

    /** [x] is the left edge, [bottom] the lowest point, both in world units. */
    data class Obstacle(val kind: Kind, val x: Float, val bottom: Float, val width: Float, val height: Float)

    enum class State { READY, RUNNING, OVER }

    var state = State.READY
        private set
    var playerY = 0f
        private set
    var ducking = false
        private set
    var speed = START_SPEED
        private set

    /** Distance run, in world units; [score] turns it into paces. */
    var distance = 0f
        private set
    var obstacles: List<Obstacle> = emptyList()
        private set

    private var velocityY = 0f
    private var nextSpawnIn = 0f
    private var random = Random(seed)

    val score: Int get() = (distance / UNITS_PER_PACE).toInt()
    val onGround: Boolean get() = playerY <= 0f
    val playerHeight: Float get() = if (ducking && onGround) DUCK_HEIGHT else STAND_HEIGHT

    /** Tap: start, jump, or start again after a crash. */
    fun jump() {
        when (state) {
            State.READY -> {
                restart()
                launch()
            }
            State.RUNNING -> if (onGround) launch()
            State.OVER -> restart()
        }
    }

    private fun launch() {
        ducking = false
        velocityY = JUMP_VELOCITY
    }

    /** Press and hold: duck while on the ground (ignored in the air). */
    fun duck(down: Boolean) {
        ducking = down && state == State.RUNNING
    }

    fun restart() {
        state = State.RUNNING
        playerY = 0f
        velocityY = 0f
        ducking = false
        speed = START_SPEED
        distance = 0f
        obstacles = emptyList()
        nextSpawnIn = FIRST_SPAWN_DELAY
        random = Random(seed + 1)
    }

    /** For tests: make [obstacle] the only one on the road. */
    internal fun place(obstacle: Obstacle) {
        obstacles = listOf(obstacle)
        nextSpawnIn = Float.MAX_VALUE
    }

    /** Advances the game by [dt] seconds (capped, so a paused frame can't teleport anything). */
    fun step(dt: Float) {
        if (state != State.RUNNING) return
        val t = dt.coerceIn(0f, MAX_STEP)

        // The runner.
        velocityY -= GRAVITY * t
        playerY = (playerY + velocityY * t).coerceAtLeast(0f)
        if (playerY == 0f && velocityY < 0f) velocityY = 0f

        // The road.
        speed = (speed + ACCELERATION * t).coerceAtMost(MAX_SPEED)
        distance += speed * t
        obstacles = obstacles
            .map { it.copy(x = it.x - speed * t) }
            .filter { it.x + it.width > -50f }

        nextSpawnIn -= t
        if (nextSpawnIn <= 0f) {
            obstacles = obstacles + spawn()
            // Gaps shrink a little as the legion speeds up, but always leave room to land.
            nextSpawnIn = random.nextFloat() * 0.9f + 0.9f * (START_SPEED / speed) + 0.35f
        }

        if (obstacles.any { hits(it) }) state = State.OVER
    }

    private fun spawn(): Obstacle = if (score > PILA_FROM_PACES && random.nextFloat() < 0.35f) {
        Obstacle(Kind.PILUM, SPAWN_X, bottom = PILUM_BOTTOM, width = 56f, height = 6f)
    } else {
        Obstacle(Kind.AMPHORA, SPAWN_X, bottom = 0f, width = 24f, height = 34f + random.nextFloat() * 10f)
    }

    private fun hits(o: Obstacle): Boolean {
        // A little forgiveness on every side, as in every good runner game.
        val left = PLAYER_X + 4f
        val right = PLAYER_X + PLAYER_WIDTH - 4f
        val bottom = playerY + 2f
        val top = playerY + playerHeight - 2f
        return right > o.x && left < o.x + o.width && top > o.bottom && bottom < o.bottom + o.height
    }

    companion object {
        const val PLAYER_X = 60f
        const val PLAYER_WIDTH = 30f
        const val STAND_HEIGHT = 62f
        const val DUCK_HEIGHT = 34f

        /** Flying pila pass at head height: under them only when ducking. */
        const val PILUM_BOTTOM = 40f
        const val SPAWN_X = 900f

        const val GRAVITY = 2600f
        const val JUMP_VELOCITY = 860f
        const val START_SPEED = 330f
        const val MAX_SPEED = 820f
        const val ACCELERATION = 9f
        const val FIRST_SPAWN_DELAY = 1.2f
        const val MAX_STEP = 1f / 30f
        const val UNITS_PER_PACE = 15f
        const val PILA_FROM_PACES = 60
    }
}
