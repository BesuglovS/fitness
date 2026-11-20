# Архитектура приложения «Фитнес-дневник» (Fitness)

## Обзор

Android-приложение для ведения дневника тренировок на **Kotlin** с **Jetpack Compose**
(Material 3), **Room** (SQLite) и **BLE**-клиентом для пульсометра. Следует шаблону **MVVM**:

```
            ┌────────────────────────────┐
            │      UI (Compose)          │
            │   Screens + Components     │
            └─────────────┬──────────────┘
                          │ collectAsState
            ┌─────────────▼──────────────┐
            │      ViewModel (UI-состояние)│
            │  + HeartRateSensor (BLE)   │
            └─────────────┬──────────────┘
                          │ Flow
            ┌─────────────▼──────────────┐
            │      FitnessRepository      │  ← единая точка доступа к данным
            └─────────────┬──────────────┘
                          │
            ┌─────────────▼──────────────┐
            │  DAO × 4  (Room)  AppDatabase │  → SQLite (fitness.db)
            └────────────────────────────┘
```

- **UI** не знает о БД — работает только со `StateFlow` из ViewModel.
- **ViewModel** не знает о деталях Room/DAO — обращается только через `FitnessRepository`.
- **Repository** инкапсулирует все сущности, DAO и запросы.
- **BLE** инкапсулирован в `HeartRateSensor`; ViewModel подписывается на его `StateFlow`
  и сохраняет показания через Repository.

## Слои и компоненты

### 1. Application-слой (инициализация)
| Файл | Назначение |
|------|------------|
| `FitnessApp.kt` | `Application`. Обёртка DI вручную: лениво создаёт `AppDatabase`, `FitnessRepository`, `SettingsStorage`. Доступны как `fitnessApp.repository` / `settings`. |
| `MainActivity.kt` | `ComponentActivity`. `setContent { FitnessTheme { FitnessRoot() } }` + навигация. `FLAG_KEEP_SCREEN_ON` включается только на экранах тренировок (`KeepScreenOn`). |
| `AppViewModelProvider.kt` | Фабрика ViewModel. Через `initializer` расписывает создание каждого ViewModel, извлекая аргументы (`workoutId`, `restSeconds`) из `SavedStateHandle`. |

### 2. UI-слой (`ru.besuglovs.fitness.ui`)
- `screens/` — экраны-`@Composable`: `HomeScreen`, `WorkoutScreen`, `CircuitScreen`,
  `WalkScreen`, `GuidedWorkoutScreen`, `PlanListScreen`, `PlanEditScreen`,
  `WorkoutDetailScreen`, `HistoryScreen`, `ProgressScreen`, `SettingsScreen`,
  `ExerciseLibraryScreen`.
- `components/` — переиспользуемые Compose-компоненты: `LineChart.kt` (самодельный график),
  `HeartRateWidget.kt` (карточка пульсометра: подключить/отключить, текущий пульс, счётчик
  записанных показаний, диалог выбора датчика, кнопки «Забыть датчик»/«Найти другой»),
  `ZoneBoundaryEditor.kt` (интерактивная разметка зон пульса на графике: перетаскиваемые
  границы SLOW/FAST/SET/REST, привязка к подходам/интервалам), `WorkoutTypeBadge.kt`
  (бейдж типа тренировки: обычная/круговая/ходьба).
- `viewmodel/` — 12 ViewModel (см. ниже).
- `theme/` — тема `Theme.kt` (светлая/тёмная схемы Material 3, зелёно-оранжевая палитра).

**Навигация** построена на Navigation Compose. Основное окно — `Scaffold` с нижней панелью
вкладок: Главная, История, Прогресс, Настройки. Остальные маршруты (тренировка, круговая,
библиотека, детали) открываются поверх без нижней панели:

| Маршрут | Аргументы | Элемент |
|---------|-----------|---------|
| `home` | — | HomeScreen |
| `history` | — | HistoryScreen |
| `progress` | — | ProgressScreen |
| `settings` | — | SettingsScreen |
| `workout/{workoutId}?restSeconds=` | Long, Int(по умолч. 90) | WorkoutScreen |
| `circuit/{workoutId}?restSeconds=` | Long, Int(90) | CircuitScreen |
| `walk/{workoutId}` | Long | WalkScreen |
| `plans` | — | PlanListScreen |
| `plan/{planId}` | Long (0 — новый план) | PlanEditScreen |
| `guided/{workoutId}` | Long | GuidedWorkoutScreen |
| `library` | — | ExerciseLibraryScreen |
| `detail/{workoutId}` | Long | WorkoutDetailScreen |

