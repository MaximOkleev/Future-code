package ru.futurecode.app

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import java.time.Clock
import javax.imageio.ImageIO
import org.koin.dsl.koinApplication
import ru.futurecode.core.di.coreModule
import ru.futurecode.core.navigation.Navigator

fun main() {
    val dependencies = koinApplication { modules(coreModule) }
    val navigator = dependencies.koin.get<Navigator>()
    try {
        application {
            val windowIcon = remember {
                Navigator::class.java.getResourceAsStream("/futurecode.png")?.use { ImageIO.read(it) }
            }
            Window(
                title = "Цель. Код будущего",
                state = rememberWindowState(
                    width = 1040.dp,
                    height = 680.dp,
                    position = WindowPosition.Aligned(Alignment.Center),
                ),
                onCloseRequest = ::exitApplication,
            ) {
                SideEffect {
                    window.minimumSize = Dimension(1024, 600)
                    if (windowIcon != null) window.iconImage = windowIcon
                }
                AppRoot(navigator, dependencies.koin.get<Clock>())
            }
        }
    } finally {
        dependencies.close()
    }
}
