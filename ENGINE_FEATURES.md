# StoryModEngine — Feature Checklist

Полная, проверенная по коду (не по памяти) инвентаризация всего, что реализовано в движке на момент этого коммита. Составлено параллельным аудитом всех пакетов `com.dimalab.storymodengine.*`.

---

## 1. Инфраструктура ядра

### Bootstrap
- [x] `EngineBootstrap.init(modEventBus)` — единая точка входа для мода-потребителя; жёстко упорядоченная инициализация всех подсистем (Concurrency → Content → Resources → Network → Capabilities → Events → Flow/Cinematic/Dialogue/Quest/Trigger/Scripting → client-only Particle registration)

### Auto-registration / content system (`common/content`, `api/content`)
- [x] `@AutoContent` — авто-регистрация `Item`/`Block`/`MobEffect`/`Fluid`/`FluidType`/`PaintingVariant`/`ParticleType` по статическому полю, без ручного `DeferredRegister`
- [x] `ContentDiscovery` — сканирование мода через Forge `ModFileScanData`
- [x] `ContentHolder<T>` — безопасное разрешение зарегистрированного инстанса (обходит краш "registry already frozen" при повторном обращении к конструктору)
- [x] Авто-расширители: каждый `Block` автоматически получает `BlockItem`; каждый `FluidType` — полный набор still/flowing fluid + `LiquidBlock` + `BucketItem`
- [x] `AutoFluidType` — авто-подключение клиентского рендеринга жидкости по конвенции путей текстур
- [x] `AutoParticle`/`AutoParticleRegistration` — авто-рендерер частиц по умолчанию для любого `@AutoContent`-частиц-типа

### Генерация ресурс-пака (`common/resource`)
- [x] `ResourcePacks` — инжектит синтетический client resource pack + server data pack через `AddPackFindersEvent`, приоритет ниже любых реальных файлов мода/пользователя
- [x] `AssetGenerator` — авто-генерация blockstate/model JSON, item model JSON, particle JSON, `lang/en_us.json` (title-case из snake_case) для всего `@AutoContent`
- [x] `DataGenerator` — авто-добавление `PaintingVariant` в тег `minecraft:placeable`

### Capabilities (`common/capabilities`, `api/capabilities`)
- [x] `@Capability(sync, audience)` — декларативная capability без касания Forge `Capability<T>`/`LazyOptional`/`AttachCapabilitiesEvent` напрямую
- [x] Автовывод владельца (`Entity`/`BlockEntity`/`Level`) по маркер-интерфейсу данных
- [x] `SyncAudience`: `AUTO`/`OWNER`/`TRACKING`
- [x] `CapabilityDiscovery` — авто-обнаружение через `ModFileScanData`
- [x] `Capabilities` facade — `get`/`markDirty`/`sync`
- [x] Единый глобальный `CapabilityRegistry` (учитывает, что Forge типизирует capability по сырому Java-типу)
- [x] `/sme captest ...` — демо-команда (`CapabilityTestCommand`), покрывает Entity/BlockEntity/Level

### Событийная шина (`common/event`, `api/event`) — полностью независима от Forge `IEventBus`
- [x] `EventBus` — приоритеты (`EventPriority`), отмена (`CancellableEvent`), dispatch по родительским типам/интерфейсам, изоляция ошибок слушателя
- [x] `Events` facade — глобальная шина
- [x] `EventListenerDiscovery` — авто-обнаружение статических `@SubscribeEvent`
- [x] `MinecraftEventBridge` — мост Forge-событий → движковые: `PlayerConnectedEvent`/`PlayerDisconnectedEvent`, `EntityKilledEvent`, `ItemCollectedEvent`, `EntityInteractionEvent`, `BlockInteractionEvent`
- [x] `/sme eventtest priority|parent|cancel|instance|exception|network` — демо-команды

