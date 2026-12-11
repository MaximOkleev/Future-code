package ru.futurecode.domain.service

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalDetails
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.repository.UnitOfWork

data class GoalTemplate(val title: String, val description: String, val stages: List<String>)

val goalTemplates = listOf(
    GoalTemplate("Подготовиться к экзамену", "План подготовки с диагностикой и повторением.", listOf("Пройти входной тест", "Составить план подготовки", "Повторить теорию", "Решить практические задания", "Пройти пробный экзамен", "Разобрать ошибки")),
    GoalTemplate("Изучить иностранный язык", "Системное обучение и проверка результата.", listOf("Определить уровень", "Составить расписание", "Повторить базовую лексику", "Изучить грамматику", "Попрактиковать разговорную речь", "Пройти итоговый тест")),
    GoalTemplate("Создать проект", "От идеи до готового результата.", listOf("Определить цель проекта", "Собрать требования", "Создать прототип", "Реализовать основную часть", "Проверить результат", "Подготовить публикацию")),
    GoalTemplate("Прочитать книгу", "Осмысленное чтение с итоговой рефлексией.", listOf("Выбрать книгу", "Составить график чтения", "Прочитать первую половину", "Закончить чтение", "Записать основные выводы")),
)

internal fun templateDrafts(template: GoalTemplate, deadline: Instant, clock: Clock): List<TaskDraft> {
    val end = deadline.deadlinePrecision(clock.zone)
    if (template !in goalTemplates) reject(ErrorCode.CONFLICT, "Неизвестный шаблон.")
    val today = LocalDate.now(clock)
    val lastDay = end.atZone(clock.zone).toLocalDate()
    val firstDay = lastDay.minusDays((template.stages.size - 1).toLong())
    if (!firstDay.isAfter(today)) reject(ErrorCode.INVALID_DEADLINE, "Выберите срок не раньше чем через ${template.stages.size} дней.")
    val drafts = template.stages.mapIndexed { index, stage ->
        val due = if (index == template.stages.lastIndex) end else firstDay.plusDays(index.toLong()).atTime(LocalTime.of(18, 0)).atZone(clock.zone).toInstant().databasePrecision()
        TaskDraft(stage, "", due)
    }
    if (drafts.zipWithNext().any { (a, b) -> a.deadline >= b.deadline } || drafts.any { it.deadline > end }) reject(ErrorCode.INVALID_DEADLINE, "Не удалось распределить сроки этапов.")
    return drafts
}

fun previewTemplate(template: GoalTemplate, deadline: Instant, clock: Clock): Outcome<List<TaskDraft>> = try {
    Outcome.Success(templateDrafts(template, deadline, clock))
} catch (failure: DomainRejection) {
    Outcome.Failure(failure.code, checkNotNull(failure.message))
} catch (_: java.time.DateTimeException) {
    Outcome.Failure(ErrorCode.INVALID_DEADLINE, "Дата находится за пределами поддерживаемого диапазона.")
} catch (_: ArithmeticException) {
    Outcome.Failure(ErrorCode.INVALID_DEADLINE, "Дата находится за пределами поддерживаемого диапазона.")
}

class GoalTemplateUseCases(unitOfWork: UnitOfWork, private val clock: Clock) {
    private val transaction = DomainTransactions(unitOfWork)

    suspend fun create(template: GoalTemplate, name: String, deadline: Instant): Outcome<GoalDetails> = transaction.write {
        val title = title(name)
        val end = deadline.deadlinePrecision(clock.zone)
        val drafts = templateDrafts(template, end, clock)
        val goal = goals.insert(GoalDraft(title, template.description, end), clock.instant().databasePrecision())
        goal.details(drafts.mapIndexed { index, draft -> tasks.insert(goal.id, draft, index + 1) })
    }
}
