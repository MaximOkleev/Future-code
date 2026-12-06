package ru.futurecode.core.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Screen(val title: String) {
    DASHBOARD("Главная"),
    GOALS("Цели"),
    STATISTICS("Статистика"),
    CALENDAR("Календарь"),
    HISTORY("История"),
    SETTINGS("Настройки"),
}

class Navigator {
    private val currentScreen = MutableStateFlow(Screen.DASHBOARD)
    val screen = currentScreen.asStateFlow()

    fun open(screen: Screen) {
        currentScreen.value = screen
    }
}