### Сеть (`common/network`, `client/network`, `api/network`)
- [x] `@Packet` на `record` — авто-регистрация пакета (кодек генерируется рефлексией)
- [x] `ServerboundPacket`/`ClientboundPacket` — маркеры направления (Forge сам отклонит неверное)
- [x] `PacketHandler.handle(PacketContext)` — поведение прямо на record'е
- [x] `Network` facade — `sendToServer`/`sendToPlayer`/`sendToAll`/`sendToTracking`/`sendToTrackingAndSelf`
- [x] Универсальная сериализация: примитивы, enum, массивы, `List`/`Set`/`Map`/`Optional`, record'ы, POJO (по публичным полям), math-типы (`Transform` и т.п.)
- [x] `/sme nettest broadcast|sync|ping` — демо-команды

### Concurrency / Async (`common/concurrent`, `api/concurrent`)
- [x] `Async` facade — `cpu()/io()/scheduled()/main()`, `run`/`supply`, wall-clock scheduling (`delay`/`schedule`/`scheduleAtFixedRate`/`scheduleWithFixedDelay`), tick-scheduling (`nextTick`/`afterTicks`/`everyTick`), комбинаторы (`parallel`/`race`/`timeout`/`deadline`), `awaitEvent` (event-driven, не polling)
- [x] `AsyncTask<T>` — единая ручка: continuations с "continuation-executor rule", `thenMain`/`thenAsync`/`thenIo`, `onSuccess/onFailure/onCancel/onComplete`, кооперативная отмена (каскадируется на детей, никогда на родителя), `blockingGet` (с защитой от вызова на главном потоке)
- [x] `StateFlow<T>` — Kotlin-style, distinct-until-changed
- [x] `AsyncStats`/`AsyncDebug` — живая статистика по пулам, опциональная история завершённых задач
- [x] `/sme async list|info|stats|debug` — диагностика
- [x] `/sme async selftest` — 18 проверок (guard-условия, отмена, таймауты, tick-scheduling, parallel/race, интеграция с Flow, StateFlow)
- [x] `/sme async stresstest [count]` — до 10 000 задач, с частичной отменой на лету

### Математика (`common/math`, `client/math`, `api/math`)
- [x] `Easing` — полный Penner-набор (linear/quad/cubic/quart/quint/sine/expo/circ/back/elastic × in/out/in-out + bounce), `mirrored()`/`reversed()`
- [x] `Interpolator<T>`/`Interpolators` — float/double/угол (кратчайший путь)/vector2-4f/quaternion (slerp/nlerp)/ARGB-цвет/`Transform`/discrete-step
- [x] `Curve<T>`: `BezierCurve` (любая степень), `CatmullRomSpline` (uniform/centripetal/chordal), `ArcLengthTable` (константная скорость по дуге — для камер)
- [x] `Angles` — конверсия yaw/pitch ↔ `Quaternionf`, `lookAt`
- [x] `Transform` — неизменяемый translation+rotation+scale, конверсия в/из `com.mojang.math.Transformation`
- [x] `Geometry`/`Numbers` — ray-plane intersection, closest-point-on-segment, saturate, smootherstep
- [x] `/sme campath` — демо облёта по замкнутому Catmull-Rom сплайну
- [x] `/sme mathui` — клиентский демо-экран easing-кривых

### Multiblock (`common/multiblock`, `api/multiblock`)
- [x] `Multiblock.define(name).layer(...).where(...).build()` — многоуровневый паттерн с посимвольными матчерами
- [x] Матчеры: `block`, `state`, `tag`, `air`, `any`
- [x] Обнаружение с учётом всех 4 поворотов
- [x] `/sme multiblock build|check|clear` — демо

### Raycast (`common/raycast`, `client/raycast`)
- [x] `Raycast.from(...)` — флюентный билдер поверх `Level#clip`/`ProjectileUtil`
- [x] Режимы blocks/entities/any, фильтры блоков/сущностей, `hasLineOfSight`, `.all()` (все сущности вдоль луча)
- [x] Debug-визуализация частицами
- [x] `/sme raycast test|debug` — демо, `/sme raycast selftest` — 10 проверок

### Voxel / коллизия из модели (`common/voxel`)
- [x] `ModelShapes.load/get` — извлечение `VoxelShape` прямо из block-model JSON (AABB-элементы, цепочки `parent` до 8 уровней)
- [x] Кэш по id модели + повороту
- [x] `/sme voxel demo|test` — демо + проверки

