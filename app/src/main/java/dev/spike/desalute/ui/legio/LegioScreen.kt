package dev.spike.desalute.ui.legio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.spike.desalute.R
import dev.spike.desalute.ui.theme.RomanNumerals
import dev.spike.desalute.ui.theme.RomanusColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Sky = RomanusColors.Marble
private val Road = Color(0xFFBFB6A8)
private val RoadJoint = Color(0xFF9E9485)
private val Tunic = Color(0xFFA8322A)
private val Bronze = Color(0xFFB08A3E)
private val Skin = Color(0xFFD9A47A)
private val Leather = Color(0xFF5B3A23)
private val Terracotta = RomanusColors.Terracotta
private val Iron = Color(0xFF6E6E6E)
private val Wood = Color(0xFF7A5230)

/** World units visible across the screen; the road is drawn from x = 0 to this. */
private const val VISIBLE_WIDTH = 640f

/** Hidden runner: tap to jump, press and hold to duck. Reached by long-pressing the laurel. */
@Composable
fun LegioScreen(best: Int, onScore: (Int) -> Unit, onBack: () -> Unit) {
    val game = remember { LegioGame() }
    var frame by remember { mutableLongStateOf(0L) }
    var reported by remember { mutableLongStateOf(-1L) }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()

    LaunchedEffect(game) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) game.step((now - last) / 1_000_000_000f)
                last = now
                frame = now
            }
        }
    }

    // Reading the frame counter here (not only inside the Canvas) makes the score and the
    // start/end texts recompose with the game, which itself is plain, non-observable state.
    @Suppress("UNUSED_VARIABLE")
    val tick = frame

    // Report each finished run once.
    if (game.state == LegioGame.State.OVER && reported != game.distance.toLong()) {
        reported = game.distance.toLong()
        LaunchedEffect(reported) { onScore(game.score) }
    }

    val description = stringResource(R.string.legio_title)
    Box(
        Modifier
            .fillMaxSize()
            .background(Sky)
            .semantics { contentDescription = description }
            .pointerInput(game) {
                detectTapGestures(onPress = {
                    // Short press = jump; holding longer than a moment = duck until release.
                    val duckLater = scope.launch {
                        delay(170)
                        game.duck(true)
                    }
                    tryAwaitRelease()
                    duckLater.cancel()
                    val wasDucking = game.ducking
                    game.duck(false)
                    if (!wasDucking) game.jump()
                })
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            frame // redraw every frame
            val scale = size.width / VISIBLE_WIDTH
            val groundY = size.height * 0.72f
            fun x(world: Float) = world * scale
            fun y(world: Float) = groundY - world * scale

            // Sun and road.
            drawCircle(Color(0xFFF1D9A0), radius = 34f * scale, center = Offset(size.width * 0.82f, size.height * 0.2f))
            drawRect(Road, Offset(0f, groundY), Size(size.width, size.height - groundY))
            val joint = 48f
            val offset = game.distance % joint
            var jx = -offset
            while (jx < VISIBLE_WIDTH) {
                drawLine(RoadJoint, Offset(x(jx), groundY), Offset(x(jx - 10f), size.height), strokeWidth = 2f)
                jx += joint
            }
            drawLine(RoadJoint, Offset(0f, groundY), Offset(size.width, groundY), strokeWidth = 3f)

            // Milestones every 100 paces, numbered in Roman numerals.
            val mileUnits = 100 * LegioGame.UNITS_PER_PACE
            var mile = (game.distance / mileUnits).toInt()
            while (true) {
                val wx = (mile + 1) * mileUnits - game.distance + LegioGame.PLAYER_X
                if (wx > VISIBLE_WIDTH) break
                if (wx > -40f) milestone(x(wx), groundY, scale, RomanNumerals.of((mile + 1) * 100), measurer)
                mile++
            }

            for (o in game.obstacles) {
                when (o.kind) {
                    LegioGame.Kind.AMPHORA -> amphora(x(o.x), y(o.bottom), o.width * scale, o.height * scale)
                    LegioGame.Kind.PILUM -> pilum(x(o.x), y(o.bottom + o.height / 2), o.width * scale)
                }
            }
            legionary(
                left = x(LegioGame.PLAYER_X),
                bottom = y(game.playerY),
                w = LegioGame.PLAYER_WIDTH * scale,
                h = game.playerHeight * scale,
                stride = if (game.onGround && game.state == LegioGame.State.RUNNING) (game.distance / 18f).toInt() % 2 else 2,
            )
        }

        IconButton(onClick = onBack, modifier = Modifier.safeDrawingPadding().align(Alignment.TopStart)) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back), tint = Leather)
        }
        Column(
            Modifier
                .safeDrawingPadding()
                .align(Alignment.TopEnd)
                .padding(16.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(stringResource(R.string.legio_score, RomanNumerals.of(game.score.coerceAtLeast(1)).takeIf { game.score > 0 } ?: "–"), color = Leather)
            Text(
                stringResource(R.string.legio_best, if (best > 0) RomanNumerals.of(best) else "–"),
                style = MaterialTheme.typography.bodySmall,
                color = Leather,
            )
        }
        val centre = Modifier
            .align(Alignment.Center)
            .padding(24.dp)
        when (game.state) {
            LegioGame.State.READY -> Column(centre, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.legio_title), style = MaterialTheme.typography.headlineMedium, color = Tunic)
                Text(stringResource(R.string.legio_hint), color = Leather, textAlign = TextAlign.Center)
            }
            LegioGame.State.OVER -> Column(centre, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.legio_over, RomanNumerals.of(game.score.coerceAtLeast(1))),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Tunic,
                )
                Text(stringResource(R.string.legio_again), color = Leather, textAlign = TextAlign.Center)
            }
            LegioGame.State.RUNNING -> Unit
        }
    }
}

