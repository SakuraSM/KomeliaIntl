package snd.komelia.ui.settings

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.transitions.CrossfadeTransition
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.navigation_close_settings
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_mobile_title
import org.jetbrains.compose.resources.stringResource
import snd.komelia.ui.LocalMacOS
import snd.komelia.ui.LocalKomeliaMotion
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.appRootNavigator
import snd.komelia.ui.common.components.KomeliaChromeContent
import snd.komelia.ui.common.components.GlassBackdropScope
import snd.komelia.ui.common.components.KomeliaWordmark
import snd.komelia.ui.common.components.glassBackdrop
import snd.komelia.ui.common.components.komeliaChrome
import snd.komelia.ui.platform.BackPressHandler
import snd.komelia.ui.platform.PlatformTitleBar
import snd.komelia.ui.platform.cursorForHand
import snd.komelia.ui.settings.appearance.AppSettingsScreen
import snd.komelia.ui.settings.navigation.SettingsNavigationMenu

val settingsDesktopNavMenuWidth = 264.dp
val settingsDesktopContentWidth = 840.dp
val settingsDesktopTopPadding = 32.dp

class SettingsScreen(
    val topLevel: Boolean = false,
) : Screen {
    @Composable
    override fun Content() {
        val currentNavigator = LocalNavigator.currentOrThrow
        val viewModelFactory = LocalViewModelFactory.current
        val vm = rememberScreenModel {
            viewModelFactory.getSettingsNavigationViewModel(currentNavigator.appRootNavigator())
        }

        LaunchedEffect(Unit) { vm.initialize() }
        val settingsFocus = remember { FocusRequester() }
        LaunchedEffect(topLevel) {
            if (!topLevel) settingsFocus.requestFocus()
        }

        Navigator(
            screen = AppSettingsScreen(),
            onBackPressed = null
        ) { navigator ->
            val motion = LocalKomeliaMotion.current
            GlassBackdropScope {
                val settingsKeys = if (topLevel) Modifier else Modifier
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape &&
                            currentNavigator.lastItem === this@SettingsScreen && currentNavigator.canPop
                        ) currentNavigator.pop() else false
                    }
                    .focusRequester(settingsFocus)
                    .focusable()
                Column(settingsKeys) {
                    if (!topLevel) PlatformTitleBar()
                    SettingsScreenLayout(
                        navMenu = {
                            KomeliaChromeContent {
                                val mac = LocalMacOS.current
                                Row(
                                    if (mac) Modifier.padding(top = 28.dp, start = 24.dp, end = 24.dp) else Modifier
                                        .padding(12.dp)
                                        .komeliaChrome(RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surface)
                                        .padding(top = settingsDesktopTopPadding, start = 16.dp, end = 16.dp)
                                ) {
                                    if (!mac) Spacer(Modifier.weight(1f))
                                    SettingsNavigationMenu(
                                        header = {
                                            if (mac) Text(stringResource(Res.string.settings_mobile_title),
                                                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
                                            else KomeliaWordmark(Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
                                        },
                                        currentScreen = navigator.lastItem,
                                        onNavigation = { navigator.replaceAll(it) },
                                        hasMediaErrors = vm.hasMediaErrors,
                                        komfEnabled = vm.komfEnabledFlow.collectAsState().value,
                                        updatesEnabled = vm.updatesEnabled,
                                        newVersionIsAvailable = vm.newVersionIsAvailable,
                                        onLogout = vm::logout,
                                        contentColor = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.width(if (mac) 280.dp else settingsDesktopNavMenuWidth),
                                        user = vm.user.collectAsState().value
                                    )
                                }
                            }
                        },
                        dismissButton = {
                            if (!topLevel) {
                                OutlinedIconButton(
                                    onClick = { currentNavigator.pop() },
                                    modifier = Modifier.cursorForHand().padding(top = settingsDesktopTopPadding),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    content = {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(Res.string.navigation_close_settings),
                                        )
                                    },
                                )
                            }
                        },
                        content = { Box(Modifier.fillMaxSize().glassBackdrop()) { CrossfadeTransition(navigator, animationSpec = tween(motion.duration(motion.contentDurationMillis))) } },
                    )
                }
            }
        }
        if (!topLevel) BackPressHandler { currentNavigator.pop() }

    }

}