### Логирование (`common/logging`, `api/logging`)
- [x] `EngineLog` — каналы, 6 уровней (trace/debug/info/success/warn/error), опциональная доставка в чат
- [x] Настраиваемый `ChatTemplate` (цвета/скобки/разделитель, полный RGB)
- [x] Глобальные рантайм-переключатели (chat on/off, уровень по умолчанию)
- [x] `/sme logtest` — демо всех возможностей

---

## 2. Модели / Рендер / Анимация (glTF/GLB)

### Импорт (`common/model/gltf`)
- [x] Полный парсинг GLB (magic/header/JSON/BIN chunks) и glTF (внешние файлы, `data:` URI, embedded-в-GLB)
- [x] Sparse accessors, CUBICSPLINE-сэмплеры анимаций (с фолбэком на LINEAR)
- [x] Полный PBR-импорт: baseColor, normal, metallicRoughness, occlusion, emissive (сырые байты + все scalar-факторы), alphaMode/alphaCutoff
- [x] Треугольники импортируются как настоящие треугольники (не degenerate quads)

### Материалы / PBR
- [x] `MaterialData` — стабильные id текстур (по id модели + индексу материала, не по счётчику загрузки)
- [x] `LabPbrConverter` — конверсия glTF PBR → LabPBR (`_n`/`_s` карты) для совместимости с Iris/Oculus
- [x] `PbrUniformBinder` — байндинг конвертированных карт по имени uniform'а (без допущений о фиксированном texture unit)
- [x] Фолбэк-освещение в собственном инстансированном шейдере (когда шейдерпак не активен) — Blinn-Phong-подобное приближение, металлы с ambient floor
- [x] AlphaCutoff бинаризуется на этапе загрузки текстуры — консистентен по всем 3 рендер-путям одновременно