Дефолт маршрута `restSeconds` (90 с) используется только когда параметр не передан
(например, при возобновлении сессии); при старте новой тренировки из `Home` подставляется
значение из настроек `SettingsStorage` (по умолч. 240 с).

### 3. Data-слой (`ru.besuglovs.fitness.data`)
**Сущности (таблицы):**
- `Exercise` — упражнение (id, name, muscleGroup, category, createdAt).
- `Workout` — тренировка (id, startTime, endTime?, notes, isCircuit, isWalk, isGuided, sessionJson?, pausedAt?).
  Поля `sessionJson`/`pausedAt` хранят состояние незавершённой тренировки для последующего возобновления;
  `isCircuit`/`isWalk`/`isGuided` различают режим тренировки (обычная/круговая/ходьба/по плану).
- `WorkoutExercise` — упражнение в рамках тренировки (id, workoutId FK→CASCADE, exerciseId, orderIndex).
- `SetEntry` — подход (id, workoutExerciseId FK→CASCADE, setNumber, weightKg?, reps?,
  restSeconds?, durationSeconds?, setStartTime?, avgHeartRate?, maxHeartRate?, doneAt).
  Поля `setStartTime`/`avgHeartRate`/`maxHeartRate` хранят пульсовые метрики подхода.
- `HeartRateSample` — показание пульса (id, workoutId FK→CASCADE, timestamp, bpm),
  индекс по `workoutId`.
- `WorkoutPlan` — шаблон тренировки (id, name, restSeconds, createdAt).
- `PlanExercise` — упражнение шаблона (id, planId FK→CASCADE, exerciseId, orderIndex,
  groupIndex — номер суперсета (0 — без суперсета), sets, reps, weightKg — резервные значения
  для старых планов), индекс по `planId`.
- `PlanSet` — плановый подход (id, planExerciseId FK→CASCADE, setNumber, reps, weightKg),
  индекс по `planExerciseId`; допускает разный вес и повторы по подходам.

Связи:
`Workout 1—N WorkoutExercise 1—N SetEntry`, причём `SetEntry` ссылается на библиотеку упражнений
через `WorkoutExercise.exerciseId → Exercise`. Показания пульса ссылаются на тренировку
(`HeartRateSample.workoutId → Workout`). `WorkoutPlan 1—N PlanExercise 1—N PlanSet`, удаление
шаблона каскадно удаляет его упражнения и подходы; завершённые тренировки от этого не зависят.

**DAO (×5):**
- `ExerciseDao` — CRUD упражнений (Flow + suspend «once»-варианты).
- `WorkoutDao` — создание/завершение/удаление тренировок; `saveSession()` для сохранения
  JSON незавершённой сессии; транзакционный `saveWorkoutWithSets()` для атомарного сохранения
  тренировки с упражнениями и подходами.
- `StatsDao` — агрегирующие запросы: прогрессия упражнения (макс. вес/повторения/объём),
  общий объём, количество тренировок/упражнений, сводки для истории.
- `HeartRateDao` — вставка и чтение показаний пульса (Flow + «once», по всем / по тренировке).
- `PlanDao` — CRUD шаблонов, их упражнений и плановых подходов; транзакционная замена состава плана.

**`Relations.kt`** — POJO-представления для Room-отношений:
`WorkoutWithDetails`, `WorkoutExerciseWithExercise`, `ProgressPoint`, `WorkoutSummary`, `ExerciseWithSets`,
`PlanWithExercises`, `PlanExerciseWithExercise` (включая `plannedSets`).

**`AppDatabase`** — `@Database(version = 13)`, ручной синглтон через `synchronized`,
`fallbackToDestructiveMigration`. Миграции:
- `2→3` — пересоздание таблицы `set_entries` с индексом;
- `3→4` — колонка `workouts.isCircuit`;
- `4→5` — колонка `set_entries.durationSeconds`;
- `5→6` — колонки `workouts.sessionJson`, `workouts.pausedAt`;
- `6→7` — таблица `heart_rate_samples` с индексом по `workoutId`;
- `7→8` — колонки `set_entries.setStartTime`, `set_entries.avgHeartRate`, `set_entries.maxHeartRate`.
- `8→9` — колонка `workouts.isWalk` (признак режима японской ходьбы).
- `9→10` — таблицы `workout_plans` / `plan_exercises` (шаблоны тренировок) и колонка
  `workouts.isGuided` (признак тренировки по плану).
- `10→11` — таблица `plan_sets` (плановые вес/повторы по каждому подходу).
- `11→12` — колонка `workout_plans.restSeconds` (целевой отдых плана).
- `12→13` — колонка `plan_exercises.groupIndex` (объединение упражнений в суперсеты).

