# Цель. Код будущего

Каркас Windows-приложения для постановки целей и отслеживания этапов. Этап Core включает окно, русскоязычную навигацию, внедрение зависимостей и общие контракты для следующих этапов.

## Разработка на Windows

Укажите JDK 21 в `JAVA_HOME` и добавьте его `bin` в `PATH`. Для сборки установщика укажите в `WIX_PATH` каталог WiX Toolset 3.14.1 с `candle.exe` и `light.exe`. При первой сборке Gradle скачивает зависимости. Собранное приложение использует локальные ресурсы и поставляется со своей Java.

```powershell
.\gradlew.bat test
.\gradlew.bat run
.\gradlew.bat createDistributable
.\gradlew.bat packageExe
```

`createDistributable` создаёт папку `build/compose/binaries/main/app/FutureCode` с `FutureCode.exe` и Java Runtime. Для переноса приложения копируйте всю папку. `packageExe` записывает установщик в `build/compose/binaries/main/exe`.

Готовые сборки этапа Core находятся в `dist`. Для портативного запуска распакуйте `FutureCode-Portable.zip` целиком и откройте `FutureCode.exe`. Для установки используйте `FutureCode-Setup.exe`.

## Контракты

- [Описание задачи](agent_docs/TASK.md) и [матрица критериев](agent_docs/CRITERIA.md).
- [Архитектура](agent_docs/ARCHITECTURE.md) и [порядок разработки](agent_docs/PLAN.md).
- `domain/model` содержит модели с идентификаторами `Long` и сроками `Instant`. Временная зона ввода и отображения внедряется через Koin вместе с `Clock`.
- `domain/service` определяет операции и результаты для интерфейса. `CompletionResult.goalJustCompleted` позволяет показать поощрение при переходе в статус `COMPLETED`.
- `domain/repository` определяет работу с целями и задачами в рамках `UnitOfWork`. Валидация и запись выполняются внутри одной транзакции. При отказе проверка должна закончиться до записи, а исключение при записи откатывает транзакцию. Экраны могут перечитать снимок после события `changes`.

Интеграционные тесты каркаса проверяют разрешение зависимостей, переключение раздела и чтение записанных данных через новое соединение Exposed/SQLite.
