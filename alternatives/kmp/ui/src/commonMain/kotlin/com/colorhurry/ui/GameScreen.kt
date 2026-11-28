package com.colorhurry.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.colorhurry.runtime.GameController

/**
 * The game screen of every Compose shell. It reads only the view model and
 * the radio status, and sends taps and keys to the controller.
 *
 * Keys (desktop, browser, iPad keyboard): A or ← is Skip, B, D, → or Return is
 * Apply, Escape is Mode, as in the macOS app and the Rust simulator.
 */
@Composable
fun GameScreen(
    game: GameController,
    subtitle: String = "Same entry as the board: Skip cycles role/channel, Apply starts. Match a CPB over BLE (protocol v4).",
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val view by game.view.collectAsState()
    val status by game.bleStatus.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        game.boot()
        runCatching { focus.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(AppColors.BgGlow, AppColors.Bg), Offset(0.2f, 0f), 1600f))
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.A, Key.DirectionLeft -> game.skip()
                    Key.B, Key.D, Key.DirectionRight, Key.Enter -> game.activate()
                    Key.Escape -> game.reset()
                    else -> return@onKeyEvent false
                }
                true
            }
            .safeDrawingPadding(),
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label("Color Hurry", AppColors.Text, 22.sp, FontWeight.SemiBold, Modifier.weight(1f))
                Pill("Mode", AppColors.Secondary, game::reset)
            }
            Spacer(Modifier.height(4.dp))
            Label(subtitle, AppColors.Muted, 13.sp)
            Spacer(Modifier.height(8.dp))
            Label(status, AppColors.Muted, 12.sp)
            extra()
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AppColors.Panel)
                    .border(1.dp, AppColors.Border, RoundedCornerShape(20.dp))
                    .padding(14.dp),
            ) {
                Label(game.title(view), AppColors.Text, 17.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Label(game.modeHint(view), AppColors.Muted, 13.sp)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // No fillMaxSize: aspectRatio then picks the largest square that fits, also in a wide window.
                    LedRing(view.leds)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionButton("Button A (skip)", AppColors.Secondary, game::skip, Modifier.weight(1f))
                    ActionButton("Button B (apply)", AppColors.Primary, game::activate, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun Label(
    text: String,
    color: Color,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
) {
    BasicText(text, modifier, style = TextStyle(color = color, fontSize = size, fontWeight = weight))
}

@Composable
fun Pill(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, Color.White, 13.sp, FontWeight.SemiBold)
    }
}

@Composable
private fun ActionButton(label: String, color: Color, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(label, Color.White, 14.sp, FontWeight.SemiBold)
    }
}