**`FitnessRepository`** — единственная точка работы с данными: оборачивает все DAO,
предоставляет Flow и suspend-методы для упражнений, тренировок, статистики, пульса и экспорта.

### 4. BLE-слой (`ru.besuglovs.fitness.ble`)
- `HeartRateSensor` — клиент BLE-пульсометра H808S (COOSPO). Использует стандартный сервис
  Heart Rate (0x180D) и характеристику Heart Rate Measurement (0x2A37):
  - сканирование устройств (имя содержит «h808» или объявляет сервис 0x180D) с таймаутом 15 с
    в режиме `SCAN_MODE_BALANCED`;
    найденные кандидаты накапливаются в `StateFlow<List<ScannedDevice>>` (без дублей, с RSSI),
    авто-подключение по первому совпадению не выполняется — устройство выбирает пользователь;
  - быстрое переподключение к сохранённому MAC (`SharedPreferences`); MAC сохраняется только
    при успешном подключении (STATE_CONNECTED); при неудачном авто-подключении MAC очищается
    и запускается сканирование;
  - автоматическое переподключение при потере связи: до 3 попыток с интервалом 3 с;
  - `connect(address)` — подключение к выбранному устройству;
    `scanForDevices()`/`cancelScan()`/`forgetLastDevice()` — управление поиском и памятью;
  - запрос прав на выполнение сканирования начиная с Android 12 и прав на определение
    местоположения на более старых версиях;
  - разбор данных ЧСС (формат 8/16 бит по флагам характеристики); уведомления принимаются
    через новый колбэк `onCharacteristicChanged(gatt, characteristic, value)` на API 33+
    и через устаревший — на более ранних версиях; запись CCCD-дескриптора также разделена по версиям;
  - реактивная модель: `status`/`bpm`/`deviceName`/`discoveredDevices` как `StateFlow`,
    поток показаний `readings` как `SharedFlow`.

### 5. DI / Прочие
- `SettingsStorage.kt` — `SharedPreferences` (`fitness_settings`), хранит `defaultRestSeconds` (по умолч. 240).
- `util/` — `Formats.kt` (форматирование дат/времени/веса, 1ПМ по формуле Эпли),
  `ExportUtils.kt` (экспорт всего в JSON в Downloads через MediaStore, включая показания пульса;
  на API < 29 — с runtime-запросом `WRITE_EXTERNAL_STORAGE`).

## ViewModel («тонкие», держат UI-состояние в MutableStateFlow)

| ViewModel | Источники данных | Отвечает за |
|-----------|------------------|-------------|
| `HomeViewModel` | repository.workouts/count + settings | недавние тренировки, счётчики, незавершённая тренировка, создание тренировки |
| `WorkoutViewModel` | repository.exercises + HeartRateSensor | обычная тренировка: выбор упражнений, весов/повторов, таймеры подхода и отдыха с паузой, пульсометр, сохранение/возобновление сессии |
| `CircuitViewModel` | repository.exercises + HeartRateSensor | круговая тренировка: фазы `SETUP→EXERCISE→REP_ENTRY`, кольца, таймеры, пульсометр, сохранение/возобновление сессии |
| `HistoryViewModel` | repository.summaries | список завершённых тренировок, удаление |
| `WorkoutDetailViewModel` | repository.workoutDetails + heartRateSamples | детали одной тренировки; графики пульса по тренировке/подходам/кругам; вычисление отдыха между упражнениями |
| `ProgressViewModel` | repository.exercises/progression/maxWeight | графики прогресса по выбранному упражнению |
| `SettingsViewModel` | settings + repository (экспорт) | настройки отдыха, экспорт в JSON |
| `ExerciseLibraryViewModel` | repository.exercises | CRUD упражнений |
| `WalkViewModel` | repository + HeartRateSensor | японская ходьба: настройка скоростей/интервалов, фазы `SETUP→WALKING`, автопереключение SLOW/FAST, пауза, пульсометр, сохранение/возобновление сессии (интервалы в `sessionJson`) |
| `PlanListViewModel` | repository.plans/unfinished + settings | список шаблонов, запуск тренировки по плану (снимок плана в `sessionJson`, флаг `isGuided`) |
| `PlanEditViewModel` | repository.plans/exercises | создание и редактирование шаблона: название, отдых, упражнения, подходы (вес/повторы по каждому), суперсеты |
| `GuidedWorkoutViewModel` | `sessionJson` плана + HeartRateSensor | ведение по плану: шаги с чередованием суперсетов, фазы `READY→WORK→REST`, таймеры, правка веса/повторов стрелками, сохранение/возобновление |

