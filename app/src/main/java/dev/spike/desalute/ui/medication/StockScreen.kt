package dev.spike.desalute.ui.medication

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.R
import dev.spike.desalute.data.StockBoxes
import dev.spike.desalute.data.StockView
import kotlin.math.min
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(
    viewModel: MedicationsViewModel,
    view: StockView,
    onEdit: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stock_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
            )
        },
    ) { padding ->
        val rows = ui?.medications ?: return@Scaffold
        val inner = Modifier.padding(padding).fillMaxSize()
        when {
            rows.isEmpty() -> Text(stringResource(R.string.meds_empty), inner.padding(16.dp))
            view == StockView.SHELF -> ShelfView(rows, onEdit, inner)
            else -> StockList(rows, onEdit, inner)
        }
    }
}

@Composable
private fun totalsText(rows: List<MedicationRow>): String {
    val boxes = rows.sumOf { StockBoxes.of(it.item.medication).total }
    return stringResource(
        R.string.stock_totals,
        pluralStringResource(R.plurals.stock_medications, rows.size, rows.size),
        pluralStringResource(R.plurals.stock_boxes, boxes, boxes),
    )
}

/** "2 full boxes + 1 open (12 of 30)", or "No boxes" when the stock is empty. */
@Composable
private fun boxesText(b: StockBoxes): String {
    val full = if (b.full > 0) pluralStringResource(R.plurals.stock_full_boxes, b.full, b.full) else null
    val open = if (b.hasOpen) stringResource(R.string.stock_open_box, b.openUnits, b.unitsPerBox) else null
    return listOfNotNull(full, open).joinToString(" + ").ifEmpty { stringResource(R.string.stock_no_boxes) }
}

