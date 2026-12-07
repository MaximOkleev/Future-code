package ru.futurecode.app

import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext

internal suspend fun chooseRestoreFile(): Path? = withContext(Dispatchers.Swing) {
    val dialog = FileDialog(null as Frame?, "Выбрать резервную копию FutureCode", FileDialog.LOAD)
    try {
        dialog.file = "*.sqlite3"
        dialog.isVisible = true
        val file = dialog.file ?: return@withContext null
        Path.of(dialog.directory, file)
    } finally { dialog.dispose() }
}
