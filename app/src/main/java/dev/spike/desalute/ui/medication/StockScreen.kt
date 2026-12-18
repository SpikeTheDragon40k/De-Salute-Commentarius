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
                        drawPile(boxes, boxColor(m.name, dark), emptyColor = outline, plain = true)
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
                    rows.chunked(perShelf).forEach { shelf ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            shelf.forEach { row -> Pile(row, dark, onEdit) }
                            repeat(perShelf - shelf.size) { Spacer(Modifier.width(PILE_WIDTH)) }
                        }
                        Plank(shelf, perShelf, wood, frame, labelColor)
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

@Composable
private fun Pile(row: MedicationRow, dark: Boolean, onEdit: (Long) -> Unit) {
    val m = row.item.medication
    val boxes = StockBoxes.of(m)
    val measurer = rememberTextMeasurer()
    val color = boxColor(m.name, dark)
    val textColor = if (color.luminance() > 0.45f) Color(0xFF1C1B1F) else Color(0xFFF4EFF4)
    val empty = MaterialTheme.colorScheme.outline
    val description = "${m.name}: ${boxesText(boxes)}"
    val nameStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = textColor, textAlign = TextAlign.Center, lineHeight = 13.sp)
    val emptyStyle = nameStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val badgeBack = MaterialTheme.colorScheme.secondaryContainer
    val badgeStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
    Canvas(
        Modifier
            .size(PILE_WIDTH, PILE_HEIGHT)
            .clickable(role = Role.Button) { onEdit(m.id) }
            .semantics { contentDescription = description },
    ) {
        val front = drawPile(boxes, color, emptyColor = empty)
        // The name on the front box, wrapped and cut to fit.
        val pad = 4.dp.toPx()
        val layout = measurer.measure(
            m.name,
            style = if (boxes.total == 0) emptyStyle else nameStyle,
            overflow = TextOverflow.Ellipsis,
            maxLines = 4,
            constraints = Constraints(maxWidth = (front.width - 2 * pad).toInt().coerceAtLeast(1), maxHeight = (front.height - 2 * pad).toInt().coerceAtLeast(1)),
        )
        drawText(
            layout,
            topLeft = Offset(front.left + (front.width - layout.size.width) / 2, front.top + (front.height - layout.size.height) / 2),
        )
        // Piles show at most four boxes: the badge gives the real count.
        if (boxes.total > 1) {
            val badge = measurer.measure("×${boxes.total}", style = badgeStyle)
            val r = maxOf(badge.size.width, badge.size.height) / 2f + 3.dp.toPx()
            val c = Offset(front.left + r * 0.6f, front.top + front.height - r * 0.6f)
            drawCircle(badgeBack, r, c)
            drawText(badge, topLeft = Offset(c.x - badge.size.width / 2f, c.y - badge.size.height / 2f))
        }
    }
}

/** The shelf board under a row of piles, with each pile's units written on its edge. */
@Composable
private fun Plank(shelf: List<MedicationRow>, perShelf: Int, wood: Color, frame: Color, labelColor: Color) {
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
                Text(
                    pluralStringResource(R.plurals.med_units, stock, stock),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.width(PILE_WIDTH),
                )
            }
            repeat(perShelf - shelf.size) { Spacer(Modifier.width(PILE_WIDTH)) }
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

/** Front face of the frontmost box, for the label. */
private data class FrontFace(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * Draws up to four boxes standing one behind the other (2.5D: front, top and side faces), the
 * open one in front with its lid up. An empty stock is a dashed outline.
 */
private fun DrawScope.drawPile(
    boxes: StockBoxes,
    color: Color,
    emptyColor: Color,
    plain: Boolean = false,
): FrontFace {
    val scale = if (plain) size.width / PILE_WIDTH.toPx() * 1.25f else 1f
    val visible = min(boxes.total, 4)
    val step = 7.dp.toPx() * scale
    val depth = 10.dp.toPx() * scale
    val dx = depth * 0.75f
    val dy = depth * 0.6f
    val backShift = (visible - 1).coerceAtLeast(0) * step
    val w = min(size.width - dx - backShift - 2.dp.toPx(), 64.dp.toPx() * scale)
    val lid = if (boxes.hasOpen) 12.dp.toPx() * scale else 0f
    val h = min(size.height - dy - backShift - lid - 2.dp.toPx(), 80.dp.toPx() * scale)
    val baseLeft = (size.width - w - dx - backShift) / 2
    val bottom = size.height - 2.dp.toPx()
    if (visible == 0) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        val box = Path().apply {
            moveTo(baseLeft, bottom); lineTo(baseLeft, bottom - h); lineTo(baseLeft + dx, bottom - h - dy)
            lineTo(baseLeft + w + dx, bottom - h - dy); lineTo(baseLeft + w + dx, bottom - dy); lineTo(baseLeft + w, bottom); close()
            moveTo(baseLeft, bottom - h); lineTo(baseLeft + w, bottom - h); lineTo(baseLeft + w, bottom)
            moveTo(baseLeft + w, bottom - h); lineTo(baseLeft + w + dx, bottom - h - dy)
        }
        drawPath(box, emptyColor, style = Stroke(1.5.dp.toPx(), pathEffect = dash))
        return FrontFace(baseLeft, bottom - h, w, h)
    }
    val edge = color.shade(0.55f)
    var face = FrontFace(0f, 0f, 0f, 0f)
    // Back to front: each box further back sits up and to the right.
    for (i in visible - 1 downTo 0) {
        val left = baseLeft + i * step
        val b = bottom - i * step * 0.55f
        val front = i == 0
        val open = front && boxes.hasOpen
        val body = if (open) color.tint(0.35f) else color
        val sidePath = Path().apply {
            moveTo(left + w, b); lineTo(left + w + dx, b - dy); lineTo(left + w + dx, b - h - dy); lineTo(left + w, b - h); close()
        }
        drawPath(sidePath, body.shade(0.78f))
        drawPath(sidePath, edge, style = Stroke(1.dp.toPx()))
        val topPath = Path().apply {
            moveTo(left, b - h); lineTo(left + w, b - h); lineTo(left + w + dx, b - h - dy); lineTo(left + dx, b - h - dy); close()
        }
        if (open) {
            // Inside of the open box, then the lid standing up from the back edge.
            drawPath(topPath, body.shade(0.45f))
            val lidPath = Path().apply {
                moveTo(left + dx, b - h - dy); lineTo(left + w + dx, b - h - dy)
                lineTo(left + w + dx * 0.6f, b - h - dy - lid); lineTo(left + dx * 0.6f, b - h - dy - lid); close()
            }
            drawPath(lidPath, body.tint(0.2f))
            drawPath(lidPath, edge, style = Stroke(1.dp.toPx()))
        } else {
            drawPath(topPath, body.tint(0.3f))
        }
        drawPath(topPath, edge, style = Stroke(1.dp.toPx()))
        drawRect(body, Offset(left, b - h), Size(w, h))
        drawRect(edge, Offset(left, b - h), Size(w, h), style = Stroke(1.dp.toPx()))
        if (front) face = FrontFace(left, b - h, w, h)
    }
    return face
}
