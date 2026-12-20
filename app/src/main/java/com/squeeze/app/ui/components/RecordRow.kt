package com.squeeze.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** How a chip on a record reads: plain numbers, a blue label, or gold for a record. */
enum class ChipKind { PLAIN, BLUE, GOLD }

/** One chip on a record: a number or a label. */
data class RecordChip(val text: String, val kind: ChipKind = ChipKind.PLAIN)

/** The day of a record as a tile: the day number large, the month under it. */
@Composable
fun DateTile(epochDay: Long, modifier: Modifier = Modifier) {
    val date = LocalDate.ofEpochDay(epochDay)
    val month = remember(epochDay) {
        date.format(DateTimeFormatter.ofPattern("MMM", com.squeeze.app.i18n.Translator.formatLocale())).uppercase()
    }
    val dark = LocalIsDarkTheme.current
    Column(
        modifier
            .size(width = 48.dp, height = 52.dp)
            .clip(SqueezeShape.Tile)
            .background(if (dark) Color(0x1F36A0FF) else Color(0xFFEEF3FF)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Text("${date.dayOfMonth}", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Ink.text, lineHeight = 20.sp)
        androidx.compose.material3.Text(month, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Blue, letterSpacing = 1.sp)
    }
}

/** A small chip of a record's numbers, blue for a label, gold only for a record. */
@Composable
fun RecordChipView(chip: RecordChip) {
    val dark = LocalIsDarkTheme.current
    val (bg, ink) = when (chip.kind) {
        ChipKind.PLAIN -> (if (dark) Color(0x14FFFFFF) else Color(0xFFEEF2F8)) to Ink.sub
        ChipKind.BLUE -> (if (dark) Color(0x2636A0FF) else Color(0xFFE3EDFF)) to (if (dark) Color(0xFF8DB3FF) else Brand.Blue)
        ChipKind.GOLD -> Color.Transparent to Color(0xFF5A3B00)
    }
    Text(
        chip.text,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        color = ink,
        maxLines = 1,
        modifier = Modifier
            .clip(SqueezeShape.Pill)
            .then(
                if (chip.kind == ChipKind.GOLD) {
                    Modifier.background(Brush.horizontalGradient(listOf(Color(0xFFFFF0B8), Color(0xFFF5C55E))))
                } else {
                    Modifier.background(bg)
                },
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * One record in a list: the date tile, an optional steel icon, a title, chips for its numbers
 * and something at the end (a change, or the ⋯ menu). With [onDelete] it can be swiped left to
 * delete, and the ⋯ menu offers Delete too.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordRow(
    epochDay: Long,
    title: String,
    chips: List<RecordChip>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.Card)
                .background(MaterialTheme.colorScheme.surface)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DateTile(epochDay)
            if (icon != null) {
                Spacer(Modifier.width(10.dp))
                PremiumIcon(icon, size = 40.dp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (chips.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) { chips.forEach { RecordChipView(it) } }
                }
            }
            trailing?.invoke()
            if (onDelete != null) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    androidx.compose.material3.Text(
                        "⋯",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = Ink.sub,
                        modifier = Modifier
                            .clip(SqueezeShape.Pill)
                            .clickable(onClickLabel = tr("More")) { menu = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
    if (onDelete == null) {
        Box(modifier) { content() }
        return
    }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == SwipeToDismissBoxValue.EndToStart) onDelete()
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().clip(SqueezeShape.Card).background(Color(0xFFDC2626)).padding(end = 22.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { Text("Delete", color = Color.White, fontWeight = FontWeight.ExtraBold) }
        },
    ) { content() }
}

/** A group heading in a record list: TODAY, THIS WEEK, DECEMBER. */
@Composable
fun RecordGroup(label: String, modifier: Modifier = Modifier) {
    Text(
        label.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.3.sp,
        color = Ink.sub,
        modifier = modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp),
    )
}

/** A row of summary tiles over a record list: big number, small label. */
@Composable
fun SummaryTiles(tiles: List<Pair<String, String>>, modifier: Modifier = Modifier, highlight: Int = -1, highlightColor: Color = Brand.Success) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEachIndexed { i, (value, label) ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(SqueezeShape.Tile)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                androidx.compose.material3.Text(
                    value,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (i == highlight) highlightColor else Ink.text,
                    maxLines = 1,
                )
                Text(label.uppercase(), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Ink.sub, maxLines = 1)
            }
        }
    }
}

/** The last seven days as bars, today on the right, for how often a list's records happen. */
@Composable
fun WeekBars(values: List<Float>, labels: List<String>, modifier: Modifier = Modifier) {
    val max = values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    val dark = LocalIsDarkTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Tile)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            values.forEach { v ->
                val on = v > 0f
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight((v / max).coerceIn(0.12f, 1f))
                        .clip(SqueezeShape.Small)
                        .background(
                            if (on) {
                                Brush.verticalGradient(listOf(Brand.BlueLight, Brand.Blue))
                            } else {
                                Brush.verticalGradient(listOf(if (dark) Color(0x2236A0FF) else Color(0xFFD6E2FA), if (dark) Color(0x2236A0FF) else Color(0xFFD6E2FA)))
                            },
                        ),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.forEach {
                androidx.compose.material3.Text(it, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink.sub, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}
