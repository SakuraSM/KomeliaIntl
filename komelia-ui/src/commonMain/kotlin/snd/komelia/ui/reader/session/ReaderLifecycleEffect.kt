package snd.komelia.ui.reader.session

import androidx.compose.runtime.Composable

@Composable
internal expect fun ObserveAppForeground(onForegroundChanged: (Boolean) -> Unit)
