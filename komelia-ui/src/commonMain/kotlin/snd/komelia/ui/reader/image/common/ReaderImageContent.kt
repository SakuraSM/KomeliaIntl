package snd.komelia.ui.reader.image.common

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.error_retry
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_downloading
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_processing
import org.jetbrains.compose.resources.stringResource
import snd.komelia.image.ReaderImage
import snd.komelia.image.ReaderImageResult
import snd.komelia.ui.common.archiveErrorMessage
import snd.komelia.offline.mediacontainer.ArchivePreparation
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.local_archive_preparing

@Composable
fun ReaderImageContent(
    imageResult: ReaderImageResult?,
    onRetry: (() -> Unit)? = null,
) {
    when (imageResult) {
        is ReaderImageResult.Success -> ImageContent(imageResult.image, onRetry)
        is ReaderImageResult.Error -> PageLoadError(imageResult.throwable, onRetry)

        null -> Box(
            modifier = Modifier.fillMaxHeight().aspectRatio(0.7f).background(Color.White),
            contentAlignment = Alignment.Center,
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.Black)
                    val preparing = ArchivePreparation.activeCount.collectAsState().value > 0
                    Text(stringResource(if (preparing) Res.string.local_archive_preparing else Res.string.reader_downloading), color = Color.Black)
                }
            }
        )
    }
}

@Composable
private fun PageLoadError(
    error: Throwable,
    onRetry: (() -> Unit)?,
) {
    Column(
        modifier = Modifier.widthIn(max = 360.dp).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(archiveErrorMessage(error), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Button(onClick = onRetry) {
                Text(stringResource(Res.string.error_retry))
            }
        }
    }
}

@Composable
private fun ImageContent(image: ReaderImage, onRetry: (() -> Unit)?) {
    // reimplement collectAsState and call remember with image key,
    // this avoids unnecessary recomposition and flickering caused by attempt to render old value on image change
    // without remember key, old painter value is remembered until new value is collected from flow

    // could've been avoided by extracting flow collection to the top ancestor
    // and just accepting painter as function param here
    val painterState = remember(image) { mutableStateOf(image.painter.value) }
    LaunchedEffect(image) { image.painter.collect { painterState.value = it } }
    val errorState = remember(image) { mutableStateOf(image.error.value) }
    LaunchedEffect(image) { image.error.collect { errorState.value = it } }

    val error = errorState.value
    val painter = painterState.value
    if (error != null) {
        PageLoadError(error, onRetry)
    } else if (painter == null) {
        val density = LocalDensity.current
        val imageDisplaySize = image.displaySize.collectAsState().value
        val sizeModifier = remember(imageDisplaySize) {
            if (imageDisplaySize != null) {
                Modifier.size(with(density) {
                    DpSize(
                        imageDisplaySize.width.toDp(),
                        imageDisplaySize.height.toDp()
                    )
                })
            } else {
                Modifier.fillMaxHeight().aspectRatio(0.7f)
            }
        }
        Column(
            modifier = Modifier.animateContentSize().background(Color.White).then(sizeModifier),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(color = Color.Black)
            Text(stringResource(Res.string.reader_processing), color = Color.Black)
        }

    } else {
        Image(
            painter = painter,
            contentDescription = null,
        )
    }
}
