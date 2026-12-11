package ru.futurecode.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.awt.Desktop
import java.awt.Toolkit
import java.io.File
import java.awt.datatransfer.StringSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ru.futurecode.data.SqliteStore
import ru.futurecode.notifications.ReminderUseCases
import ru.futurecode.presentation.components.SelectField
import ru.futurecode.presentation.components.UtilityGlyph
import ru.futurecode.presentation.components.UtilityGlyphTile
import ru.futurecode.presentation.theme.ThemeMode

@Composable
@Suppress("FunctionName")
internal fun HybridSettingsScreen(
    store: SqliteStore,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    onReminderChanged: () -> Unit,
    onExport: () -> Unit,
    onBackup: () -> Unit,
    savingFile: Boolean,
    message: (String) -> Unit,
    restorePending: Boolean = false,
    onRestore: () -> Unit = {},
    onCancelRestore: () -> Unit = {},
) {
    var minutes by remember(store) { mutableStateOf(60L) }
    var savingInterval by remember(store) { mutableStateOf(false) }
    var intervalLoaded by remember(store) { mutableStateOf(false) }
    val choices = listOf(5L, 30L, 60L, 1440L, 10080L)
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val directory = applicationDataPath().parent.toString()
    LaunchedEffect(store) {
        try {
            minutes = store.setting(ReminderUseCases.REMINDER_MINUTES)?.toLongOrNull()
                ?.takeIf { it in 1..10080 } ?: 60L
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message("Не удалось прочитать интервал. Используется напоминание за час.")
        } finally {
            intervalLoaded = true
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Персонализация", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("Оформление, напоминания и управление локальными данными", color = colors.onSurfaceVariant)
        SettingsCard("Тема оформления", "Выберите комфортный внешний вид приложения.", UtilityGlyph.THEME, colors.primary) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeMode.entries.forEach { option ->
                    if (theme == option) {
                        Button(onClick = {}) { Text(option.label) }
                    } else {
                        OutlinedButton(onClick = { onTheme(option) }) { Text(option.label) }
                    }
                }
            }
        }
        SettingsCard("Напоминания", "Выберите, за какое время до дедлайна появится уведомление.", UtilityGlyph.BELL, colors.primary) {
            SelectField(
                label = "Напоминать заранее",
                options = (choices + minutes).distinct().sorted(),
                selected = minutes,
                onSelect = { value ->
                    if (!savingInterval && intervalLoaded && value != minutes) {
                        savingInterval = true
                        scope.launch {
                            try {
                                store.setSetting(ReminderUseCases.REMINDER_MINUTES, value.toString())
                                minutes = value
                                onReminderChanged()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                message("Не удалось сохранить интервал напоминаний.")
                            } finally {
                                savingInterval = false
                            }
                        }
                    }
                },
                optionLabel = ::intervalLabel,
                modifier = Modifier.fillMaxWidth(),
                enabled = intervalLoaded && !savingInterval,
            )
            Text("Сроки проверяются при запуске и каждые 30 секунд, пока приложение открыто.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Text("Данные и безопасность", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 740.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ExportSettings(onExport, savingFile, Modifier.weight(1f))
                    BackupSettings(onBackup, savingFile, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ExportSettings(onExport, savingFile, Modifier.fillMaxWidth())
                    BackupSettings(onBackup, savingFile, Modifier.fillMaxWidth())
                }
            }
        }
        SettingsCard("Восстановление данных", "Выберите резервную копию. Замена произойдёт при следующем запуске; перед ней сохранится предыдущая база.", UtilityGlyph.BACKUP, colors.secondary) {
            if (restorePending) {
                Text("Восстановление запланировано. Закройте приложение и откройте его снова.", color = colors.primary)
                OutlinedButton(onClick = onCancelRestore, enabled = !savingFile) { Text("Отменить восстановление") }
            } else {
                OutlinedButton(onClick = onRestore, enabled = !savingFile) { Text("Выбрать резервную копию") }
            }
        }
        SettingsCard("Папка данных", "SQLite хранит цели, этапы и настройки на этом компьютере.", UtilityGlyph.FOLDER, colors.secondary) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(9.dp), color = colors.surfaceContainerLow) {
                Text(directory, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            OutlinedButton(onClick = {
                try {
                    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(directory), null)
                    message("Путь к папке скопирован.")
                } catch (_: Exception) {
                    message("Не удалось скопировать путь к папке.")
                }
            }) { Text("Копировать путь") }
            OutlinedButton(onClick = {
                try {
                    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                        message("Открытие папки недоступно. Скопируйте путь.")
                    } else {
                        Desktop.getDesktop().open(File(directory))
                    }
                } catch (_: Exception) {
                    message("Не удалось открыть папку данных.")
                }
            }) { Text("Открыть папку данных") }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun ExportSettings(onExport: () -> Unit, savingFile: Boolean, modifier: Modifier) {
    SettingsCard("Экспорт отчёта", "Сохраните отчёт по активным целям и этапам в CSV.", UtilityGlyph.EXPORT, MaterialTheme.colorScheme.primary, modifier) {
        OutlinedButton(onClick = onExport, enabled = !savingFile) { Text("Экспортировать CSV") }
    }
}

@Composable
@Suppress("FunctionName")
private fun BackupSettings(onBackup: () -> Unit, savingFile: Boolean, modifier: Modifier) {
    SettingsCard("Резервная копия", "Создайте проверенную копию локальной базы SQLite.", UtilityGlyph.BACKUP, MaterialTheme.colorScheme.secondary, modifier) {
        OutlinedButton(onClick = onBackup, enabled = !savingFile) { Text("Создать резервную копию") }
    }
}

@Composable
@Suppress("FunctionName")
private fun SettingsCard(
    title: String,
    description: String,
    glyph: UtilityGlyph,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                UtilityGlyphTile(glyph, accent)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            content()
        }
    }
}

private fun intervalLabel(minutes: Long): String = when (minutes) {
    5L -> "за 5 минут"
    30L -> "за 30 минут"
    60L -> "за час"
    1440L -> "за сутки"
    10080L -> "за неделю"
    else -> "за $minutes мин."
}
