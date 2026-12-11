package ru.futurecode.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import ru.futurecode.presentation.components.LocalModalGate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.futurecode.core.navigation.Navigator
import ru.futurecode.core.navigation.Screen
import ru.futurecode.presentation.components.UtilityGlyph
import ru.futurecode.presentation.components.UtilityGlyphIcon
import ru.futurecode.presentation.theme.FutureCodeTheme
import ru.futurecode.presentation.theme.ThemeMode

@Composable
@Suppress("FunctionName")
fun AppShell(
    navigator: Navigator,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    pendingNotifications: Int = 0,
    onNotifications: (() -> Unit)? = null,
    content: @Composable (Screen) -> Unit = {
        Text(
            text = "Раздел в разработке",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    },
) {
    val screen by navigator.screen.collectAsState()
    val modalGate = LocalModalGate.current
    var manuallyCollapsed by remember { mutableStateOf(false) }
    FutureCodeTheme(themeMode) {
        val colors = MaterialTheme.colorScheme
        Surface(modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed || event.isAltPressed || event.isShiftPressed || modalGate?.blocked == true) false
            else {
                val target = when (event.key) {
                    Key.One -> Screen.DASHBOARD
                    Key.Two -> Screen.GOALS
                    Key.Three -> Screen.STATISTICS
                    Key.Four -> Screen.CALENDAR
                    Key.Five -> Screen.HISTORY
                    Key.Six -> Screen.SETTINGS
                    else -> null
                }
                if (target != null) { navigator.open(target); true } else false
            }
        }, color = colors.background) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val compact = maxWidth < 860.dp
                val collapsed = compact || manuallyCollapsed
                Row(Modifier.fillMaxSize()) {
                    Sidebar(
                        screen = screen,
                        collapsed = collapsed,
                        canToggle = !compact,
                        onToggle = { manuallyCollapsed = !manuallyCollapsed },
                        onNavigate = navigator::open,
                    )
                    Box(
                        Modifier.fillMaxHeight().width(1.dp)
                            .background(colors.outlineVariant.copy(alpha = 0.55f)),
                    )
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        Column(
                            Modifier.fillMaxSize().padding(
                                horizontal = if (compact) 16.dp else 24.dp,
                                vertical = 18.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = screen.title,
                                    modifier = Modifier.weight(1f).semantics { heading() },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onBackground,
                                )
                                if (onNotifications != null) {
                                    TextButton(onClick = onNotifications, modifier = Modifier.semantics {
                                        contentDescription = "Центр уведомлений. Ожидают: $pendingNotifications"
                                    }) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            UtilityGlyphIcon(UtilityGlyph.BELL, colors.primary)
                                            if (!compact) Text("Уведомления")
                                            if (pendingNotifications > 0) {
                                                Surface(color = colors.primaryContainer, shape = CircleShape) {
                                                    Text(if (pendingNotifications > 99) "99+" else pendingNotifications.toString(), Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.7f))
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
}

@Composable
@Suppress("FunctionName")
private fun Sidebar(
    screen: Screen,
    collapsed: Boolean,
    canToggle: Boolean,
    onToggle: () -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.width(if (collapsed) 64.dp else 212.dp).fillMaxHeight(),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (collapsed) 0.dp else 4.dp),
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(36.dp)
                        .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.primaryContainer.copy(red = (colors.primaryContainer.red + 0.10f).coerceAtMost(1f), blue = (colors.primaryContainer.blue + 0.10f).coerceAtMost(1f)))), RoundedCornerShape(11.dp))
                        .semantics { contentDescription = "Цель. Код будущего" },
                    contentAlignment = Alignment.Center,
                ) {
                    NavIcon(NavGlyph.BRAND, colors.onPrimaryContainer, Modifier.size(24.dp))
                }
                if (!collapsed) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "FutureCode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            "Цель. Код будущего",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!collapsed) {
                    Text(
                        "РАЗДЕЛЫ",
                        modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Screen.entries.forEach { destination ->
                    SidebarItem(
                        destination = destination,
                        selected = screen == destination,
                        collapsed = collapsed,
                        onClick = { onNavigate(destination) },
                    )
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.65f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (collapsed) 0.dp else 8.dp)
                    .semantics { if (collapsed) contentDescription = "Локальный режим" },
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).background(colors.tertiary, CircleShape))
                if (!collapsed) {
                    Text("Локальный режим", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            if (canToggle) {
                val actionLabel = if (collapsed) "Развернуть меню" else "Свернуть меню"
                if (collapsed) {
                    IconButton(
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                            .semantics { contentDescription = actionLabel },
                        onClick = onToggle,
                    ) {
                        NavIcon(NavGlyph.EXPAND, colors.onSurfaceVariant)
                    }
                } else {
                    TextButton(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
                        NavIcon(NavGlyph.COLLAPSE, colors.onSurfaceVariant, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(actionLabel, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun SidebarItem(destination: Screen, selected: Boolean, collapsed: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Box(
        modifier = Modifier.fillMaxWidth().height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .semantics { if (collapsed) contentDescription = destination.title },
    ) {
        if (selected) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 2.dp)
                    .width(3.dp).height(20.dp)
                    .background(colors.primary, RoundedCornerShape(2.dp)),
            )
        }
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = if (collapsed) 0.dp else 12.dp),
            horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavIcon(destination.glyph(), tint)
            if (!collapsed) {
                Text(
                    destination.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private enum class NavGlyph { BRAND, DASHBOARD, GOALS, STATISTICS, CALENDAR, HISTORY, SETTINGS, COLLAPSE, EXPAND }

private fun Screen.glyph(): NavGlyph = when (this) {
    Screen.DASHBOARD -> NavGlyph.DASHBOARD
    Screen.GOALS -> NavGlyph.GOALS
    Screen.STATISTICS -> NavGlyph.STATISTICS
    Screen.CALENDAR -> NavGlyph.CALENDAR
    Screen.HISTORY -> NavGlyph.HISTORY
    Screen.SETTINGS -> NavGlyph.SETTINGS
}

@Composable
@Suppress("FunctionName")
private fun NavIcon(glyph: NavGlyph, color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val u = minOf(size.width, size.height) / 24f
        val origin = Offset((size.width - 24f * u) / 2f, (size.height - 24f * u) / 2f)
        val stroke = 1.65f * u
        fun point(x: Float, y: Float) = origin + Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, point(x1, y1), point(x2, y2), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        fun circle(x: Float, y: Float, radius: Float) {
            drawCircle(color, radius * u, point(x, y), style = Stroke(stroke))
        }
        fun rectangle(x: Float, y: Float, w: Float, h: Float, radius: Float = 2f) {
            drawRoundRect(color, point(x, y), Size(w * u, h * u), CornerRadius(radius * u), style = Stroke(stroke))
        }
        when (glyph) {
            NavGlyph.BRAND -> {
                line(7f, 7f, 2f, 12f)
                line(2f, 12f, 7f, 17f)
                line(17f, 7f, 22f, 12f)
                line(22f, 12f, 17f, 17f)
                line(14f, 4f, 10f, 20f)
            }
            NavGlyph.DASHBOARD -> {
                rectangle(3f, 3f, 7f, 7f)
                rectangle(14f, 3f, 7f, 7f)
                rectangle(3f, 14f, 7f, 7f)
                rectangle(14f, 14f, 7f, 7f)
            }
            NavGlyph.GOALS -> {
                circle(12f, 12f, 9f)
                circle(12f, 12f, 5f)
                circle(12f, 12f, 1f)
            }
            NavGlyph.STATISTICS -> {
                line(3f, 3f, 3f, 21f)
                line(3f, 21f, 21f, 21f)
                line(8f, 17f, 8f, 11f)
                line(13f, 17f, 13f, 6f)
                line(18f, 17f, 18f, 9f)
            }
            NavGlyph.CALENDAR -> {
                rectangle(3f, 5f, 18f, 16f)
                line(3f, 10f, 21f, 10f)
                line(7f, 3f, 7f, 7f)
                line(17f, 3f, 17f, 7f)
                line(7f, 15f, 10f, 15f)
                line(14f, 15f, 17f, 15f)
            }
            NavGlyph.HISTORY -> {
                circle(12f, 12f, 9f)
                line(12f, 6f, 12f, 12f)
                line(12f, 12f, 16f, 15f)
            }
            NavGlyph.SETTINGS -> {
                line(3f, 5f, 7f, 5f)
                line(11f, 5f, 21f, 5f)
                circle(9f, 5f, 2f)
                line(3f, 12f, 14f, 12f)
                line(18f, 12f, 21f, 12f)
                circle(16f, 12f, 2f)
                line(3f, 19f, 7f, 19f)
                line(11f, 19f, 21f, 19f)
                circle(9f, 19f, 2f)
            }
            NavGlyph.COLLAPSE -> {
                line(16f, 5f, 9f, 12f)
                line(9f, 12f, 16f, 19f)
            }
            NavGlyph.EXPAND -> {
                line(9f, 5f, 16f, 12f)
                line(16f, 12f, 9f, 19f)
            }
        }
    }
}
