# Архитектура и контракты (проектное решение)
Kotlin/JVM, JDK 21, Compose Desktop Material 3, SQLite JDBC + Exposed, Coroutines/StateFlow, JUnit 5, Gradle Kotlin DSL. Koin допустим; версии фиксирует Core после проверки совместимости. Один модуль. Пакеты app, core, domain, data, presentation, notifications. Domain не зависит от Compose, Exposed или data. Presentation вызывает use cases, data реализует интерфейсы domain. Все операции БД вне UI-потока.
## Модели (контракт до начала параллельной работы)
Goal(id: Long, title: String, description: String, deadline: Instant, status: GoalStatus, createdAt: Instant, completedAt: Instant?)
Task(id: Long, goalId: Long, title: String, description: String, deadline: Instant, position: Int, completed: Boolean, completedAt: Instant?)
GoalStatus: CREATED, ACTIVE, COMPLETED, CANCELLED. UI переводит в русский. Даты в БД UTC epoch millis; ввод/вывод в локальной зоне. Clock и ZoneId внедряются для тестов.
GoalDraft(title, description, deadline); TaskDraft(title, description, deadline). GoalDetails(goal, tasks, progress). ReportGroup(goal, tasks, progress, currentTaskId: Long?).
## API домена
GoalService: suspend list(), get(id), create(draft), update(id,draft), delete(id), copy(id,newDeadline), changeStatus(id,status).
TaskService: suspend list(goalId), create(goalId,draft), update(id,draft), delete(id), copy(id,draft), setCompleted(id,completed).
Уточнение реализации Core от 06.12.2026. TaskService также предоставляет reschedule(id,deadline), который читает актуальные название и описание и меняет только срок в одной транзакции. Напоминания используют этот метод. setCompleted возвращает CompletionResult(task,goalStatus,goalJustCompleted) для однократного сообщения при переходе в COMPLETED.
StatisticsService: suspend report(goalId: Long? = null): List<ReportGroup>.
ReminderService: suspend due(now), dismiss(id), reschedule(taskId,deadline), complete(taskId). Сигнатуры результатов: Outcome<T> = Success(value) | Failure(code,message); ошибки NOT_FOUND, INVALID_TITLE, INVALID_DEADLINE, INVALID_SEQUENCE, INVALID_STATUS, CONFLICT, STORAGE_ERROR. Core и Domain фиксируют точные Kotlin-интерфейсы до реализации.
Repository: чтение целей и этапов, вставка/обновление/удаление, транзакционный UnitOfWork. Проверка и запись в одной транзакции. Не отдавать Exposed Entity наружу. После успешной записи публиковать событие изменения для обновления экранов.
## SQLite
 goals: id PK, title, description, deadline, status CHECK, created_at, completed_at.
 tasks: id PK, goal_id FK ON DELETE CASCADE, title, description, deadline, position, completed, completed_at; UNIQUE(goal_id,position). Индекс goal_id/position.
 reminders: id PK, task_id FK CASCADE, deadline_snapshot, remind_at, dismissed_at; уникальность task_id + deadline_snapshot + remind_at.
 settings: key PK, value. schema_version для миграций. PRAGMA foreign_keys=ON на каждом соединении. База в %LOCALAPPDATA%/FutureCode, не рядом с EXE. Seed только при первом запуске, транзакционно.
## Правила, уточняющие ТЗ
Нулевая цель имеет 0%, не завершается автоматически. Позиция задаёт порядок, не сортировка по дате. При редактировании проверять обоих соседей; при изменении срока цели — все этапы. Новая задача добавляется в конец. Снятие отметки разрешено только у последнего выполненного этапа; завершённая цель возвращается в ACTIVE. Добавление/удаление этапов завершённой цели требует предварительного открытия; отменённая цель доступна для чтения и явного восстановления. CREATED -> ACTIVE или CANCELLED; ACTIVE -> CANCELLED или автоматическое COMPLETED; CANCELLED -> ACTIVE по подтверждению; COMPLETED -> ACTIVE при явном открытии со снятием последней отметки. Ручное COMPLETED допустимо только при непустом полностью выполненном списке. Удаление этапа пересчитывает статус и прогресс; удаление последнего этапа оставляет 0%. Копия цели включает этапы, сбрасывает выполнение, статус CREATED, сроки сдвигаются на разницу дедлайнов. Копия задачи добавляется в конец с явно выбранным валидным сроком. Пустое название запрещено; прошедшие сроки разрешены для истории. Все спорные правила — предложения, не дословные требования.
