package ru.futurecode.data

import java.time.Clock
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.TaskDraft

internal fun seedDemo(clock: Clock) {
    if (readSetting(DEMO_SEEDED) != null) return

    val goals = SqliteRepositories.goals
    val tasks = SqliteRepositories.tasks
    if (goals.list().isEmpty()) {
        val now = clock.instant()
        val start = now.atZone(clock.zone).toLocalDate()
        for (demo in demoGoals) {
            val deadlines = demo.steps.map { step ->
                start.plusDays(step.days).atTime(LocalTime.of(18, 0)).atZone(clock.zone).toInstant()
            }
            val goal = goals.insert(
                GoalDraft(demo.title, demo.description, deadlines.last()),
                minOf(now, deadlines.first().minus(1, ChronoUnit.DAYS)),
                demo.status,
            )
            demo.steps.forEachIndexed { index, step ->
                val deadline = deadlines[index]
                val task = tasks.insert(goal.id, TaskDraft(step.title, step.description, deadline), index + 1)
                if (index < demo.completed) {
                    tasks.update(task.copy(completed = true, completedAt = deadline))
                }
            }
            if (demo.status == GoalStatus.COMPLETED) goals.update(goal.copy(completedAt = deadlines.last()))
        }
    }
    writeSetting(DEMO_SEEDED, "1")
}

private data class DemoGoal(
    val title: String,
    val description: String,
    val status: GoalStatus,
    val completed: Int,
    val steps: List<DemoStep>,
)

private data class DemoStep(val days: Long, val title: String, val description: String)

private val demoGoals = listOf(
    DemoGoal(
        "Создать портфолио",
        "Собрать и опубликовать работы, которые показывают мой вклад и навыки.",
        GoalStatus.COMPLETED,
        4,
        listOf(
            DemoStep(-8, "Выбрать проекты", "Выбрать три проекта, которые показывают разные навыки."),
            DemoStep(-6, "Описать свой вклад", "Указать задачу, свои действия и результат в каждом проекте."),
            DemoStep(-4, "Оформить сайт", "Собрать адаптивные страницы с работами и контактами."),
            DemoStep(-2, "Проверить и опубликовать", "Проверить ссылки на телефоне и разместить сайт."),
        ),
    ),
    DemoGoal(
        "Подготовиться к экзамену",
        "Повторить темы экзамена по информатике и прорешать пробный вариант.",
        GoalStatus.ACTIVE,
        1,
        listOf(
            DemoStep(-1, "Диагностический тест", "Решить вводный вариант и отметить слабые темы."),
            DemoStep(1, "Повторить теорию", "Составить сводку по кодированию, логике и системам счисления."),
            DemoStep(3, "Изучить алгоритмы", "Разобрать сортировку, поиск и оценку сложности."),
            DemoStep(5, "Решить 20 задач", "Потренироваться на заданиях из слабых тем."),
            DemoStep(7, "Пройти пробник", "Решить полный вариант за отведённое на экзамене время."),
            DemoStep(9, "Разобрать ошибки", "Повторить материал по ошибкам и перерешать задания."),
        ),
    ),
    DemoGoal(
        "Английский B1",
        "Закрепить базовую лексику, научиться поддерживать разговор и подтвердить уровень тестом.",
        GoalStatus.ACTIVE,
        3,
        listOf(
            DemoStep(-21, "Входной тест", "Определить уровень и трудные разделы."),
            DemoStep(-14, "Составить план", "Выделить три занятия в неделю и подобрать материалы."),
            DemoStep(-7, "Выучить 300 слов", "Добавить слова и примеры в карточки и выполнить повторение."),
            DemoStep(7, "Повторить грамматику", "Отработать времена, условные предложения и модальные глаголы."),
            DemoStep(14, "Разговорная практика", "Провести три разговора на бытовые темы и записать ошибки."),
            DemoStep(21, "Итоговый тест", "Пройти тест уровня B1 и сравнить результат с вводным."),
        ),
    ),
    DemoGoal(
        "Создать мобильное приложение",
        "Подготовить первую версию приложения для учёта личных расходов.",
        GoalStatus.ACTIVE,
        7,
        listOf(
            DemoStep(-14, "Сформулировать идею", "Определить, кому нужен учёт и какие расходы надо фиксировать."),
            DemoStep(-12, "Собрать требования", "Описать добавление расходов, категории и месячный отчёт."),
            DemoStep(-10, "Подготовить прототип", "Набросать основные экраны и переходы между ними."),
            DemoStep(-8, "Спроектировать архитектуру", "Разделить экранные состояния, правила и хранение."),
            DemoStep(-6, "Реализовать логику", "Добавить операции с расходами и расчёт итогов."),
            DemoStep(-4, "Собрать интерфейс", "Подключить экраны к данным приложения."),
            DemoStep(-2, "Протестировать сборку", "Проверить ввод, отчёт и сохранение при перезапуске."),
            DemoStep(2, "Подготовить релиз", "Описать версию и собрать установочный пакет."),
        ),
    ),
    DemoGoal(
        "Освоить графический дизайн",
        "Изучить основы визуального оформления и собрать несколько примеров работ.",
        GoalStatus.CANCELLED,
        0,
        listOf(
            DemoStep(2, "Изучить композицию", "Сравнить сетки и проверить, как они направляют взгляд."),
            DemoStep(4, "Изучить цвет", "Подобрать три палитры и проверить контраст текста."),
            DemoStep(6, "Изучить типографику", "Настроить иерархию заголовков и основного текста."),
            DemoStep(8, "Создать макет", "Собрать афишу с применением изученных принципов."),
            DemoStep(10, "Собрать портфолио", "Добавить готовый макет и объяснить выбор оформления."),
        ),
    ),
)
