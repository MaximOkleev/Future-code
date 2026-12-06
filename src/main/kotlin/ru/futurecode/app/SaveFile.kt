package ru.futurecode.app

import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext

internal suspend fun chooseSaveFile(title: String, filename: String, extension: String): Path? =
    withContext(Dispatchers.Swing) {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
        try {
            dialog.file = filename
            dialog.isVisible = true
            val chosen = dialog.file ?: return@withContext null
            val name = if (chosen.endsWith(extension, ignoreCase = true)) chosen else chosen + extension
            Path.of(dialog.directory, name)
        } finally {
            dialog.dispose()
        }
    }

internal fun ensureExportDestination(destination: Path, database: Path) {
    val target = destination.toAbsolutePath().normalize()
    val source = database.toAbsolutePath().normalize()
    val protected = listOf(source, Path.of("$source-wal"), Path.of("$source-shm"), Path.of("$source-journal"))
    require(protected.none { candidate ->
        target == candidate || (Files.exists(target) && Files.exists(candidate) && Files.isSameFile(target, candidate))
    }) { "Выберите файл вне используемой базы данных." }
}
