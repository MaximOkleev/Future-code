package ru.futurecode.extras

import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.ReportGroup
import ru.futurecode.domain.model.formatStoredDeadline

suspend fun exportReportCsv(groups: List<ReportGroup>, zone: ZoneId, destination: Path): Unit =
    withContext(Dispatchers.IO) {
        val target = destination.toAbsolutePath().normalize()
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, ".future-code-report-", ".csv")
        try {
            Files.newBufferedWriter(temporary, StandardCharsets.UTF_8).use { writer ->
                writer.write("\uFEFF")
                fun row(values: List<String>) {
                    writer.write(values.joinToString(";") { value ->
                        "\"" + value.replace("\"", "\"\"") + "\""
                    })
                    writer.write("\r\n")
                }
                row(listOf("Цель", "Описание цели", "Срок цели", "Прогресс, %", "Этап", "Описание этапа", "Срок этапа", "Состояние этапа"))
                for (group in groups.filter { it.goal.status == GoalStatus.ACTIVE }) {
                    val goalFields = listOf(
                        spreadsheetText(group.goal.title),
                        spreadsheetText(group.goal.description),
                        formatStoredDeadline(group.goal.deadline, zone),
                        group.progress.toString(),
                    )
                    if (group.tasks.isEmpty()) row(goalFields + listOf("", "", "", ""))
                    for (task in group.tasks.sortedBy { it.position }) {
                        val state = when {
                            task.completed -> "Выполнена"
                            task.id == group.currentTaskId -> "Текущий этап"
                            else -> "Предстоящая"
                        }
                        row(goalFields + listOf(
                            spreadsheetText(task.title),
                            spreadsheetText(task.description),
                            formatStoredDeadline(task.deadline, zone),
                            state,
                        ))
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

private fun spreadsheetText(value: String): String {
    val first = value.trimStart { it.isWhitespace() || it.isISOControl() }.firstOrNull()
    return if (first in listOf('=', '+', '-', '@')) "'$value" else value
}
