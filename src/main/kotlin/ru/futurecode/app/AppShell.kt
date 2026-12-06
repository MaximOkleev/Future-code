package ru.futurecode.app

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ru.futurecode.core.navigation.Navigator
import ru.futurecode.core.navigation.Screen
import ru.futurecode.presentation.theme.FutureCodeTheme
import ru.futurecode.presentation.theme.ThemeMode

@Composable
fun AppShell(
    navigator: Navigator,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    content: @Composable (Screen) -> Unit = {
        Text(
            text = "Раздел в разработке",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    },
) {
    val screen by navigator.screen.collectAsState()
    FutureCodeTheme(themeMode) {
        val colors = MaterialTheme.colorScheme
        Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
            Row {
                Surface(
                    modifier = Modifier.width(208.dp).fillMaxHeight(),
                    color = colors.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Цель. Код будущего",
                            modifier = Modifier.padding(start = 12.dp, bottom = 16.dp),
                            color = colors.primary,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Screen.entries.forEach { destination ->
                            NavigationDrawerItem(
                                label = { Text(destination.title) },
                                selected = screen == destination,
                                onClick = { navigator.open(destination) },
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = screen.title,
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        HorizontalDivider(Modifier.fillMaxWidth(), color = colors.outlineVariant)
                        Box(Modifier.weight(1f).fillMaxWidth()) { content(screen) }
                    }
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    )
                }
            }
        }
    }
}
