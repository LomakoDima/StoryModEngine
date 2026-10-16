package com.dimalab.storymodengine.client.editor.props

import com.dimalab.storymodengine.client.editor.EditorSceneState
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.definition.ParamKind
import com.dimalab.storymodengine.common.actor.ActorKind
import com.dimalab.storymodengine.common.actor.ActorProp
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.editor.scene.EditorEntityFieldPacket
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.model.ModelRegistry
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.Locale

private const val OBJECT = "Объект"
private const val TRANSFORM = "Трансформация"
private const val NPC = "NPC"
private const val MODEL = "Модель"
private const val ACTOR = "Актёр"
private const val EFFECT = "Параметры эффекта"

object EntityProperties : SmePropertySource {

    override fun properties(targets: List<Any>): List<SmeProperty> {
        val entities = targets.filterIsInstance<Entity>().filter { it !is Player }
        if (entities.isEmpty()) return emptyList()
        val out = ArrayList<SmeProperty>()
        for (entity in entities) {
            out += identity(entity)
            out += transform(entity)
            if (entity is NpcEntity) out += npc(entity)
            if (entity is ModelEntity) out += model(entity)
            if (entity is SmeActorEntity) out += actor(entity)
        }
        return out
    }

    private fun editable(): Boolean = EditorWorldOps.canEdit()

    private fun modelOptions(): List<SmeOption> = ModelRegistry.knownIds()
        .map { it.path.substringAfterLast('/').removeSuffix(".gltf").removeSuffix(".glb") }
        .distinct()
        .sorted()
        .map { SmeOption(it, it) }

    private fun identity(entity: Entity): List<SmeProperty> {
        val options = listOf(SmeOption("", "Без папки")) + EditorSceneState.folderNames().sorted().map { SmeOption(it, it) }
        return listOf(
            SmeProperty(
                id = "object.name",
                label = "Имя",
                category = OBJECT,
                kind = SmePropertyKind.TEXT,
                placeholder = "Без имени",
                get = { com.dimalab.storymodengine.client.editor.panels.outlinerName(entity) },
                set = if (editable()) ({ value -> EditorWorldOps.rename(entity, value?.toString().orEmpty()) }) else null,
            ),
            SmeProperty(
                id = "object.type",
                label = "Тип",
                category = OBJECT,
                kind = SmePropertyKind.LABEL,
                get = { EntityType.getKey(entity.type).toString() },
            ),
            SmeProperty(
                id = "object.id",
                label = "ID",
                category = OBJECT,
                kind = SmePropertyKind.LABEL,
                get = { entity.id.toString() },
            ),
            SmeProperty(
                id = "object.uuid",
                label = "UUID",
                category = OBJECT,
                kind = SmePropertyKind.LABEL,
                advanced = true,
                get = { entity.uuid.toString() },
            ),
            SmeProperty(
                id = "object.folder",
                label = "Папка",
                category = OBJECT,
                kind = SmePropertyKind.CHOICE,
                options = options,
                get = { EditorSceneState.folderOf(entity).orEmpty() },
                set = { value -> EditorSceneState.setFolder(entity, value?.toString()?.ifBlank { null }) },
                default = { "" },
            ),
            SmeProperty(
                id = "object.visible",
                label = "Видим",
                category = OBJECT,
                kind = SmePropertyKind.BOOL,
                get = { !EditorSceneState.isHidden(entity) },
                set = { value -> EditorSceneState.setHidden(entity, value != true) },
                default = { true },
            ),
            SmeProperty(
                id = "object.locked",
                label = "Заблокирован",
                category = OBJECT,
                kind = SmePropertyKind.BOOL,
                get = { EditorSceneState.isLocked(entity) },
                set = { value -> EditorSceneState.setLocked(entity, value == true) },
                default = { false },
            ),
        )
    }

