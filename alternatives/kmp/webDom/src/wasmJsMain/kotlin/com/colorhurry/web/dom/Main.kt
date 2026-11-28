package com.colorhurry.web.dom

import com.colorhurry.core.NUM_LEDS
import com.colorhurry.web.WebGame
import kotlinx.browser.document
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.w3c.dom.Element
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement

private fun element(tag: String, className: String? = null, text: String? = null): HTMLElement =
    (document.createElement(tag) as HTMLElement).apply {
        className?.let { this.className = it }
        text?.let { textContent = it }
    }

private fun Element.button(text: String, secondary: Boolean, onClick: () -> Unit): HTMLButtonElement =
    (element("button", if (secondary) "secondary" else null, text) as HTMLButtonElement).also {
        it.onclick = { onClick() }
        appendChild(it)
    }

/**
 * The DOM of `crates/web/src/lib.rs`, built in Kotlin: header, BLE bar, a board
 * with ten LEDs and the buttons A, B and Mode. It draws the view model and
 * forwards clicks; the game runs in the shared controller.
 */
fun main() {
    val web = WebGame()
    val game = web.controller
    val body = document.body!!

    body.appendChild(element("header").apply {
        innerHTML = "<h1>Color Hurry</h1><p>Kotlin/Wasm, DOM only. Choose the CPB in Chrome, then this tab watches its color ads as Caller.</p>"
    })
    val bar = element("div", "ble-bar")
    bar.button("Connect board", secondary = false, onClick = web::connect)
    val status = element("div", "ble-status")
    bar.appendChild(status)
    body.appendChild(bar)

    val stage = element("div", "stage")
    val board = element("div", "board")
    val title = element("h2")
    val meta = element("div", "meta")
    val face = element("div", "board-face")
    val ring = element("div", "ring")
    val leds = List(NUM_LEDS) { i ->
        element("div", "led").also {
            it.style.setProperty("transform", "rotate(${-90 + i * 36}deg) translateY(var(--led-radius))")
            ring.appendChild(it)
        }
    }
    face.appendChild(ring)
    val actions = element("div", "actions")
    actions.button("Button A (skip)", secondary = true, onClick = game::skip)
    actions.button("Button B (apply)", secondary = false, onClick = game::activate)
    actions.button("Mode", secondary = true, onClick = game::reset)
    listOf(title, meta, face, actions).forEach(board::appendChild)
    stage.appendChild(board)
    body.appendChild(stage)

    val scope = MainScope()
    scope.launch {
        game.view.collect { view ->
            title.textContent = game.title(view)
            meta.textContent = game.modeHint(view)
            view.leds.forEachIndexed { i, c -> leds[i].style.background = "rgb(${c.r},${c.g},${c.b})" }
        }
    }
    scope.launch { game.bleStatus.collect { status.textContent = it } }
    game.boot()
}
