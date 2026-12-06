package ru.futurecode.core.di

import java.time.Clock
import java.time.ZoneId
import org.koin.dsl.module
import ru.futurecode.core.navigation.Navigator

val coreModule = module {
    single { ZoneId.systemDefault() }
    single { Clock.system(get<ZoneId>()) }
    single { Navigator() }
}