    private fun transform(entity: Entity): List<SmeProperty> {
        val prop = entity as? ModelEntity
        val actor = entity as? SmeActorEntity
        val canEdit = editable()
        val rows = ArrayList<SmeProperty>()
        rows += SmeProperty(
            id = "transform.position",
            label = "Позиция",
            category = TRANSFORM,
            kind = SmePropertyKind.VECTOR3,
            axes = SmeProperty.xyz(),
            decimals = 2,
            get = { doubleArrayOf(entity.x, entity.y, entity.z) },
            set = if (canEdit) ({ value ->
                (value as? DoubleArray)?.let { writeTransform(entity, Vec3(it[0], it[1], it[2]), null, null) }
            }) else null,
        )
        if (prop != null) {
            rows += SmeProperty(
                id = "transform.rotation",
                label = "Поворот",
                category = TRANSFORM,
                kind = SmePropertyKind.VECTOR3,
                axes = SmeProperty.xyz(),
                decimals = 1,
                get = {
                    val euler = prop.modelRotation().getEulerAnglesYXZ(Vector3f())
                    doubleArrayOf(
                        Math.toDegrees(euler.x.toDouble()),
                        Math.toDegrees(euler.y.toDouble()),
                        Math.toDegrees(euler.z.toDouble()),
                    )
                },
                set = if (canEdit) ({ value ->
                    (value as? DoubleArray)?.let { writeTransform(entity, null, it, null) }
                }) else null,
                default = { doubleArrayOf(0.0, 0.0, 0.0) },
            )
            rows += SmeProperty(
                id = "transform.scale",
                label = "Масштаб",
                category = TRANSFORM,
                kind = SmePropertyKind.VECTOR3,
                axes = SmeProperty.xyz(),
                decimals = 2,
                uniformLock = true,
                min = ModelEntity.MIN_SCALE.toDouble(),
                max = ModelEntity.MAX_SCALE.toDouble(),
                get = {
                    val scale = prop.modelScale()
                    doubleArrayOf(scale.x().toDouble(), scale.y().toDouble(), scale.z().toDouble())
                },
                set = if (canEdit) ({ value ->
                    (value as? DoubleArray)?.let { writeTransform(entity, null, null, it) }
                }) else null,
                default = { doubleArrayOf(1.0, 1.0, 1.0) },
            )
        } else {
            val camera = actor?.kind() == ActorKind.CAMERA
            rows += SmeProperty(
                id = "transform.rotation",
                label = "Поворот",
                category = TRANSFORM,
                kind = SmePropertyKind.VECTOR3,
                axes = SmeProperty.xyz(enabledX = camera, enabledY = true, enabledZ = false),
                decimals = 1,
                tooltip = if (camera) null else "У этого объекта есть только рыскание",
                get = { doubleArrayOf(entity.xRot.toDouble(), entity.yRot.toDouble(), 0.0) },
                set = if (canEdit) ({ value ->
                    (value as? DoubleArray)?.let { writeTransform(entity, null, it, null) }
                }) else null,
                default = { doubleArrayOf(0.0, 0.0, 0.0) },
            )
            rows += SmeProperty(
                id = "transform.scale",
                label = "Масштаб",
                category = TRANSFORM,
                kind = SmePropertyKind.VECTOR3,
                axes = SmeProperty.xyz(enabledX = false, enabledY = false, enabledZ = false),
                decimals = 2,
                readOnly = true,
                tooltip = "Этот тип объекта не поддерживает масштаб",
                get = { doubleArrayOf(1.0, 1.0, 1.0) },
            )
        }
        return rows
    }