### Физика / хитбоксы (`common/model/physics`)
- [x] `ModelBounds` — bind-pose AABB, `footprint()` (с исключением объявленных поддеревьев, напр. рук), `perNode()` (для live pose-aware culling)
- [x] `ModelPhysics` — работает и на клиенте, и на сервере (сервер читает модели напрямую из classpath jar'а)
- [x] `ModelVoxelizer` — растеризация треугольников в 16³ сетку, flood-fill заполнения, жадное слияние в минимум боксов → `VoxelShape`
- [x] Хитбокс сущности: одна коробка (ширина из footprint без рук, высота из bind pose, doorway-safe clamp); хитбокс блока: полный multi-box `VoxelShape` по силуэту меша

### Rig / алиасинг (`common/model/rig`)
- [x] `ModelRig.apply` — перестройка плоского (без иерархии) экспорта в реальное дерево по объявленным bone'ам
- [x] `ModelAliases.apply` — релейблинг уже существующих pivot-узлов под словарь движка (`HumanoidBones`) без перестройки дерева

### Render-path выбор
- [x] Два пути: `PIPELINE` (GPU-инстансинг) / `BATCHING` (CPU-immediate)
- [x] Эвристика по количеству/плотности примитивов (портирована из HollowEngine), с кэшем на модель
- [x] `.smemeta` `"forceRenderPath"` — ручной оверрайд (критично для моделей, которые носит толпа NPC)

### GPU-инстансинг (`client/model/gpu`)
- [x] `InstanceBatchCollector` — накопление submissions по идентичности `Primitive`, плоские растущие массивы (без аллокаций на инстанс), персистентность между кадрами с ленивым сбросом по штампу кадра
- [x] `InstanceFlush` — один `glDrawElementsInstanced` на группу примитивов, ручное воспроизведение uniform-population `_drawWithShader`
- [x] `InstancedShader` — кастомный шейдер (копия vanilla cutout + per-instance атрибуты)
- [x] `GpuSkinBuffers`/`GpuSkinProgram` — skinning через transform-feedback (joint-матрицы + morph-веса), финальная отрисовка через настоящий vanilla-шейдер
- [x] `BatchTangentBuffers`/`BatchTangentCollector` + 2 mixin'а — мост `at_tangent`-атрибута для BATCHING-пути (с защитой от переполнения после реального обнаруженного OOM)

### Animator (`client/model/animator`)
- [x] `AnimationLayer` — `ClipLayer` (проигрывание клипа, fade-out), `ProceduralLayer` (позиционирование bone'ов прямо из выражений), `ControllerLayer` (полноценный FSM: приоритетные переходы, crossfade, `ANY_STATE`)
- [x] `AnimatorPresets` — именованные пресеты; `standard_player` (локомоция + процедурный взгляд с коррекцией знака под конкретный риг)
- [x] `BoneMask` — ограничение слоя на подмножество костей
- [x] Собственный expression-язык: 4 уровня приоритета операторов, тернарник, математические функции (clamp/lerp/trig/pow/random/...), namespaces `query`/`variable`/`temp`/`data`
- [x] `QueryTable` — ~70 аксессоров над реальными полями сущности, включая специальные синхронизированные поля движка (`has_target`, `is_breaking_block`)

### **LOD по дистанции для анимации** (недавно добавлено)
- [x] `GltfModelLayer.shouldFullyPose` — полная частота в радиусе 16 блоков, каждый 2-й кадр (16-32), каждый 3-й (дальше); сдвиг по `entity.getId()`, чтобы толпа не замирала синхронно

### Блочные модели (`common/model/block`)
- [x] `ModelBlock`/`ModelBlockEntity` — размещаемые блоки с формой коллизии из модели, синк имени модели при появлении в трекинге

### Attachment-система (`common/model/attachment`)
- [x] `ModelAttachment` — "эта сущность носит эту glTF-модель", работает на **любой** сущности, не только NPC
- [x] `MaterialOverride`/`MaterialOverrides` — переопределение текстуры/скина по имени материала, на любую сущность
- [x] `/sme model attach|clear`, `/sme material set|setskin|reset|resetall` — debug-команды
- [x] `entity_set_material_texture/skin`, `entity_reset_material(s)` — script-команды

### Debug-инструментарий (`client/model/debug`)
- [x] `/sme model list|load|test|selftest|materials` — полный набор
- [x] `ModelSelfTest` — **83 проверки** в игре (парсинг, иерархия, delta-pose анимация, blending, PBR-конверсия, bounds/voxelization/rig)
- [x] `MaterialDebugDump` — дамп сконвертированных LabPBR-текстур на диск для визуальной проверки

### Props (`/sme prop spawn|place|info|clear`)
- [x] Спавн сущности-пропа или размещаемого блока-пропа из любой модели

---

## 3. NPC-фреймворк

### `NpcEntity`
- [x] Синхронизированные поля: модель, поведение, режим хитбокса, анимация+режим, ширина тела (авто или ручная), владелец скина, имя скрипта, has-target, is-breaking-block
- [x] Кастомные navigation/move/look controls
- [x] Авто-вывод размера из модели (высота с doorway-safe clamp, ширина по footprint)
- [x] Поведения: `HOSTILE`/`PASSIVE`/`STATIONARY`, с полной перестройкой набора голов
- [x] Режимы хитбокса: `PUSHABLE`/`SOLID`/`GHOST`
- [x] Постоянная персистентность (не деспавнится вдали)
- [x] Fake-player драйвер для реального ломания/постройки блоков через vanilla-физику
- [x] Авто-выхват/возврат боевого оружия при получении/потере цели

### AI-голы (`common/entity/ai`)
- [x] `NpcFollowGoal` — следование за игроком, адаптивный ре-патинг
- [x] `NpcCollectItemsGoal` — активный сбор предметов с резервированием (чтобы 2 NPC не сходились на одном стаке)
- [x] `NpcDestroyBlockGoal` — реальная физика ломания блока через fake-player, опциональная проверка инструмента
- [x] `NpcPlaceBlockGoal` — постройка блока тем, что реально в руке
- [x] `NpcLookAtGoal` — постоянное отслеживание ближайшей видимой сущности (замена vanilla 2%-вероятностного гола)
- [x] `NpcMeleeAttackGoal` — с реальным переключением спринта при погоне
- [x] `NpcRandomStrollGoal` — с защитой от конфликта со скриптовой навигацией
- [x] `SmoothGroundNavigation`/`NpcNodeEvaluator`/`NpcPathFinder`/`NpcNavigationGeometry` — собственная навигация (настоящий `canMoveDirectly`, диагональное срезание с учётом габаритов тела, штраф за прыжки)
- [x] `SmoothLookControl`/`SmoothMoveControl` — реальный pitch >40°, устранение зигзага при повороте тела

### Обобщённое поведение для любых сущностей (`common/entity/behavior`)
- [x] `GenericBehaviorSystem` — глобальный тик-скан, позволяет навесить follow/look-at на **любого** моба, не только NPC
- [x] `entity_follow_player`/`entity_stop_follow`/`entity_look_at_nearest`/`entity_stop_look_at`
- [x] `/sme entity follow|stopfollow|lookat|stoplookat`

### Поиск и данные сущностей
- [x] `find_nearest_entity`, `await_entity` — с биндингом результата в переменную (спец-случай компилятора)
- [x] `entity_set_data_string/int`, `entity_get_data_string/int`, `entity_get_or_set_data_string` — персистентное key-value хранилище на любой сущности, с выбором режима синка (never/owner/tracking)

### Script-команды NPC (`npc_*`, 31 команда)
- [x] Жизненный цикл: `npc_spawn`, `npc_spawn_as` (переиспользуемые шаблоны), `npc_despawn`
- [x] Движение: `npc_move_to`, `npc_follow_player`, `npc_stop_move`
- [x] Взгляд: `npc_look_at_player`, `npc_look_at_pos`, `npc_stop_look`
- [x] Идентичность: `npc_set_name`, `npc_set_attribute`
- [x] Телепорт: `npc_teleport`, `npc_teleport_rotated`, `npc_teleport_dimension`
- [x] Предметы: `npc_give_main_hand`, `npc_give_off_hand`, `npc_drop_item`
- [x] Блоки: `npc_destroy_block` (мгновенно), `npc_use_block` (рычаги/двери/кнопки), `npc_break_block` (реальная физика), `npc_place_block`
- [x] Бой: `npc_set_combat_weapon`, `npc_clear_combat_weapon`, `npc_set_target`, `npc_clear_target`
- [x] Подбор: `npc_set_pickup`, `npc_collect_items`, `npc_stop_collect`
- [x] Анимация: `npc_play_once`/`npc_play_freeze`/`npc_play_looped` (оверрайд поверх любого animation-контроллера), `npc_stop_animation`

### Debug-команды (`/sme npc ...`)
- [x] `spawn|spawnas|behavior|hitbox|animation|name|skin|width|sword|collect|stopcollect|breakblock|placeblock|give|weapon|info|clear`
- [x] `stresstest [count]` — спавн сетки стационарных NPC для профилирования рендера/анимации отдельно от AI-тика
- [x] `navselftest` — юнит-проверки навигационной математики
- [x] `pathdebug` (клиент) — визуализация пути

### Клиентский рендер (`client/entity`)
- [x] `NpcRenderer` — резолв модели через собственное поле или generic `ModelAttachment`, live pose-aware culling (не фиксированный хитбокс — атака может выходить за его пределы)
- [x] `NpcModelPreloader` — упреждающая асинхронная загрузка модели при первом появлении NPC в поле зрения клиента

---

## 4. Скриптинг `.sme`

### Пайплайн
- [x] `SmeLexer` → `SmeParser` → `SmeValidator` (5 проходов) → `SmeCompiler`
- [x] Hot-reload в dev-режиме (`WatchService`, debounce 300мс, без второго механизма перезагрузки — использует `/reload`)
- [x] Диагностика с кодами ошибок (`SME0xx`...`SME5xx`), восстановление после ошибки без падения всего файла

### Топ-уровневые объявления
- [x] `var` — глобальная или per-player (`player.` префикс) переменная
- [x] `dialogue "<id>" { ... }` — узлы, реплики, группы выбора с условиями
- [x] `quest "<id>" { ... }` — title/description/prerequisite/objective/reward
- [x] `trigger "<id>" { when ... [once|repeat] [persistent] run { ... } }`
- [x] `sequence [id] { ... }` — именованная или анонимная последовательность
- [x] `npc "<name>" { model/skin/displayName/attribute/behavior/pos/onInteract/onShiftInteract }`
- [x] `shop "<name>" { currency/item...price...count }`
- [x] `include "<path>"` — распознаётся, но намеренно не компилируется

### Условия триггеров
- [x] `when player enters "<zone>"`
- [x] `when time <tick>`
- [x] `when event <name>` (`player.join`, `player.leave`, `entity.kill`, `quest.completed`, расширяемо)

### Objective-виды квестов
- [x] `kill`, `collect`, `talk_to`, `interact`, `dialogue`, `quest`, `find_entity`

### Награды квестов
- [x] `item`, `xp`, `command`, `unlock_quest`

### Операторы тела
- [x] `set`, `var`, `if/elseif/else`, `wait <ticks|duration>`, `wait event`, `jump`, `call`, `return`, `end`, `start quest`, `start dialogue`/`dialogue`, `play cinematic`/`cinematic`, raycast-формы (`if raycast.entity|block|any`, полная форма с distance/filter)
- [x] Спец-компиляция suspend-команд внутри тела: `npc_move_to`, `npc_break_block`, `find_nearest_entity`, `await_entity`, `entity_get_data_*`, `wait_persistent`

### Выражения
- [x] `||`/`&&`/`!`, сравнения, знаковые числовые литералы, ссылки на переменные

### `@StoryCommand` — 40+ команд, обнаруживаются автоматически через `ModFileScanData`
- [x] `BuiltinStoryCommands`: `give`, `teleport`, `play_sound`, `spawn`, `set_block`
- [x] `ShopStoryCommands`: `open_shop`
- [x] `PersistentWaitCommands`: `wait_persistent`
- [x] Плюс все NPC/entity/material команды из разделов выше

### Реестры и персистентность
- [x] `ScriptingRegistryFacade`, `SmeSourceRegistry` (претензия на id между файлами), `ZoneRegistry`, `EventNameRegistry`
- [x] `StoryVariableStore` — per-player (`player.`-префикс) и per-level переменные через capability-систему

### Тест-инструментарий
- [x] `/sme script test` — pure-JVM прогон пайплайна + живой интеграционный тест диалога

---

## 5. Flow-движок (исполнительный субстрат для всего вышеперечисленного)

- [x] `Flow` — неизменяемое определение, `instantiate()` создаёт независимое дерево `Node` на каждый запуск
- [x] Узлы: `Action`, `Condition`, `Sequence`, `Selector`, `Parallel` (с настоящей отменой недо-завершённых сиблингов), `Branch`, `Choice` (внешний выбор), `Wait`, `EventWaiter` (push-based, не polling), `SubFlow`, `TaskAction` (многотиковые задачи), `PolicyNode` (FAIL/IGNORE/RETRY/FALLBACK), `Checkpoint`, `AsyncNode`
- [x] `FlowManager` — несколько параллельных Flow на игрока, персистентность на каждом переходе состояния, восстановление при заходе игрока
- [x] `Blackboard` — 4 области видимости (GLOBAL/FLOW/INSTANCE/NODE)
- [x] `/sme flow ...` — демо/тест-команды

---

## 6. Диалоговая система

- [x] `DialogueDefinition` — неизменяемое определение, компилируется в `Flow` один раз и переиспользуется между игроками
- [x] Реплики с speaker/portrait/emotion/voiceId/typewriter-reveal/режимом (NORMAL/THOUGHT/WHISPER/SHOUT/MUTTER)
- [x] Группы выбора с условиями (`when`), командами, переходами
- [x] `DialogueSystem` — один активный диалог на игрока, сервер-авторитативный выбор
- [x] JSON-загрузка из datapack (тот же билдер, что и `.sme`/Java)
- [x] Сеть: компактный `DialogueStepPacket` (без текста — клиент резолвит сам по идентичному реестру)
- [x] Клиент: немодальное HUD-окно (`DialogueWindow`, с подавлением конкурирующих vanilla-оверлеев) для реплик, модальный `DialogueScreen` для выбора
- [x] Настраиваемые стили (`DialogueStyle`) и layout (`DialogueLayout`) — 5 именованных пресетов по режиму

---

## 7. Система магазинов

- [x] `shop { currency ... item ... price ... count ... }` — декларация в `.sme`
- [x] `ShopSystem` — полностью stateless, каждая покупка ревалидируется против живого инвентаря (баланс клиента никогда не доверяется)
- [x] Реальный предмет как валюта (аналогично торговле с жителями)
- [x] `open_shop` — команда открытия
- [x] Клиент: `ShopScreen` — список товаров, детальная панель, степпер количества, индикация недостатка средств

---

## 8. Система квестов

- [x] `Quest.define(id)` — билдер с prerequisite/objective/branch/reward
- [x] 8 типов objective (см. раздел скриптинга)
- [x] Ветвление (`branch`) на условии
- [x] Персистентность прогресса через capability (синхронизируется на клиент для HUD-трекера)
- [x] JSON-загрузка из datapack
- [x] Клиент: `QuestToast` (уведомления), `QuestTrackerOverlay` (HUD)

---

## 9. Триггер-система

- [x] 3 вида: `LOCATION` (зона входа/выхода), `TIME` (точное время/окно), `EVENT` (любое событие движка)
- [x] Политики `once`/`repeat`, опционально `persistent` (переживает рестарт/переподключение)
- [x] Поллинг раз в 20 тиков для LOCATION/TIME, прямая подписка для EVENT
- [x] JSON-загрузчик для событий не найден — только Java/`.sme`

---

## 10. Синематики / Cutscenes

- [x] `CutsceneDefinition` — таймлайн шотов (позиция/ротация/FOV/roll по ключевым кадрам, look-at по точке или живому актёру)
- [x] Переходы между шотами: CUT/CROSSFADE/FADE
- [x] Треки актёров (позиция/ротация/видимость), опционально server-authoritative (реально двигает сущность)
- [x] Субтитры с fade-in/out, звуковые cue (спатиальные и нет), полноэкранные fade
- [x] `.trigger`/`.event`/`.action` — привязанные к тику колбэки (последние два — только Java, не JSON)
- [x] Маркеры + `SkipPolicy` (SKIPPABLE/NON_SKIPPABLE/SKIP_TO_END/SKIP_TO_MARKER)
- [x] JSON-загрузка из datapack (тот же билдер)
- [x] Сервер: чекпоинты каждые 20 тиков, восстановление при реконнекте, контроль воспроизведения (пауза/резюм/спид 0.01-8×/сик/скип)
- [x] Клиент: `CameraRig`, `CameraCollision` (втягивание камеры от геометрии), fade/subtitle/title-card оверлеи
- [x] `CameraRecorderCommands` — запись живого пролёта камеры в JSON без datapack
- [x] Title cards — отдельная полноэкранная система (не привязана к cutscene)

---

## Известные проблемы, найденные в ходе аудита (не фичи, но важно до коммита)

- [ ] **`ExampleEntity/`** — мёртвый scaffolding-код из туториала (`net.kaupenjoe.tutorialmod`), нигде не импортируется и не регистрируется. Рекомендация: удалить перед коммитом или явно исключить.
- [ ] **`STORY_SCRIPTING_DESIGN.md` устарел**: не документирует `npc`/`shop` декларации (обе полностью реализованы); указывает неверное имя тест-команды (`/storymodengine script test` вместо реального `/sme script test`).
- [ ] **`MODEL_SYSTEM_DESIGN.md` устарел**: всё ещё описывает "CPU skinning for v1" и "только baseColorTexture/baseColorFactor" как ограничения — оба давно превышены (GPU-скиннинг и полный PBR-пайплайн реализованы).
- [ ] Случайные файлы в корне репозитория (`Screenshot_91.png`, `Screenshot_92.png`, 4 PNG с испорченными temp-путями) — не часть проекта, исключить из коммита.
