package com.colorhurry.web

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import com.colorhurry.ui.AppColors
import com.colorhurry.ui.GameScreen
import com.colorhurry.ui.Pill
import kotlinx.browser.document

/** The browser Caller with the shared Compose screen. */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val web = WebGame()
    ComposeViewport(document.body!!) {
        GameScreen(
            web.controller,
            subtitle = "Kotlin/Wasm + Compose. Local link (no server): choose the CPB in Chrome, then this tab watches its color ads as Caller.",
        ) {
            Spacer(Modifier.height(8.dp))
            Pill("Connect board", AppColors.Primary, web::connect)
        }
    }
}
