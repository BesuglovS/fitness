# AGENTS.md — руководство для ИИ-агентов

Android-приложение «Фитнес-дневник» (трекер тренировок) на Kotlin + Jetpack Compose.
Полное описание архитектуры — в [ARCHITECTURE.md](ARCHITECTURE.md), описание функций — в [README.md](README.md). Этот файл — краткая выжимка и правила работы.

## Технологический стек

- Kotlin 2.1.0, JVM target 17, единственный модуль `:app`
- UI: Jetpack Compose (Material 3, material-icons-extended), BOM 2024.12.01
- Навигация: Navigation Compose 2.8.5
- БД: Room 2.6.1 + KSP 2.1.0-1.0.29, SQLite `fitness.db`
- BLE: стандартный сервис Heart Rate (0x180D), класс `HeartRateSensor`
- Сборка: Gradle 8.13 (wrapper), AGP 8.9.1
- minSdk 26, targetSdk 35, compileSdk 36
- DI — ручной, без Hilt: всё через `FitnessApp` (Application) → `repository`, `settings`

## Команды

```powershell
.\gradlew.bat compileDebugKotlin   # быстрая проверка компиляции (верификация изменений)
.\gradlew.bat assembleDebug        # полная сборка APK → app/build/outputs/apk/debug/
.\gradlew.bat installDebug         # установка на подключённое устройство
```

- Среда Windows, PowerShell 5.1. Использовать `.\gradlew.bat`, а не `./gradlew`.
- Тестов нет (`app/src/test` отсутствует) — верификация изменений: успешная `compileDebugKotlin`/`assembleDebug` и визуальная проверка на устройстве/эмуляторе.
- Lint/ktlint-конфигураций нет; стиль кода — `kotlin.code.style=official`.

## Структура (`app/src/main/java/ru/besuglovs/fitness/`)

| Каталог/файл | Содержимое |
|---|---|
| `FitnessApp.kt` | Application: синглтоны БД, репозитория, настроек |
| `MainActivity.kt` | Навигация (NavHost), нижняя панель вкладок |
| `AppViewModelProvider.kt` | Фабрика ViewModel (аргументы через `SavedStateHandle`) |
| `SettingsStorage.kt` | SharedPreferences: `defaultRestSeconds` (по умолч. 240) |
| `data/` | Room: 8 сущностей, 5 DAO, `FitnessRepository` (единая точка доступа к данным), `Relations.kt` (POJO-отношения), `AppDatabase.kt` (миграции), `SessionJson.kt` (JSON-энкодеры сессии), `GuidedSession.kt` (снимок плана) |
| `ble/HeartRateSensor.kt` | BLE-клиент пульсометра: сканирование, подключение, переподключение, StateFlow/SharedFlow |
| `ui/screens/` | Экраны: Home, Workout, Circuit, Walk, GuidedWorkout, PlanList, PlanEdit, History, Progress, Settings, ExerciseLibrary, WorkoutDetail |
| `ui/viewmodel/` | 12 ViewModel (Home, Workout, Circuit, Walk, GuidedWorkout, PlanList, PlanEdit, History, WorkoutDetail, Progress, Settings, ExerciseLibrary) |
| `ui/components/` | LineChart (самодельный график), HeartRateWidget, ZoneBoundaryEditor, WorkoutTypeBadge, KeepScreenOn |
| `ui/theme/` | Material 3 тема |
| `util/` | Formats (даты/веса/1ПМ по Эпли), ExportUtils (JSON-экспорт в Downloads) |

Папки **не входящие** в приложение (служебные, не менять и не коммитить): `db_backup/`, `db_merge/` (копии БД, `merge.py`, logcat), `bin/`, `build/`, `workout_analysis_*.md`.

## Архитектура и правила (MVVM)

```
UI (Compose) → ViewModel (StateFlow) → FitnessRepository → DAO (Room)
```