    private fun writeTransform(entity: Entity, position: Vec3?, rotation: DoubleArray?, scale: DoubleArray?) {
        val target = position ?: entity.position()
        if (entity is ModelEntity) {
            val euler = entity.modelRotation().getEulerAnglesYXZ(Vector3f())
            val degrees = rotation ?: doubleArrayOf(
                Math.toDegrees(euler.x.toDouble()),
                Math.toDegrees(euler.y.toDouble()),
                Math.toDegrees(euler.z.toDouble()),
            )
            val quaternion = Quaternionf().rotationYXZ(
                Math.toRadians(degrees[1]).toFloat(),
                Math.toRadians(degrees[0]).toFloat(),
                Math.toRadians(degrees[2]).toFloat(),
            )
            val current = entity.modelScale()
            val values = scale ?: doubleArrayOf(current.x().toDouble(), current.y().toDouble(), current.z().toDouble())
            val clamped = Vector3f(
                values[0].toFloat().coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE),
                values[1].toFloat().coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE),
                values[2].toFloat().coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE),
            )
            EditorWorldOps.setPropTransform(entity, target, quaternion, clamped)
            return
        }
        val pitch = rotation?.get(0)?.toFloat() ?: entity.xRot
        val yaw = rotation?.get(1)?.toFloat() ?: entity.yRot
        if (entity is SmeActorEntity) {
            EditorWorldOps.setActorTransform(entity, target, yaw, pitch)
        } else {
            EditorWorldOps.moveEntity(entity, target, yaw)
        }
    }

    private fun npc(entity: NpcEntity): List<SmeProperty> {
        val canEdit = editable()
        val template = entity.templateId()
        return listOf(
            SmeProperty(
                id = "npc.editor",
                label = "NPC-редактор",
                category = NPC,
                kind = SmePropertyKind.ACTION,
                placeholder = "Открыть",
                tooltip = "Все настройки этого NPC: внешность, ИИ, экипировка, взаимодействие",
                action = { com.dimalab.storymodengine.client.editor.assetedit.docs.NpcInstanceDocument.open(entity) },
            ),
            SmeProperty(
                id = "npc.template",
                label = "Шаблон",
                category = NPC,
                kind = SmePropertyKind.ACTION,
                placeholder = template?.toString() ?: "нет",
                tooltip = "Открыть шаблон NPC",
                readOnly = template == null,
                action = {
                    template?.let {
                        com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.openEditor(
                            com.dimalab.storymodengine.client.editor.assetedit.docs.NpcTemplateDocument.entry(it),
                        )
                    }
                },
            ),
            SmeProperty(
                id = "npc.model",
                label = "Модель",
                category = NPC,
                kind = SmePropertyKind.MODEL,
                options = modelOptions(),
                get = { entity.modelName() },
                set = if (canEdit) ({ value -> field(entity, "npc.model", value?.toString().orEmpty(), 0.0) }) else null,
            ),
            SmeProperty(
                id = "npc.skin",
                label = "Скин",
                category = NPC,
                kind = SmePropertyKind.TEXT,
                placeholder = "Ник или UUID",
                get = { entity.skinOwner() },
                set = if (canEdit) ({ value -> field(entity, "npc.skin", value?.toString().orEmpty(), 0.0) }) else null,
            ),
            SmeProperty(
                id = "npc.script",
                label = "Имя скрипта",
                category = NPC,
                kind = SmePropertyKind.LABEL,
                get = { entity.scriptName() },
            ),
            SmeProperty(
                id = "npc.health",
                label = "Здоровье",
                category = NPC,
                kind = SmePropertyKind.NUMBER,
                decimals = 1,
                min = 0.0,
                get = { entity.health.toDouble() },
                set = if (canEdit) ({ value -> field(entity, "npc.health", "", value as? Double ?: 0.0) }) else null,
            ),
            SmeProperty(
                id = "npc.width",
                label = "Ширина тела",
                category = NPC,
                kind = SmePropertyKind.NUMBER,
                decimals = 2,
                min = -1.0,
                max = 4.0,
                advanced = true,
                tooltip = "−1 — вычислять по модели",
                get = { entity.bodyWidth().toDouble() },
                set = if (canEdit) ({ value -> field(entity, "npc.width", "", value as? Double ?: -1.0) }) else null,
                default = { NpcEntity.AUTO_BODY_WIDTH.toDouble() },
            ),
        )
    }

    private fun model(entity: ModelEntity): List<SmeProperty> {
        val canEdit = editable()
        return listOf(
            SmeProperty(
                id = "model.name",
                label = "Модель",
                category = MODEL,
                kind = SmePropertyKind.MODEL,
                options = modelOptions(),
                get = { entity.modelName() },
                set = if (canEdit) ({ value -> field(entity, "prop.model", value?.toString().orEmpty(), 0.0) }) else null,
            ),
            SmeProperty(
                id = "model.bounds",
                label = "Габариты",
                category = MODEL,
                kind = SmePropertyKind.LABEL,
                get = {
                    val bounds = ModelPhysics.bounds(entity.modelName())
                    String.format(Locale.ROOT, "%.2f × %.2f × %.2f", bounds.sizeX(), bounds.sizeY(), bounds.sizeZ())
                },
            ),
        )
    }

    private fun actor(entity: SmeActorEntity): List<SmeProperty> {
        val kind = entity.kind()
        val canEdit = editable()
        val rows = ArrayList<SmeProperty>()
        rows += SmeProperty(
            id = "actor.kind",
            label = "Вид",
            category = ACTOR,
            kind = SmePropertyKind.LABEL,
            get = { kind.title() },
        )
        for (prop in kind.props()) {
            val key = prop.key()
            val commit: (CompoundTag.() -> Unit) -> Unit = { block ->
                val props = entity.props().copy()
                props.block()
                EditorWorldOps.setActorProps(entity, props)
            }
            if (prop.type() == ActorProp.Type.PARAMS) {
                rows += effectParams(entity, prop, canEdit, commit)
                continue
            }
            val id = "actor.$key"
            rows += when (prop.type()) {
                ActorProp.Type.INT -> SmeProperty(
                    id, prop.label(), ACTOR, SmePropertyKind.NUMBER, decimals = 0,
                    min = prop.min(), max = prop.max(),
                    get = { entity.props().getInt(key).toDouble() },
                    set = if (canEdit) ({ value -> commit { putInt(key, (value as? Double ?: 0.0).toInt()) } }) else null,
                    default = { (prop.defaultValue() as? Number)?.toDouble() ?: 0.0 },
                )
                ActorProp.Type.FLOAT -> SmeProperty(
                    id, prop.label(), ACTOR, SmePropertyKind.NUMBER, decimals = 2,
                    min = prop.min(), max = prop.max(),
                    get = { entity.props().getDouble(key) },
                    set = if (canEdit) ({ value -> commit { putDouble(key, value as? Double ?: 0.0) } }) else null,
                    default = { (prop.defaultValue() as? Number)?.toDouble() ?: 0.0 },
                )
                ActorProp.Type.BOOL -> SmeProperty(
                    id, prop.label(), ACTOR, SmePropertyKind.BOOL,
                    get = { entity.props().getBoolean(key) },
                    set = if (canEdit) ({ value -> commit { putBoolean(key, value == true) } }) else null,
                    default = { prop.defaultValue() as? Boolean ?: false },
                )
                ActorProp.Type.CHOICE -> SmeProperty(
                    id, prop.label(), ACTOR, SmePropertyKind.CHOICE,
                    options = prop.choices().map { SmeOption(it, it) },
                    get = { entity.props().getString(key) },
                    set = if (canEdit) ({ value -> commit { putString(key, value?.toString().orEmpty()) } }) else null,
                    default = { prop.defaultValue()?.toString().orEmpty() },
                )
                ActorProp.Type.VIDEO -> SmeProperty(
                    id, prop.label(), ACTOR, SmePropertyKind.CHOICE,
                    options = listOf(SmeOption("", "—")) + com.dimalab.storymodengine.client.video.VideoSources.assetIds().map { SmeOption(it.toString(), it.path.removePrefix("videos/")) },
                    get = { entity.props().getString(key) },
                    set = if (canEdit) ({ value -> commit { putString(key, value?.toString().orEmpty()) } }) else null,
                    default = { prop.defaultValue()?.toString().orEmpty() },
                )
                ActorProp.Type.VFX -> SmeProperty(
                    id, prop.label(), ACTOR, SmePropertyKind.VFX,
                    options = VfxRegistry.ids().map { SmeOption(it.toString(), it.toString()) }.sortedBy { it.label },
                    get = { entity.props().getString(key) },
                    set = if (canEdit) ({ value -> commit { putString(key, value?.toString().orEmpty()) } }) else null,
                    default = { prop.defaultValue()?.toString().orEmpty() },
                )
                else -> SmeProperty(
                    id, prop.label(), ACTOR,
                    if (prop.type() == ActorProp.Type.TEXT) SmePropertyKind.TEXT else SmePropertyKind.TEXT,
                    get = { entity.props().getString(key) },
                    set = if (canEdit) ({ value -> commit { putString(key, value?.toString().orEmpty()) } }) else null,
                    default = { prop.defaultValue()?.toString().orEmpty() },
                )
            }
        }
        return rows
    }

    private fun effectParams(
        entity: SmeActorEntity,
        prop: ActorProp,
        canEdit: Boolean,
        commit: (CompoundTag.() -> Unit) -> Unit,
    ): List<SmeProperty> {
        val key = prop.key()
        val effect = entity.props().getString("effect")
        val compiled = ResourceLocation.tryParse(effect)?.let { VfxRegistry.get(it) } ?: return emptyList()
        val table = compiled.params
        val rows = ArrayList<SmeProperty>()
        for (index in table.names.indices) {
            val name = table.names[index]
            val slot = table.slots[index]
            val color = table.kinds[index] == ParamKind.COLOR
            fun write(value: Double?) = commit {
                val params = getCompound(key)
                if (value == null) params.remove(name) else params.putDouble(name, value)
                put(key, params)
            }
            rows += if (color) {
                SmeProperty(
                    id = "effect.$name",
                    label = name,
                    category = EFFECT,
                    kind = SmePropertyKind.COLOR,
                    get = {
                        val values = entity.props().getCompound(key)
                        if (values.contains(name)) values.getDouble(name).toLong().toInt() else defaultColor(table.defaults, slot)
                    },
                    set = if (canEdit) ({ value -> write((value as? Int ?: 0).toLong().toDouble()) }) else null,
                    default = { defaultColor(table.defaults, slot) },
                )
            } else {
                SmeProperty(
                    id = "effect.$name",
                    label = name,
                    category = EFFECT,
                    kind = SmePropertyKind.NUMBER,
                    decimals = 2,
                    get = {
                        val values = entity.props().getCompound(key)
                        if (values.contains(name)) values.getDouble(name) else table.defaults[slot].toDouble()
                    },
                    set = if (canEdit) ({ value -> write(value as? Double ?: 0.0) }) else null,
                    default = { table.defaults[slot].toDouble() },
                )
            }
        }
        return rows
    }

    private fun defaultColor(defaults: FloatArray, slot: Int): Int {
        fun channel(value: Float) = (value.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        return (channel(defaults[slot + 3]) shl 24) or (channel(defaults[slot]) shl 16) or
            (channel(defaults[slot + 1]) shl 8) or channel(defaults[slot + 2])
    }

    private fun field(entity: Entity, name: String, text: String, number: Double) {
        Network.sendToServer(EditorEntityFieldPacket(entity.uuid, name, text, number))
    }
}
