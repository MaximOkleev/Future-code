# Архитектура и контракты FutureCode 1.3.1

Описание текущей реализации. Обязательные требования определены в [TASK.md](TASK.md) и [CRITERIA.md](CRITERIA.md).
Kotlin/JVM, JDK 21, Compose Desktop Material 3, SQLite JDBC + Exposed, Coroutines/StateFlow, JUnit 5, Gradle Kotlin DSL, Koin. Один модуль. Пакеты app, core, domain, data, presentation, notifications. Domain не зависит от Compose, Exposed или data. Presentation вызывает use cases, data реализует интерфейсы domain. Транзакции SQLite выполняются вне UI-потока.
## Модели
Goal(id: Long, title: String, description: String, deadline: Instant, status: GoalStatus, createdAt: Instant, completedAt: Instant?)
Task(id: Long, goalId: Long, title: String, description: String, deadline: Instant, position: Int, completed: Boolean, completedAt: Instant?)
GoalStatus: CREATED, ACTIVE, COMPLETED, CANCELLED. UI переводит в русский. Даты в БД UTC epoch millis; ввод/вывод в локальной зоне. Clock и ZoneId внедряются для тестов.
GoalDraft(title, description, deadline); TaskDraft(title, description, deadline). GoalDetails(goal, tasks, progress). ReportGroup(goal, tasks, progress, currentTaskId: Long?).
## API домена
GoalService: suspend list(), get(id), create(draft), update(id,draft), delete(id), copy(id,newDeadline), changeStatus(id,status).
TaskService: suspend list(goalId), create(goalId,draft), update(id,draft), delete(id), copy(id,draft), setCompleted(id,completed).
TaskService также предоставляет reschedule(id,deadline), который читает актуальные название и описание и меняет только срок в одной транзакции. Напоминания используют этот метод. setCompleted возвращает CompletionResult(task,goalStatus,goalJustCompleted) для однократного сообщения при переходе в COMPLETED.
StatisticsService: suspend report(goalId: Long? = null): Outcome<List<ReportGroup>>.
ReminderService: suspend due(now), dismiss(id), reschedule(taskId,deadline), complete(taskId). ReminderUseCases дополнительно предоставляет center(now) и snooze(id,minutes). Сигнатуры результатов: Outcome<T> = Success(value) | Failure(code,message); ошибки NOT_FOUND, INVALID_TITLE, INVALID_DEADLINE, INVALID_SEQUENCE, INVALID_STATUS, CONFLICT, STORAGE_ERROR.
GoalTemplateUseCases создаёт цель из одного из встроенных шаблонов и все этапы атомарно. Статус CREATED; сроки строго возрастают, последний равен сроку цели.
Repository: чтение целей и этапов, вставка/обновление/удаление, транзакционный UnitOfWork. `TaskRepository.listForGoals` загружает задачи для набора целей; конкретная SQLite-реализация делит идентификаторы на группы по 500. Проверка и запись в одной транзакции. Не отдавать Exposed Entity наружу. После успешной записи публиковать событие изменения для обновления экранов.
## SQLite
 goals: id PK, title, description, deadline, status CHECK, created_at, completed_at.
 tasks: id PK, goal_id FK ON DELETE CASCADE, title, description, deadline, position, completed, completed_at, reminder_generation; UNIQUE(goal_id,position). Индекс goal_id/position.
 reminders: id PK, task_id FK CASCADE, deadline_snapshot, remind_at, dismissed_at, snoozed_until, generation; уникальность task_id + deadline_snapshot + generation. tasks.reminder_generation увеличивается триггером при изменении срока. Записи прошлых поколений остаются в истории, а повторный срок создаёт новое напоминание. Время remind_at не включает поколение.
 settings: key PK, value. schema_version=4; миграция 1 → 2 добавляет snoozed_until, 2 → 3 добавляет поколения, 3 → 4 перестраивает таблицу reminders и сохраняет каноническую запись каждого поколения. Старые смещённые remind_at нормализуются. PRAGMA foreign_keys=ON на каждом соединении. База в %LOCALAPPDATA%/FutureCode, не рядом с EXE. Seed только при первом запуске, транзакционно.
 RestoreService: валидация входной копии, подготовка автономного снимка и миграция снимка. При запуске под файловой блокировкой сохраняет страховочную копию текущей базы и атомарно заменяет её, только если нет служебных файлов. При отказе оставляет отложенное восстановление для повторной попытки/отмены. Блокировку учитывают версии с 1.3.
