package snd.komelia.ui.reader

import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val clockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal actual fun currentLocalClockHhMm(): String = LocalTime.now().format(clockFormatter)
