package snd.komelia.ui.reader

import kotlin.js.ExperimentalWasmJsInterop

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsCurrentClockHhMm(): String =
    js("(() => { const d = new Date(); return String(d.getHours()).padStart(2, '0') + ':' + String(d.getMinutes()).padStart(2, '0'); })()")

internal actual fun currentLocalClockHhMm(): String = jsCurrentClockHhMm()