1. **UI не знает о БД** — только `collectAsState` от ViewModel.
2. **ViewModel не знает о DAO** — только через `FitnessRepository`. Новый доступ к данным добавлять сначала в DAO, затем в Repository.
3. ViewModel «тонкие»: `MutableStateFlow` + `stateIn(WhileSubscribed(5000))`, таймеры — `Job` + `delay(1000)` в `viewModelScope`.
4. BLE только через `HeartRateSensor`; показания пульса накапливаются в ViewModel в памяти и сохраняются в БД при завершении/выходе.

### Четыре режима тренировки
- **Обычная** (`workout/{workoutId}?restSeconds=`) — WorkoutScreen/WorkoutViewModel
- **Круговая** (`circuit/{workoutId}?restSeconds=`) — CircuitScreen/CircuitViewModel
- **Японская ходьба** (`walk/{workoutId}`) — WalkScreen/WalkViewModel (интервалы SLOW/FAST)
- **По плану** (`guided/{workoutId}`) — GuidedWorkoutScreen/GuidedWorkoutViewModel (шаблоны в `plans`/`plan/{planId}`)

Все режимы пишут в одни таблицы; `Workout.isCircuit` / `isWalk` / `isGuided` различают режим. Возобновление незавершённой тренировки ветвится по этим флагам (см. `HomeViewModel`/`MainActivity`).

## База данных — критичные правила

- `AppDatabase.version` = **13**. При любом изменении схемы:
  1. создать новую `MIGRATION_N_(N+1)` (ручные миграции, стиль — см. существующие);
  2. добавить её в `addMigrations(...)`;
  3. увеличить `version`.
  Хотя включён `fallbackToDestructiveMigration`, он лишь страховка — данные пользователей терять нельзя.
- CASCADE-удаление: `Workout → WorkoutExercise → SetEntry`, `Workout → HeartRateSample`.
- Сохранение тренировки целиком — только через транзакционный `WorkoutDao.saveWorkoutWithSets()`.
- Показания пульса — отдельная таблица `heart_rate_samples` (workoutId, timestamp, bpm); средний/макс. пульс подхода считаются по интервалу `setStartTime..doneAt`.

## Совместимость сессии (sessionJson)

Незавершённая тренировка сериализуется в `workouts.sessionJson` (энкодеры в `SessionJson.kt`, ручной `org.json`, без kotlinx.serialization). Правила:
- при добавлении поля в состояние ViewModel — **все три** места: сериализация при сохранении, десериализация при возобновлении, значение по умолчанию при отсутствии поля в старом JSON (старые сессии в БД должны читаться);
- JSON-формат без версионирования — только обратно совместимые изменения;
- Walk-режим сериализует интервалы в тот же `sessionJson`.
- Guided-режим пишет в `sessionJson` снимок плана (`mode = "guided"`): название, упражнения
  с плановыми подходами/повторами/весом и номерами суперсетов, индексы шага, фаза, таймеры,
  текущие вес/повторы и завершённые подходы. Правки шаблона после старта на сессию не влияют.

## Конвенции кода

- UI-строки, комментарии и пользовательские тексты — **на русском** (весь UI локализован вручную, strings.xml минимальный).
- Каждому новому экрану — свой файл в `ui/screens/` + ViewModel в `ui/viewmodel/`; маршрут добавляется в `MainActivity.kt` (экраны без нижней панели — просто без основного таба).
- Диаграммы рисуются через самописный `LineChart` (Compose Canvas), сторонние chart-библиотеки не добавлять.
- Новые зависимости не добавлять без необходимости; текущий список — в `app/build.gradle.kts`.
- Держать комментарии в коде минимальными — код самодокументируемый, комментарии на русском только для неочевидных решений.

## Обновление документации

При значимых изменениях (новая функция, изменение схемы БД, новый экран/маршрут) обновлять **README.md** и **ARCHITECTURE.md** в том же коммите. Уровень детализации — как в существующих файлах.

## Git

- Стиль сообщений: короткая императивная строка на английском, например `Add Japanese walking interval training mode`.
- Коммитить только по явной просьбе пользователя.
- В коммит не включать служебные файлы (`db_backup/`, `db_merge/`, `*.log`, `bin/`, `build/`) — проверять `git status` перед staging.
