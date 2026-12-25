package com.squeeze.app.ui.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.Haptics
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.games.Count
import com.squeeze.core.games.FoodTable
import com.squeeze.core.games.GameFood

/** A plate of up to three foods that makes the protein inside the calories, from memory. */
@Composable
internal fun FoodGame(table: GameTable, onExit: () -> Unit) {
    val view = LocalView.current
    var level by remember { mutableIntStateOf(1) }
    var left by remember { mutableIntStateOf(3) }
    var right by remember { mutableIntStateOf(0) }
    var row by remember { mutableIntStateOf(0) }
    var round by remember { mutableStateOf(FoodTable.deal(1)) }
    var served by remember { mutableStateOf(false) }
    val picked = remember { mutableStateListOf<GameFood>() }

    fun status() {
        table.status = "${lives(left)} · ${held(right)}"
    }

    fun open() {
        val protein = held(round.protein)
        val kcal = held(round.kcal)
        table.ask = "$protein g of protein, under $kcal kcal"
        table.askMore = if (round.meatless) "No meat or fish. Pick up to 3" else "Pick up to 3"
        if (row > 1) table.say("${held(row)} right plates in a row", true)
        else table.say(if (level == 1) "The numbers are hidden. Trust your eye, then serve the plate." else "")
        status()
    }
    LaunchedEffect(round) { open() }

    GameFrame(
        table, onExit,
        controls = {
            if (!served) {
                GameButton("Serve the plate") {
                    if (picked.isEmpty()) return@GameButton table.say("Pick a food first", false)
                    val good = round.solvedBy(picked)
                    served = true
                    if (good) {
                        right++
                        row++
                        table.count(Count.BEST, right)
                    } else {
                        left--
                        row = 0
                    }
                    Haptics.confirm(view)
                    status()
                    val protein = picked.sumOf { it.protein }
                    val total = "${held(protein)} g of protein and ${held(picked.sumOf { it.kcal })} kcal."
                    table.say(if (good) "$total A champion's plate" else if (protein < round.protein) "$total Short on protein" else "$total Too many calories", good)
                }
            } else {
                GameButton(if (left > 0) "Next plate" else "See your score") {
                    if (left > 0) {
                        level++
                        picked.clear()
                        served = false
                        round = FoodTable.deal(level)
                    } else {
                        table.over(GameOver(right, "right plates", "Start with a light source of protein, like chicken, tuna or yogurt, and build the rest around it."))
                    }
                }
            }
        },
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            round.foods.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { food ->
                        Food(food, food in picked, served, Modifier.weight(1f)) { on ->
                            if (!on) picked.remove(food) else if (picked.size < FoodTable.MOST) picked.add(food) else return@Food
                            Haptics.tick(view)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Food(food: GameFood, on: Boolean, served: Boolean, modifier: Modifier, onPick: (Boolean) -> Unit) {
    val ink = if (on) Color(0xFF081C45) else Color.White
    Column(
        modifier.heightIn(min = 92.dp).clip(SqueezeShape.Card)
            .background(if (on) Color.White else Color(0x24FFFFFF))
            .border(2.dp, if (on) Color(0xFF6CB8FF) else Color.Transparent, SqueezeShape.Card)
            .toggleable(on, enabled = !served, role = Role.Checkbox, onValueChange = onPick)
            .fillMaxWidth().padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(food.name, color = ink, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(
            if (served) "${held(food.protein)} g · ${held(food.kcal)} kcal" else food.portion,
            color = if (on) Color(0xFF3B4A6B) else GamePale, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
    }
}
