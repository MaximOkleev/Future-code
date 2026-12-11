package ru.futurecode.presentation.goals

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import java.time.Instant
import java.time.ZoneId
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.presentation.components.DeadlineFields
import ru.futurecode.presentation.components.DeadlineInput
import ru.futurecode.presentation.components.DeadlineResolution
import ru.futurecode.presentation.components.FormDialog
import ru.futurecode.presentation.components.FormField
import ru.futurecode.presentation.components.SelectField
import ru.futurecode.presentation.components.label

internal data class ItemEditor(
    val heading: String,
    val title: String,
    val description: String,
    val deadline: Instant,
    val status: GoalStatus? = null,
    val save: suspend (String, String, Instant, GoalStatus?) -> String?,
)

@Composable
@Suppress("FunctionName")
internal fun ItemEditorDialog(
    editor: ItemEditor,
    zone: ZoneId,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, Instant, GoalStatus?) -> Unit,
) {
    var title by remember(editor) { mutableStateOf(editor.title) }
    var description by remember(editor) { mutableStateOf(editor.description) }
    var deadline by remember(editor) { mutableStateOf(DeadlineInput.from(editor.deadline, zone)) }
    var status by remember(editor) { mutableStateOf(editor.status) }
    var attempted by remember(editor) { mutableStateOf(false) }
    val resolution = deadline.resolve(zone)
    FormDialog(
        title = editor.heading,
        onDismiss = onDismiss,
        onConfirm = {
            attempted = true
            if (title.isNotBlank() && resolution is DeadlineResolution.Valid) {
                onSave(title, description, resolution.deadline, status)
            }
        },
        isSaving = saving,
        error = error,
    ) {
        Text("Основная информация", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        FormField(
            value = title,
            onValueChange = { title = it },
            label = "Название",
            modifier = Modifier.fillMaxWidth(),
            error = if (attempted && title.isBlank()) "Введите название." else null,
            enabled = !saving,
        )
        FormField(
            value = description,
            onValueChange = { description = it },
            label = "Описание",
            modifier = Modifier.fillMaxWidth(),
            multiline = true,
            enabled = !saving,
        )
        status?.let { selected ->
            SelectField(
                label = "Статус",
                options = GoalStatus.entries,
                selected = selected,
                onSelect = { status = it },
                optionLabel = { it.label },
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving,
            )
            if (editor.status == GoalStatus.COMPLETED && selected == GoalStatus.ACTIVE) {
                Text("При сохранении будет снята отметка последнего выполненного этапа.", style = MaterialTheme.typography.bodySmall)
            } else if (selected == GoalStatus.COMPLETED && editor.status != GoalStatus.COMPLETED) {
                Text("Завершить цель можно только после выполнения всех её этапов.", style = MaterialTheme.typography.bodySmall)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Срок выполнения", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        DeadlineFields(
            input = deadline,
            onInputChange = { deadline = it },
            enabled = !saving,
            errors = if (attempted) resolution as? DeadlineResolution.Invalid else null,
            zone = zone,
        )
    }
}