## Правила, уточняющие ТЗ
Нулевая цель имеет 0%, не завершается автоматически. Позиция задаёт порядок, не сортировка по дате. При редактировании проверять обоих соседей; при изменении срока цели — все этапы. Новая задача добавляется в конец. Снятие отметки разрешено только у последнего выполненного этапа; завершённая цель возвращается в ACTIVE. Добавление/удаление этапов завершённой цели требует предварительного открытия; отменённая цель доступна для чтения и явного восстановления. CREATED -> ACTIVE или CANCELLED; ACTIVE -> CANCELLED или автоматическое COMPLETED; CANCELLED -> ACTIVE по подтверждению; COMPLETED -> ACTIVE при явном открытии со снятием последней отметки. Ручное COMPLETED допустимо только при непустом полностью выполненном списке. Удаление этапа пересчитывает статус и прогресс; удаление последнего этапа оставляет 0%. Копия цели включает этапы, сбрасывает выполнение, статус CREATED, сроки сдвигаются на разницу дедлайнов. Копия задачи добавляется в конец с явно выбранным валидным сроком. Пустое название запрещено; прошедшие сроки разрешены для истории. Это проектные правила реализации, а не дословные дополнительные требования олимпиады.
## Интерфейс и сборка
ModalGate отслеживает открытые общие формы и меню; AppRoot координирует автоматические уведомления и диалог достижения. График активности на главной основан на completedAt существующих выполненных задач и не входит в обязательный отчёт. CI разделяет сборку с правами чтения и публикацию с правами записи по тегу.

## Согласованный снимок, шаблоны и проверка восстановления
`GoalService.listDetails()` читает цели и их задачи в одном снимке транзакции; SQLite загружает этапы пакетами до 500 идентификаторов целей. Главная и список целей используют этот снимок. `previewTemplate` и создание цели используют общую функцию распределения сроков. Восстановление проверяет не только структуру и целостность SQLite, но и сроки, порядок выполнения и статус завершённых целей до подготовки копии и повторно перед заменой. Схема остаётся 4.

## Структура кода

| Пакет | Назначение |
|---|---|
| `app`, `core` | Запуск, навигация, зависимости, управление состояниями и диалогами |
| `domain` | Модели, интерфейсы репозиториев и бизнес-правила |
| `data` | SQLite, миграции, репозитории, демоданные, backup/restore |
| `notifications` | Напоминания, центр уведомлений, откладывание |
| `presentation` | Экраны, формы, тема, компоненты Compose |
| `extras` | CSV-экспорт отчёта |
| `src/test/kotlin` | Регрессионные и интеграционные тесты |

`GoalTemplateUseCases` и `previewTemplate` рассчитывают этапы общей функцией: предыдущие этапы получают локальное время 18:00, последний — выбранную дату и время цели. Первый этап должен быть позднее текущего календарного дня.

`RestoreValidation` проверяет допустимые статусы, сроки, отметки выполнения, последовательность этапов и поколения напоминаний. `RestoreService` проверяет копию перед подготовкой и повторно при запуске. Подготовленный файл — `future-code.restore-pending.sqlite3`, страховочная база — `future-code.before-restore.sqlite3`; блокировка сессии — `future-code.session.lock`.

Миграции и выпуск требуют проверки на копии базы и чистой Windows; см. [план тестирования](TEST_PLAN.md).

## Изменения 1.3.3

Закрытие сессии использует `use()`: сначала закрывается SQLite, затем освобождается файловая блокировка и закрывается канал. Ошибки закрытия не отменяют попытку освободить следующий ресурс. `GoalsScreen` передаёт название достигнутой цели через отдельный callback; напоминание использует название соответствующей цели. `AppRoot` хранит состояние диалога отдельно от обычных сообщений. Геометрия пиктограмм вынесена в `GlyphGeometry`, ошибка загрузки — в `RetryErrorRow`. Схема 4 и доменные правила не меняются.
