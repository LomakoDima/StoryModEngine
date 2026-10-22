package com.dimalab.storymodengine.common.actor;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public enum ActorKind {

    LIGHT("light", "Свет", "settings", 0xFFF5D06B, List.of(
            ActorProp.integer("level", "Яркость", 15, 1, 15))),
    SOUND("sound", "Звук", "sound", 0xFFB58AF0, List.of(
            ActorProp.sound("sound", "Звук", "minecraft:ambient.cave"),
            ActorProp.decimal("volume", "Громкость", 1.0, 0.0, 4.0),
            ActorProp.decimal("pitch", "Тон", 1.0, 0.5, 2.0),
            ActorProp.decimal("range", "Дальность", 16.0, 1.0, 96.0),
            ActorProp.choice("mode", "Режим", "loop", List.of("loop", "interval")),
            ActorProp.decimal("interval", "Интервал, с", 5.0, 0.5, 300.0))),
    PARTICLE("particle", "Частицы", "shader", 0xFF8FB8FF, List.of(
            ActorProp.particle("particle", "Частица", "minecraft:flame"),
            ActorProp.decimal("rate", "В секунду", 10.0, 0.0, 400.0),
            ActorProp.decimal("spread", "Разброс", 0.3, 0.0, 16.0),
            ActorProp.decimal("speed", "Скорость", 0.02, 0.0, 2.0),
            ActorProp.decimal("range", "Дальность", 48.0, 4.0, 128.0))),
    ZONE("zone", "Зона", "objects", 0xFF6BD68A, shapeProps(List.of())),
    TRIGGER("trigger", "Триггер", "link", 0xFFE5534B, shapeProps(List.of(
            ActorProp.text("action", "Действие (.sme)", "play_sound \"minecraft:block.note_block.bell\""),
            ActorProp.bool("once", "Один раз на игрока", true),
            ActorProp.decimal("cooldown", "Перезарядка, с", 3.0, 0.0, 3600.0)))),
    WAYPOINT("waypoint", "Точка пути", "pin", 0xFFF0B84A, List.of(
            ActorProp.string("next", "Следующая точка", ""))),
    CAMERA("camera", "Камера", "camera", 0xFF5B9BF0, List.of(
            ActorProp.decimal("fov", "Угол обзора", 70.0, 10.0, 140.0))),
    VFX("vfx", "VFX", "star_filled", 0xFFFF8FD8, List.of(
            ActorProp.vfx("effect", "Эффект", "storymodengine:sparks"),
            ActorProp.bool("enabled", "Включён", true),
            ActorProp.choice("mode", "Режим", "always", List.of("always", "interval", "script")),
            ActorProp.decimal("interval", "Интервал, с", 3.0, 0.2, 600.0),
            ActorProp.decimal("range", "Дальность", 96.0, 8.0, 256.0),
            ActorProp.params("params", "Параметры эффекта"))),
    VIDEO("video", "Видео-экран", "video", 0xFF6BC4F0, List.of(
            ActorProp.video("video", "Видео", ""),
            ActorProp.decimal("width", "Ширина", 4.0, 0.25, 64.0),
            ActorProp.decimal("height", "Высота (0 — по видео)", 0.0, 0.0, 64.0),
            ActorProp.choice("state", "Состояние", "playing", List.of("playing", "paused", "stopped")),
            ActorProp.bool("loop", "Повтор", true),
            ActorProp.decimal("volume", "Громкость", 1.0, 0.0, 1.0),
            ActorProp.decimal("range", "Дальность", 32.0, 2.0, 160.0),
            ActorProp.bool("emissive", "Светится", true),
            ActorProp.bool("doubleSided", "Двусторонний", false),
            ActorProp.decimal("pausedAt", "Позиция паузы, с", 0.0, 0.0, 86400.0),
            ActorProp.decimal("startedAt", "Старт по игровому времени, тик", 0.0, 0.0, 9.0E15)));

    private final String id;
    private final String title;
    private final String icon;
    private final int color;
    private final List<ActorProp> props;

    ActorKind(String id, String title, String icon, int color, List<ActorProp> props) {
        this.id = id;
        this.title = title;
        this.icon = icon;
        this.color = color;
        this.props = props;
    }

    private static List<ActorProp> shapeProps(List<ActorProp> extra) {
        List<ActorProp> list = new ArrayList<>();
        list.add(ActorProp.choice("shape", "Форма", "box", List.of("box", "sphere")));
        list.add(ActorProp.decimal("radius", "Радиус", 4.0, 0.5, 128.0));
        list.add(ActorProp.decimal("sizeX", "Размер X", 6.0, 0.5, 256.0));
        list.add(ActorProp.decimal("sizeY", "Размер Y", 4.0, 0.5, 256.0));
        list.add(ActorProp.decimal("sizeZ", "Размер Z", 6.0, 0.5, 256.0));
        list.add(ActorProp.bool("texture", "Текстура объёма", true));
        list.addAll(extra);
        return List.copyOf(list);
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String icon() {
        return icon;
    }

    public int color() {
        return color;
    }

    public List<ActorProp> props() {
        return props;
    }

    public boolean hasShape() {
        return this == ZONE || this == TRIGGER;
    }

    public boolean isNamedPoint() {
        return this == ZONE || this == TRIGGER || this == WAYPOINT || this == CAMERA || this == VFX;
    }

    public CompoundTag defaults() {
        CompoundTag tag = new CompoundTag();
        for (ActorProp prop : props) {
            prop.writeDefault(tag);
        }
        return tag;
    }

    public CompoundTag sanitize(CompoundTag source) {
        CompoundTag tag = new CompoundTag();
        for (ActorProp prop : props) {
            prop.sanitize(source, tag);
        }
        return tag;
    }

    public Map<String, CompoundTag> presets() {
        Map<String, CompoundTag> presets = new LinkedHashMap<>();
        switch (this) {
            case LIGHT -> {
                for (int level : new int[]{15, 10, 5}) {
                    CompoundTag tag = defaults();
                    tag.putInt("level", level);
                    presets.put(String.valueOf(level), tag);
                }
            }
            case PARTICLE -> {
                for (String particle : List.of("flame", "smoke", "campfire_cosy_smoke", "portal", "end_rod", "happy_villager", "dripping_water", "soul_fire_flame", "enchant", "snowflake")) {
                    CompoundTag tag = defaults();
                    tag.putString("particle", "minecraft:" + particle);
                    presets.put(particle, tag);
                }
            }
            case SOUND -> {
                Map<String, String> sounds = new LinkedHashMap<>();
                sounds.put("cave", "minecraft:ambient.cave");
                sounds.put("fire", "minecraft:block.fire.ambient");
                sounds.put("campfire", "minecraft:block.campfire.crackle");
                sounds.put("water", "minecraft:block.water.ambient");
                sounds.put("portal", "minecraft:block.portal.ambient");
                sounds.put("rain", "minecraft:weather.rain");
                for (Map.Entry<String, String> entry : sounds.entrySet()) {
                    CompoundTag tag = defaults();
                    tag.putString("sound", entry.getValue());
                    if (entry.getKey().equals("cave")) {
                        tag.putString("mode", "interval");
                        tag.putDouble("interval", 20.0);
                    }
                    presets.put(entry.getKey(), tag);
                }
            }
            default -> presets.put("default", defaults());
        }
        return presets;
    }

    public static ActorKind byId(String id) {
        for (ActorKind kind : values()) {
            if (kind.id.equals(id)) {
                return kind;
            }
        }
        return null;
    }
}