@Composable
private fun StockList(rows: List<MedicationRow>, onEdit: (Long) -> Unit, modifier: Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val outline = MaterialTheme.colorScheme.outline
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                totalsText(rows),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        items(rows, key = { it.item.medication.id }) { row ->
            val m = row.item.medication
            val boxes = StockBoxes.of(m)
            Card(Modifier.fillMaxWidth().clickable { onEdit(m.id) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(40.dp, 44.dp)) {
                        val w = 26.dp.toPx()
                        val h = 32.dp.toPx()
                        val left = 4.dp.toPx()
                        if (boxes.total == 0) {
                            drawEmptyBox(left, size.height - 2.dp.toPx(), w, h, outline)
                        } else {
                            drawBox(left, size.height - 2.dp.toPx(), w, h, boxColor(m.name, dark), boxes.hasOpen)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(m.name, style = MaterialTheme.typography.titleMedium)
                        Text(boxesText(boxes), style = MaterialTheme.typography.bodyMedium)
                        val left = stringResource(R.string.med_left, pluralStringResource(R.plurals.med_units, m.stock, m.stock))
                        val days = row.daysLeft?.let { pluralStringResource(R.plurals.med_days_left, it, it) }
                        Text(
                            if (days != null) "$left · $days" else left,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (row.needsReorder) {
                            Text(stringResource(R.string.med_reorder), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }
    }
}

private val PILE_WIDTH = 92.dp
private val PILE_HEIGHT = 118.dp

/** A pile with three or more boxes takes two places on the shelf, so they can spread out. */
private fun slotsFor(row: MedicationRow, perShelf: Int): Int =
    if (StockBoxes.of(row.item.medication).total >= 3) min(2, perShelf) else 1

/** Fills shelves left to right, starting a new shelf when the next pile doesn't fit. */
private fun packShelves(rows: List<MedicationRow>, perShelf: Int): List<List<MedicationRow>> {
    val shelves = mutableListOf<MutableList<MedicationRow>>()
    var used = perShelf
    for (row in rows) {
        val slots = slotsFor(row, perShelf)
        if (used + slots > perShelf) {
            shelves += mutableListOf<MedicationRow>()
            used = 0
        }
        shelves.last() += row
        used += slots
    }
    return shelves
}

@Composable
private fun ShelfView(rows: List<MedicationRow>, onEdit: (Long) -> Unit, modifier: Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val frame = MaterialTheme.colorScheme.outline
    val inside = MaterialTheme.colorScheme.surfaceContainerHigh
    val wood = MaterialTheme.colorScheme.surfaceContainerHighest
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 16.dp),
    ) {
        Text(
            totalsText(rows),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.stock_tap_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        Box {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .border(6.dp, wood, RoundedCornerShape(6.dp))
                    .border(1.dp, frame, RoundedCornerShape(6.dp))
                    .padding(6.dp)
                    .background(inside),
            ) {
                val perShelf = (maxWidth / PILE_WIDTH).toInt().coerceAtLeast(1)
                Column(Modifier.padding(top = 12.dp)) {
                    packShelves(rows, perShelf).forEach { shelf ->
                        val free = perShelf - shelf.sumOf { slotsFor(it, perShelf) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            shelf.forEach { row -> Pile(row, slotsFor(row, perShelf), dark, onEdit) }
                            if (free > 0) Spacer(Modifier.width(PILE_WIDTH * free))
                        }
                        Plank(shelf, perShelf, free, wood, frame, labelColor)
                    }
                }
            }
            Doors(Modifier.matchParentSize(), wood, frame)
        }
        Text(
            stringResource(R.string.meds_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 24.dp),
        )
    }
}

/**
 * Where one box goes in a pile, in dp from the pile's bottom-left corner: [x] is the left edge of
 * the front face, [lift] how far its bottom sits above the shelf, [rot] a small tilt in degrees.
 */
private data class Placed(
    val x: Float,
    val lift: Float,
    val w: Float,
    val h: Float,
    val rot: Float,
    val open: Boolean = false,
    val label: Boolean = false,
)

/**
 * A slightly untidy pile, the way boxes end up in a real cabinet: the front box (the open one,
 * if any) a little crooked, a couple standing behind it out of line, the rest lying in a loose
 * stack and maybe one leaning against it. [seed] keeps each medication's pile the same every time.
 */
private fun arrange(boxes: StockBoxes, wide: Boolean, seed: Long): List<Placed> {
    if (boxes.total == 0) return emptyList()
    val rnd = Random(seed)
    fun jitter(max: Float) = (rnd.nextFloat() * 2 - 1) * max
    val out = mutableListOf<Placed>()
    val frontX = if (wide) 10f + jitter(4f) else 14f + jitter(5f)
    val front = Placed(frontX, 0f, 52f, 66f, jitter(3f), open = boxes.hasOpen, label = true)
    var extra = boxes.total - 1
    // Standing behind the front box: up and to the right, never quite in line.
    val behind = if (wide) rnd.nextInt(0, min(2, extra - 1).coerceAtLeast(0) + 1) else min(1, extra)
    for (i in behind downTo 1) {
        out += Placed(frontX + i * 9f + jitter(3f), i * 5f, 52f, 66f + jitter(4f), jitter(4f))
    }
    extra -= behind
    if (wide && extra > 0) {
        val lying = min(3, extra)
        val stackX = 76f + jitter(4f)
        val stack = (0 until lying).map { i -> Placed(stackX + jitter(6f), i * 21f, 64f, 21f, jitter(2.5f), label = true) }
        extra -= lying
        // One more leaning on the stack, top tilted towards it.
        if (extra > 0) out += Placed(stackX + 68f + jitter(2f), 0f, 30f, 58f, -9f - rnd.nextFloat() * 5f)
        out += stack
    }
    out += front
    return out
}

@Composable
private fun Pile(row: MedicationRow, slots: Int, dark: Boolean, onEdit: (Long) -> Unit) {
    val m = row.item.medication
    val boxes = StockBoxes.of(m)
    val measurer = rememberTextMeasurer()
    val color = boxColor(m.name, dark)
    val textColor = if (color.luminance() > 0.45f) Color(0xFF1C1B1F) else Color(0xFFF4EFF4)
    val empty = MaterialTheme.colorScheme.outline
    val description = "${m.name}: ${boxesText(boxes)}"
    val nameStyle = TextStyle(fontWeight = FontWeight.Medium, color = textColor, textAlign = TextAlign.Center)
    val emptyStyle = nameStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val placed = remember(boxes, slots, m.id) { arrange(boxes, wide = slots > 1, seed = m.id * 7919 + 17) }
    Canvas(
        Modifier
            .size(PILE_WIDTH * slots, PILE_HEIGHT)
            .clickable(role = Role.Button) { onEdit(m.id) }
            .semantics { contentDescription = description },
    ) {
        val bottom = size.height - 2.dp.toPx()
        if (placed.isEmpty()) {
            val w = 52.dp.toPx()
            val h = 66.dp.toPx()
            val left = (size.width - w) / 2
            drawEmptyBox(left, bottom, w, h, empty)
            val name = fitName(measurer, m.name, emptyStyle, (w - 6.dp.toPx()).toInt(), (h - 6.dp.toPx()).toInt(), 4, 12f)
            drawText(name, topLeft = Offset(left + (w - name.size.width) / 2, bottom - h + (h - name.size.height) / 2))
            return@Canvas
        }
        for (p in placed) {
            val w = p.w.dp.toPx()
            val h = p.h.dp.toPx()
            val left = p.x.dp.toPx()
            val b = bottom - p.lift.dp.toPx()
            // Tilt around the corner the box rests on, so it never sinks into the shelf.
            val pivot = if (p.rot >= 0) Offset(left + w, b) else Offset(left, b)
            rotate(p.rot, pivot) {
                drawBox(left, b, w, h, color, p.open)
                if (p.label) {
                    val pad = 3.dp.toPx()
                    val lines = if (h > w) 4 else 1
                    val name = fitName(measurer, m.name, nameStyle, (w - 2 * pad).toInt(), (h - 2 * pad).toInt(), lines, if (lines == 1) 9f else 12f)
                    drawText(name, topLeft = Offset(left + (w - name.size.width) / 2, b - h + (h - name.size.height) / 2))
                }
            }
        }
    }
}

/**
 * The largest size (from [largest] sp down to 7 sp) at which the name fits without breaking a
 * word; very long words are cut with an ellipsis at the smallest size.
 */
private fun fitName(measurer: TextMeasurer, name: String, style: TextStyle, maxW: Int, maxH: Int, maxLines: Int, largest: Float): TextLayoutResult {
    val constraints = Constraints(maxWidth = maxW.coerceAtLeast(1), maxHeight = maxH.coerceAtLeast(1))
    val words = name.trim().split(Regex("\\s+"))
    var size = largest
    while (size >= 7f) {
        val s = style.copy(fontSize = size.sp, lineHeight = (size + 2f).sp)
        val widest = words.maxOf { measurer.measure(it, s, softWrap = false, maxLines = 1).size.width }
        if (widest <= maxW) {
            val layout = measurer.measure(name, s, overflow = TextOverflow.Ellipsis, maxLines = maxLines, constraints = constraints)
            if (!layout.hasVisualOverflow) return layout
        }
        size -= 1f
    }
    val s = style.copy(fontSize = 7.sp, lineHeight = 9.sp)
    return measurer.measure(name, s, overflow = TextOverflow.Ellipsis, maxLines = maxLines, constraints = constraints)
}

/** The shelf board under a row of piles, with each pile's count and units written on its edge. */
@Composable
private fun Plank(shelf: List<MedicationRow>, perShelf: Int, free: Int, wood: Color, frame: Color, labelColor: Color) {
    Box(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val depth = 8.dp.toPx()
            val top = Path().apply {
                moveTo(0f, 0f); lineTo(size.width, 0f)
                lineTo(size.width - depth, -depth); lineTo(depth, -depth); close()
            }
            drawPath(top, wood.copy(alpha = 0.7f))
            drawRect(wood, Offset.Zero, size)
            drawLine(frame, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            drawLine(frame, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            shelf.forEach { row ->
                val stock = row.item.medication.stock
                val units = pluralStringResource(R.plurals.med_units, stock, stock)
                val total = StockBoxes.of(row.item.medication).total
                Text(
                    if (total > 1) stringResource(R.string.stock_shelf_label, total, units) else units,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(PILE_WIDTH * slotsFor(row, perShelf)),
                )
            }
            if (free > 0) Spacer(Modifier.width(PILE_WIDTH * free))
        }
    }
}

/**
 * Two cabinet doors that swing open (rotating around their hinges, in perspective) the first
 * time the screen is shown. They stop just past edge-on, outside the cabinet, so nothing is hidden.
 */
@Composable
private fun Doors(modifier: Modifier, wood: Color, frame: Color) {
    var opened by rememberSaveable { mutableStateOf(false) }
    val angle = remember { Animatable(if (opened) OPEN_ANGLE else 0f) }
    LaunchedEffect(Unit) {
        if (!opened) {
            angle.animateTo(OPEN_ANGLE, tween(durationMillis = 1100, delayMillis = 250, easing = FastOutSlowInEasing))
            opened = true
        }
    }
    val camera = 12f * LocalDensity.current.density
    val knob = MaterialTheme.colorScheme.outline
    Row(modifier) {
        for (left in listOf(true, false)) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(if (left) 0f else 1f, 0.5f)
                        rotationY = if (left) -angle.value else angle.value
                        cameraDistance = camera
                    }
                    .background(wood, RoundedCornerShape(4.dp))
                    .border(1.dp, frame, RoundedCornerShape(4.dp))
                    .padding(10.dp)
                    .border(1.dp, frame.copy(alpha = 0.5f), RoundedCornerShape(3.dp)),
            ) {
                Box(
                    Modifier
                        .align(if (left) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 6.dp)
                        .size(8.dp, 28.dp)
                        .background(knob, CircleShape),
                )
            }
        }
    }
}

private const val OPEN_ANGLE = 96f

/** Muted hues picked by name: they tell boxes apart and say nothing about the amount. */
private val HUES = floatArrayOf(28f, 42f, 200f, 218f, 250f, 275f, 300f, 325f, 185f, 12f)

private fun boxColor(name: String, dark: Boolean): Color {
    val hue = HUES[Math.floorMod(name.trim().lowercase().hashCode(), HUES.size)]
    return if (dark) Color.hsl(hue, 0.28f, 0.42f) else Color.hsl(hue, 0.42f, 0.80f)
}

private fun Color.shade(f: Float) = Color(red * f, green * f, blue * f, alpha)

private fun Color.tint(f: Float) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)