State-реактивность строится на `MutableStateFlow` + `stateIn(WhileSubscribed(5000))`
и `flatMapLatest`/`combine` (ProgressViewModel). Показания таймеров реализованы через
`Job` + `delay(1000)` в `viewModelScope`.

**Пульс во время тренировки:** ViewModel подписывается на `readings` пульсометра, накапливает
`HeartRateSample` в памяти (уже сохранённые подгружаются из БД), а при завершении/выходе
сохраняет новые показания в БД. Средний/максимальный пульс подхода вычисляется по
временному интервалу `setStartTime..doneAt`.

**Сохранение незавершённой сессии:** `saveAndExit()` сериализует состояние ViewModel
(фаза, выбранные упражнения, веса/повторы, таймеры, завершённые подходы) в JSON
(функции-энкодеры в `SessionJson.kt`) и пишет его в `workouts.sessionJson` вместе с
`pausedAt`. При возобновлении состояние восстанавливается, а диалог предлагает засчитать
отсутствие как отдых.

**Тренировка по плану:** при старте `PlanListViewModel` делает снимок шаблона
(`GuidedSessionState` в `SessionJson.kt`, поле `mode = "guided"`) и сохраняет его в
`workouts.sessionJson`, поэтому правка или удаление шаблона не ломает идущую тренировку.
`GuidedWorkoutViewModel` строит плоскую последовательность шагов из упражнений и номеров
суперсетов (`groupIndex`): внутри группы подходы чередуются без отдыха, отдых начинается
после пары; для обычных упражнений отдых после каждого подхода. Восстанавливаются снимок,
фаза (`READY/WORK/REST`), таймеры, индекс шага и завершённые подходы. Завершение пишет
данные в обычные таблицы через `saveWorkoutWithSets(..., isGuided = true)`; JSON сессии
очищается. Старые сессии без поля `mode` читаются прежними ViewModel без изменений.

## Потоки данных (пример обычной тренировки)

1. `HomeViewModel.startWorkout()` → `repository.createWorkout()` → id новой незавершённой тренировки.
2. Навигация на `workout/{id}` → `WorkoutViewModel` создаётся через фабрику.
3. `WorkoutScreen` вызывает действия (выбрать упражнение → вес → старт подхода → повторы),
   параллельно `HeartRateWidget` подключает пульсометр.
4. `finishWorkout()` → собирает `List<ExerciseWithSets>` → `repository.saveWorkoutWithSets(...)`
   + сохранение накопленных показаний пульса.
5. `WorkoutDao.saveWorkoutWithSets` в одной транзакции завершает тренировку и пишет все связи/подходы.
6. `HistoryScreen` обновляется автоматически из `summaries (Flow)`; в `detail/{id}`
   показываются подходы, объём и графики пульса.

## Сборка

- Gradle 8.13 (wrapper) + Kotlin DSL + KSP для Room-компилятора.
- Плагины: AGP 8.9.1, Kotlin 2.1.0, Compose Compiler, KSP 2.1.0-1.0.29.
- Важные зависимости: Compose BOM 2024.12.01 (включая material-icons-extended),
  Navigation Compose 2.8.5, Room 2.6.1, lifecycle-viewmodel/runtime-compose 2.8.7,
  activity-compose 1.9.3, core-ktx 1.15.0.
- `minSdk 26`, `compileSdk 36`, `targetSdk 35`, JVM target 17.
- Release: `minifyEnabled = true` + ProGuard.

Сборка: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/`.

## Ключевые решения
- Ручная передача зависимостей через `FitnessApp` (без DI-фреймворка / Hilt).
- Room-отношения + транзакционный DAO для целостности вложенных данных.
- Четыре режима тренировки (обычный, круговой, японская ходьба и по плану) с общей моделью сохранения; режим различается флагами `Workout.isCircuit` / `Workout.isWalk` / `Workout.isGuided`.
- Шаблоны тренировок (`workout_plans` + `plan_exercises`) отделены от истории: при старте
  план копируется в `sessionJson`, поэтому изменения шаблона не влияют на идущую тренировку,
  а результаты пишутся в обычные `workout_exercises` / `set_entries`.
- Пульсометр через стандартный сервис Heart Rate (0x180D) — совместимо с широким кругом BLE-датчиков.
- Сохранение сессии в JSON-поле строки `workouts` вместо отдельных таблиц — простое
  возобновление незавершённой тренировки в исходном состоянии.
- Реактивность на Kotlin Flow/StateFlow без RxJava.
