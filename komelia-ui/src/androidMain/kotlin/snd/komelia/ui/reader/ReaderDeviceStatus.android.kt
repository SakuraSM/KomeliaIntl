package snd.komelia.ui.reader

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal actual fun currentLocalClockHhMm(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