/**
 * One box in 2.5D: front face from [left] to left + [w], standing on [bottom], with its top and
 * right side drawn in perspective. An open box is lighter, shows its inside and has the lid up.
 */
private fun DrawScope.drawBox(left: Float, bottom: Float, w: Float, h: Float, color: Color, open: Boolean) {
    val depth = min(10.dp.toPx(), min(w, h) * 0.35f)
    val dx = depth * 0.75f
    val dy = depth * 0.6f
    val lid = min(10.dp.toPx(), h * 0.2f)
    val body = if (open) color.tint(0.35f) else color
    val edge = color.shade(0.55f)
    val line = Stroke(1.dp.toPx())
    val top = bottom - h
    val side = Path().apply {
        moveTo(left + w, bottom); lineTo(left + w + dx, bottom - dy); lineTo(left + w + dx, top - dy); lineTo(left + w, top); close()
    }
    drawPath(side, body.shade(0.78f))
    drawPath(side, edge, style = line)
    val topFace = Path().apply {
        moveTo(left, top); lineTo(left + w, top); lineTo(left + w + dx, top - dy); lineTo(left + dx, top - dy); close()
    }
    if (open) {
        drawPath(topFace, body.shade(0.45f))
        val lidPath = Path().apply {
            moveTo(left + dx, top - dy); lineTo(left + w + dx, top - dy)
            lineTo(left + w + dx * 0.6f, top - dy - lid); lineTo(left + dx * 0.6f, top - dy - lid); close()
        }
        drawPath(lidPath, body.tint(0.2f))
        drawPath(lidPath, edge, style = line)
    } else {
        drawPath(topFace, body.tint(0.3f))
    }
    drawPath(topFace, edge, style = line)
    drawRect(body, Offset(left, top), Size(w, h))
    drawRect(edge, Offset(left, top), Size(w, h), style = line)
}

/** A dashed outline where a medication's boxes would be: its stock is empty. */
private fun DrawScope.drawEmptyBox(left: Float, bottom: Float, w: Float, h: Float, color: Color) {
    val dx = 7.5.dp.toPx()
    val dy = 6.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
    val box = Path().apply {
        moveTo(left, bottom); lineTo(left, bottom - h); lineTo(left + dx, bottom - h - dy)
        lineTo(left + w + dx, bottom - h - dy); lineTo(left + w + dx, bottom - dy); lineTo(left + w, bottom); close()
        moveTo(left, bottom - h); lineTo(left + w, bottom - h); lineTo(left + w, bottom)
        moveTo(left + w, bottom - h); lineTo(left + w + dx, bottom - h - dy)
    }
    drawPath(box, color, style = Stroke(1.5.dp.toPx(), pathEffect = dash))
}