private fun DrawScope.legionary(left: Float, bottom: Float, w: Float, h: Float, stride: Int) {
    val top = bottom - h
    // Legs: alternate while running, together in the air (stride 2).
    val legH = h * 0.28f
    val legW = w * 0.18f
    val (a, b) = when (stride) {
        0 -> w * 0.22f to w * 0.55f
        1 -> w * 0.32f to w * 0.45f
        else -> w * 0.30f to w * 0.48f
    }
    drawRect(Leather, Offset(left + a, bottom - legH), Size(legW, legH))
    drawRect(Leather, Offset(left + b, bottom - legH), Size(legW, legH))
    // Tunic and lorica (bronze bands).
    val bodyTop = top + h * 0.30f
    drawRect(Tunic, Offset(left + w * 0.15f, bottom - legH - h * 0.12f), Size(w * 0.62f, h * 0.12f))
    drawRect(Bronze, Offset(left + w * 0.18f, bodyTop), Size(w * 0.56f, bottom - legH - h * 0.12f - bodyTop))
    for (i in 1..3) {
        val by = bodyTop + i * (bottom - legH - h * 0.12f - bodyTop) / 4f
        drawLine(Leather, Offset(left + w * 0.18f, by), Offset(left + w * 0.74f, by), strokeWidth = 1.5f)
    }
    // Head, helmet and red crest.
    val headR = w * 0.2f
    val headC = Offset(left + w * 0.48f, top + h * 0.18f)
    drawCircle(Skin, headR, headC)
    drawArc(Bronze, 180f, 180f, useCenter = true, topLeft = Offset(headC.x - headR * 1.1f, headC.y - headR * 1.15f), size = Size(headR * 2.2f, headR * 1.6f))
    drawRect(Tunic, Offset(headC.x - headR * 0.9f, headC.y - headR * 1.75f), Size(headR * 1.8f, headR * 0.6f))
    // Scutum (big curved shield) in front, with a bronze boss.
    val shieldTop = top + h * 0.28f
    drawRoundRect(Tunic, Offset(left + w * 0.62f, shieldTop), Size(w * 0.42f, bottom - shieldTop - h * 0.06f), CornerRadius(4f, 4f))
    drawRoundRect(Bronze, Offset(left + w * 0.62f, shieldTop), Size(w * 0.42f, bottom - shieldTop - h * 0.06f), CornerRadius(4f, 4f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
    drawCircle(Bronze, w * 0.07f, Offset(left + w * 0.83f, shieldTop + (bottom - shieldTop) * 0.45f))
}

private fun DrawScope.amphora(left: Float, bottom: Float, w: Float, h: Float) {
    val body = Path().apply {
        moveTo(left + w * 0.3f, bottom - h * 0.75f)
        cubicTo(left - w * 0.05f, bottom - h * 0.6f, left + w * 0.2f, bottom - h * 0.1f, left + w * 0.5f, bottom)
        cubicTo(left + w * 0.8f, bottom - h * 0.1f, left + w * 1.05f, bottom - h * 0.6f, left + w * 0.7f, bottom - h * 0.75f)
        close()
    }
    drawPath(body, Terracotta)
    drawRect(Terracotta, Offset(left + w * 0.38f, bottom - h), Size(w * 0.24f, h * 0.27f))
    drawLine(Leather, Offset(left + w * 0.3f, bottom - h * 0.92f), Offset(left + w * 0.18f, bottom - h * 0.7f), strokeWidth = 2f)
    drawLine(Leather, Offset(left + w * 0.7f, bottom - h * 0.92f), Offset(left + w * 0.82f, bottom - h * 0.7f), strokeWidth = 2f)
}

private fun DrawScope.pilum(left: Float, centreY: Float, w: Float) {
    // Flies right to left: iron tip at the left end.
    drawLine(Wood, Offset(left + w * 0.3f, centreY), Offset(left + w, centreY), strokeWidth = 4f)
    drawLine(Iron, Offset(left + w * 0.06f, centreY), Offset(left + w * 0.3f, centreY), strokeWidth = 2.5f)
    val tip = Path().apply {
        moveTo(left, centreY)
        lineTo(left + w * 0.08f, centreY - 4f)
        lineTo(left + w * 0.08f, centreY + 4f)
        close()
    }
    drawPath(tip, Iron)
}

private fun DrawScope.milestone(cx: Float, groundY: Float, scale: Float, label: String, measurer: androidx.compose.ui.text.TextMeasurer) {
    val w = 22f * scale
    val h = 46f * scale
    drawRoundRect(Color(0xFFE4DDD0), Offset(cx - w / 2, groundY - h), Size(w, h), CornerRadius(w / 2, w / 2))
    val layout = measurer.measure(label, TextStyle(fontSize = 9.sp, color = Leather))
    drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, groundY - h * 0.6f))
}
