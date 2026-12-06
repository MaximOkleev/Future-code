package ru.futurecode.app

import java.nio.file.Path
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.koin.dsl.koinApplication
import ru.futurecode.core.di.coreModule
import ru.futurecode.core.navigation.Navigator
import ru.futurecode.core.navigation.Screen

class CoreSmokeTest {
    @Test
    fun `Koin resolves navigator and navigation publishes current screen`() = runBlocking {
        val application = koinApplication { modules(coreModule) }
        try {
            assertNotNull(application.koin.get<Clock>())
            val navigator = application.koin.get<Navigator>()
            assertEquals(Screen.DASHBOARD, navigator.screen.first())
            navigator.open(Screen.STATISTICS)
            assertEquals(Screen.STATISTICS, navigator.screen.first())
        } finally {
            application.close()
        }
    }

    @Test
    fun `SQLite data survives a new Exposed connection`(@TempDir directory: Path) {
        val url = "jdbc:sqlite:${directory.resolve("smoke.sqlite")}"
        val initial = Database.connect(url, driver = "org.sqlite.JDBC")
        transaction(initial) {
            exec("CREATE TABLE smoke (value INTEGER NOT NULL)")
            exec("INSERT INTO smoke (value) VALUES (42)")
        }

        val reopened = Database.connect(url, driver = "org.sqlite.JDBC")
        val value = transaction(reopened) {
            exec("SELECT value FROM smoke") { result ->
                if (result.next()) result.getInt(1) else null
            }
        }
        assertEquals(42, value)
    }
}
