# Ревью базового выпуска FutureCode 1.3.3

Дата: 11.12.2026. Коммит: [`9cdaa5eb9b6c50a910d2cab8d2089d788e5226f2`](https://github.com/MaximOkleev/Future-code/commit/9cdaa5eb9b6c50a910d2cab8d2089d788e5226f2), `main`, тег `v1.3.3`. Это целевое ревью требований и исходников, а не независимая ручная приёмка: проверка выполнялась в рамках подготовки следующей версии. Продуктовый код базового коммита не изменялся в репозитории. Рабочее дерево разработчика, Windows и Gradle локально не доступны.

## Источники и проверенные факты

- Исходные материалы «Задача 1. Второй тур.doc» и `kriteriiZ1.xlsx` открыты повторно. 32 формулировки и оценки в матрице сопоставлены с Excel; сумма 200.
- [Windows CI тега](https://github.com/MaximOkleev/Future-code/actions/runs/48837881288): тесты, проверка версии, portable, EXE, SHA-256 и публикация прошли. [Релиз](https://github.com/MaximOkleev/Future-code/releases/tag/v1.3.3) содержит оба дистрибутива и SHA256SUMS.txt. 45 методов `@Test` насчитано в исходниках базового коммита; XML отдельно не извлекался.
- [Qodana](https://github.com/MaximOkleev/Future-code/actions/runs/48836671714): журнал содержит `No new problems found according to the checks applied`; это результат применённого профиля, не доказательство отсутствия всех дефектов.
- В Linux сопоставлены хеши исходников из ранее подготовленных архивов с Git-блобами, прочитаны ключевые файлы по критериям, остальные пути проверены по дереву. Не проводился исчерпывающий построчный аудит всех классов, зависимостей или содержимого релизных бинарников.

## Найденное несоответствие и решение

**C07, medium:** в базовом `GoalEditors.kt` поля статуса нет, выбор доступен в карточке `GoalsScreen.kt`. Это функционально близко к требованию, но создаёт риск буквальной оценки. В отдельном патче 1.4.0 добавлен статус непосредственно в форму и общая транзакция сохранения. В базовом релизе ничего не изменено. Проверить создание, редактирование, отмену и отказ в UI.

## Матрица C01–C32

`PARTIAL` означает наличие подтверждения части сценария (код, тесты, CI), но не полную ручную проверку. `NOT_VERIFIED` — недостаточно оснований для оценки. Не начисляем подтверждённые баллы за непроверенные сценарии; возможный максимум не является оценкой жюри. Доказательства относятся к указанному базовому коммиту, smoke-проверки нового патча обозначены отдельно.

| ID | Макс. | Статус | Доказательства | Ограничение / дальнейшая проверка |
|---|---:|---|---|---|
| C01 | 5 | PARTIAL | build.gradle.kts; Windows CI тега и опубликованные EXE/ZIP | Ручной офлайн-запуск на чистой Windows не выполнен. |
| C02 | 3 | PARTIAL | SqliteStore.kt, SqliteStoreTest (reopening keeps user changes); CI | Повторный запуск GUI не проверен в данной среде. |
| C03 | 15 | NOT_VERIFIED | Material 3, FutureCodeTheme.kt, формы, скриншоты предыдущей версии | Субъективная оценка и DPI требуют Windows. |
| C04 | 1 | PARTIAL | SqliteSchema.kt: goals; SqliteRepositories.kt: SqliteGoals | Список проверяется вручную. |
| C05 | 2 | PARTIAL | GoalUseCases.kt: create/update/delete/copy; GoalsScreen; DomainUseCasesTest | Отменённая цель требует предварительного восстановления; проверить CRUD GUI. |
| C06 | 2 | PARTIAL | GoalEditors.kt: название, multiline, DeadlineFields | Проверить ввод даты/времени. |
| C07 | 2 | PARTIAL | GoalsScreen.kt: SelectField в карточке; GoalEditors.kt без поля статуса в базовой версии | Буквальный риск C07. Исправлен в патче 1.4.0, требуется проверка. |
| C08 | 1 | PARTIAL | SqliteSchema.kt: tasks; SqliteRepositories.kt | Проверить GUI и перезапуск. |
| C09 | 1 | PARTIAL | GoalEditors.kt и DeadlineFields.kt | Проверить форму задачи. |
| C10 | 1 | PARTIAL | GoalsScreen.kt: TimelineStage, Checkbox; TaskUseCases.setCompleted | Проверить отметку GUI. |
| C11 | 2 | PARTIAL | TaskUseCases create/update/delete/copy; taskEditor и TimelineStage | Проверить все операции на отдельной цели. |
| C12 | 8 | PARTIAL | SqliteSchema.kt: FK goal_id ON DELETE CASCADE; SqliteStoreTest | Проверить изоляцию через GUI. |
| C13 | 3 | PARTIAL | GoalsScreen.kt: current.tasks, TimelineStage | Проверить карточки разных целей. |
| C14 | 10 | PARTIAL | TaskUseCases.validateDraft и setCompleted; GoalUseCases.update; DomainUseCasesTest; локальный smoke 1.4.0 | Проверить сообщения и отказ GUI. |
| C15 | 5 | PARTIAL | TimelineStage: TextDecoration.LineThrough | Проверить обе темы. |
| C16 | 15 | PARTIAL | DomainTransactions.progressPercent, DomainUseCasesTest; smoke 1.4.0 | Пять контрольных расчётов прошли в памяти. |
| C17 | 5 | PARTIAL | GoalsScreen.kt: GoalProgressBlock | Сравнить процент с отметками. |
| C18 | 12 | PARTIAL | ReminderPersistence.synchronize, ReminderUseCases, AppRoot; NotificationCenterTest | Проверить живой таймер и повторный запуск. |
| C19 | 5 | PARTIAL | ReminderDialog, AppRoot: открыть/перенести/выполнить/закрыть; ReminderUseCasesTest | Проверить четыре действия и отказ при недопустимом переносе. |
| C20 | 10 | PARTIAL | TaskUseCases.setCompleted, recalculate; DomainUseCasesTest; smoke 1.4.0 | Проверить результат в GUI и после рестарта. |
| C21 | 5 | PARTIAL | AchievementDialog.kt; showAchievement, GoalsScreen | Точный текст и одно появление проверить на 1.4.0. |
| C22 | 30 | PARTIAL | StatisticsUseCases: ACTIVE и все stages; StatisticsScreen; StatisticsUseCasesTest; smoke 1.4.0 | Сравнить данные GUI с карточками. |
| C23 | 10 | PARTIAL | ReportGroup.progress, progressPercent; StatisticsScreen | Проверить UI. |
| C24 | 10 | PARTIAL | StatisticsUseCases.map и StatisticsScreen | Проверить визуальные группы. |
| C25 | 8 | PARTIAL | StatisticsScreen: selectedGoalId, visible; StatisticsUseCasesTest | Проверить отбор и сброс. |
| C26 | 10 | PARTIAL | StatisticsScreen: completedColor, FontWeight.Bold/Normal, LineThrough | Обе темы и текстовая индикация. |
| C27 | 2 | PARTIAL | DemoSeed.kt: портфолио, 4/4; SqliteStoreTest | Первый запуск на отдельной базе. |
| C28 | 2 | PARTIAL | DemoSeed.kt: экзамен, 1/6; SqliteStoreTest | Первый запуск, 17%. |
| C29 | 2 | PARTIAL | DemoSeed.kt: английский, 3/6; SqliteStoreTest | Первый запуск, 50%. |
| C30 | 2 | PARTIAL | DemoSeed.kt: мобильное приложение, 7/8; SqliteStoreTest | Первый запуск, 88%. |
| C31 | 1 | PARTIAL | DemoSeed.kt: дизайн, CANCELLED; SqliteStoreTest | Первый запуск, отменённая цель. |
| C32 | 10 | NOT_VERIFIED | CalendarScreen, HistoryScreen, ActivityCard, GoalTemplateUseCases, RestoreService, BackupService, ReportCsv, темы, уведомления | Фактическая оценка дополнительных функций только после ручной проверки. |
| **Всего** | **200** | | | Итоговая оценка не выставлена: ручная приёмка не проведена. |

## Проверки отдельного патча 1.4.0

Локальная компиляция Kotlin (kotlinc, coroutines из установленного Kotlin) использовала модели, интерфейсы, доменные сервисы и репозитории; SQLite заменена тестовым `UnitOfWork` в памяти. Smoke-проверки: начальный статус и запрет пустого завершения; единое сохранение полей и статуса; отказ при недопустимом сроке, статусе и последовательности; завершение/повторное открытие и моделирование отказа записи; копирование и фильтр отчёта; прогресс 0/17/50/88/100. Все шесть групп проверок завершились успешно. Это не запуск JUnit на SQLite и не проверка Compose. Четыре новых теста `GoalFormStatusTest.kt` требуют полноценного запуска Gradle.

## Вывод

Блокеров в проверенных участках не обнаружено. C07 уточнён в финальном патче. Другие функциональные изменения не требуются до обнаружения воспроизводимого дефекта. Главный риск — неподтверждённые GUI/EXE сценарии и субъективные C03/C32. Следующий шаг: [приёмка 1.4.0](../QA-1.4.0-checklist.md) на отдельной базе, проверка чистой Windows и новый отчёт по фактическому коммиту. Исторические результаты и авторство предыдущих отчётов не менялись.
