package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.google.gson.JsonObject
import com.google.gson.JsonParser

class VfxTemplate(val id: String, val title: String, val icon: String, val source: String) {
    fun build(): JsonObject = JsonParser.parseString(source).asJsonObject
}

object VfxTemplates {

    private const val EMPTY = """
{
  "parameters": {"intensity": 1.0, "color": "#FFFFFF"},
  "cull": {"distance": 64},
  "max": 1000,
  "emitters": [
    {
      "name": "main", "loop": true, "duration": 1.0, "max": 200,
      "spawn": {"rate": "=30 * ${'$'}intensity"},
      "shape": {"type": "sphere", "radius": 0.3},
      "init": {"lifetime": [0.6, 1.2], "velocity": {"direction": "up", "cone": 25, "speed": [0.5, 1.5]}, "size": [0.1, 0.2], "color": "${'$'}color"},
      "modules": [{"type": "alpha_over_life", "curve": [[0, 0], [0.15, 1], [1, 0]]}],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/soft_glow", "blend": "additive", "emissive": true}
    }
  ]
}
"""

    private const val FIRE = """
{
  "parameters": {"intensity": 1.0, "color": "#FF7A2A"},
  "cull": {"distance": 64},
  "max": 1200,
  "emitters": [
    {
      "name": "flame", "loop": true, "duration": 1.0, "max": 300,
      "spawn": {"rate": "=60 * ${'$'}intensity"},
      "shape": {"type": "circle", "radius": 0.3},
      "init": {"lifetime": [0.4, 0.8], "velocity": {"direction": "up", "cone": 14, "speed": [0.8, 1.6]}, "size": [0.25, 0.45], "rotation": [0, 360], "color": "${'$'}color"},
      "modules": [
        {"type": "drag", "amount": 1.8},
        {"type": "acceleration", "value": [0, 1.6, 0]},
        {"type": "size_over_life", "curve": [[0, 0.6], [0.3, 1], [1, 0.2]]},
        {"type": "color_over_life", "gradient": [[0, "#FFE9A0"], [0.4, "#FF7A2A"], [1, "#401010"]]},
        {"type": "alpha_over_life", "curve": [[0, 0], [0.1, 1], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/flame", "blend": "additive", "emissive": true, "flipbook": [4, 4], "fps": 16, "random_start": true}
    },
    {
      "name": "embers", "loop": true, "duration": 1.0, "max": 120,
      "spawn": {"rate": "=18 * ${'$'}intensity"},
      "shape": {"type": "circle", "radius": 0.25},
      "init": {"lifetime": [0.8, 1.6], "velocity": {"direction": "up", "cone": 35, "speed": [1.2, 2.4]}, "size": [0.03, 0.06], "color": "#FFC070"},
      "modules": [
        {"type": "noise", "strength": 1.2, "frequency": 1.0, "speed": 1.0},
        {"type": "alpha_over_life", "curve": [[0, 1], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/mote", "blend": "additive", "emissive": true}
    }
  ]
}
"""

    private const val SMOKE = """
{
  "parameters": {"intensity": 1.0, "color": "#4A4A52"},
  "cull": {"distance": 96},
  "max": 800,
  "emitters": [
    {
      "name": "smoke", "loop": true, "duration": 1.0, "max": 300,
      "spawn": {"rate": "=22 * ${'$'}intensity"},
      "shape": {"type": "circle", "radius": 0.4},
      "init": {"lifetime": [2.0, 3.5], "velocity": {"direction": "up", "cone": 18, "speed": [0.5, 1.0]}, "size": [0.6, 1.0], "rotation": [0, 360], "color": "${'$'}color", "alpha": 0.5},
      "modules": [
        {"type": "world_wind", "strength": 1.0, "turbulence": 0.3, "response": 1.0},
        {"type": "size_over_life", "curve": [[0, 0.5], [1, 2.4]]},
        {"type": "alpha_over_life", "curve": [[0, 0], [0.2, 1], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/smoke", "blend": "alpha", "flipbook": [4, 4], "fps": 3, "random_start": true}
    }
  ]
}
"""

    private const val SPARKS = """
{
  "parameters": {"intensity": 1.0, "color": "#FFD08A"},
  "cull": {"distance": 64},
  "max": 600,
  "emitters": [
    {
      "name": "sparks", "duration": 0.2, "max": 300,
      "spawn": {"bursts": [{"time": 0, "count": "=60 * ${'$'}intensity"}]},
      "shape": {"type": "sphere", "radius": 0.15},
      "init": {"lifetime": [0.5, 1.2], "velocity": {"direction": "random", "speed": [4, 9]}, "size": [0.03, 0.06], "color": "${'$'}color"},
      "modules": [
        {"type": "gravity", "strength": 14},
        {"type": "collision", "mode": "bounce", "bounce": 0.35, "friction": 0.6, "every": 2},
        {"type": "alpha_over_life", "curve": [[0, 1], [0.7, 1], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/spark", "align": "velocity", "stretch": 0.06, "blend": "additive", "emissive": true}
    }
  ]
}
"""

    private const val MAGIC = """
{
  "parameters": {"intensity": 1.0, "color": "#9A6BFF", "radius": 1.0},
  "cull": {"distance": 80},
  "max": 900,
  "emitters": [
    {
      "name": "aura", "loop": true, "duration": 2.0, "max": 300,
      "spawn": {"rate": "=45 * ${'$'}intensity"},
      "shape": {"type": "circle", "radius": "=${'$'}radius", "surface": true},
      "init": {"lifetime": [1.2, 2.2], "velocity": {"direction": "up", "speed": [0.2, 0.6]}, "size": [0.06, 0.12], "color": "${'$'}color"},
      "modules": [
        {"type": "orbit", "speed": 1.6, "radius": "=${'$'}radius", "pull": 2.0},
        {"type": "noise", "strength": 0.6, "frequency": 1.2, "speed": 0.8},
        {"type": "alpha_over_life", "curve": [[0, 0], [0.2, 1], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/star", "blend": "additive", "emissive": true}
    }
  ]
}
"""

    private const val EXPLOSION = """
{
  "parameters": {"intensity": 1.0, "power": 1.0, "color": "#FF8A3A"},
  "cull": {"distance": 128},
  "priority": "high",
  "max": 2000,
  "emitters": [
    {
      "name": "flash", "duration": 0.3, "max": 6,
      "spawn": {"bursts": [{"time": 0, "count": 1}]},
      "shape": {"type": "point"},
      "init": {"lifetime": 0.35, "size": "=6 * ${'$'}power", "color": "#FFF4D0"},
      "modules": [
        {"type": "size_over_life", "curve": [[0, 0.3], [0.2, 1], [1, 1.4]]},
        {"type": "alpha_over_life", "curve": [[0, 1], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/soft_glow", "blend": "additive", "emissive": true}
    },
    {
      "name": "fire", "duration": 0.4, "max": 400,
      "spawn": {"bursts": [{"time": 0, "count": "=90 * ${'$'}intensity"}]},
      "shape": {"type": "sphere", "radius": "=0.6 * ${'$'}power"},
      "init": {"lifetime": [0.5, 1.1], "velocity": {"direction": "shape", "speed": "=(3 + rand * 5) * ${'$'}power"}, "size": [0.5, 1.1], "rotation": [0, 360], "color": "${'$'}color"},
      "modules": [
        {"type": "drag", "amount": 2.4},
        {"type": "color_over_life", "gradient": [[0, "#FFF0C0"], [0.35, "#FF8A3A"], [1, "#2A0C06"]]},
        {"type": "alpha_over_life", "curve": [[0, 1], [0.7, 0.9], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/flame", "blend": "additive", "emissive": true, "flipbook": [4, 4], "fps": 18, "random_start": true}
    },
    {
      "name": "smoke", "duration": 1.2, "max": 300,
      "spawn": {"rate": "=90 * ${'$'}intensity * (1 - progress)"},
      "shape": {"type": "sphere", "radius": "=0.8 * ${'$'}power"},
      "init": {"lifetime": [1.6, 3.0], "velocity": {"direction": "shape", "speed": [1, 3]}, "size": [0.8, 1.6], "rotation": [0, 360], "color": "#3A3A40", "alpha": 0.6},
      "modules": [
        {"type": "drag", "amount": 1.2},
        {"type": "size_over_life", "curve": [[0, 0.6], [1, 2.2]]},
        {"type": "alpha_over_life", "curve": [[0, 0], [0.15, 1], [1, 0]]}
      ],
      "renderer": {"type": "sprite", "texture": "storymodengine:vfx/smoke", "blend": "alpha", "flipbook": [4, 4], "fps": 4, "random_start": true}
    }
  ]
}
"""

    private const val BEAM = """
{
  "parameters": {"color": "#7FB8FF", "core": "#FFFFFF", "intensity": 1.0},
  "cull": {"distance": 128},
  "priority": "high",
  "max": 200,
  "emitters": [
    {
      "name": "beam", "loop": true, "duration": 0.5, "max": 8,
      "spawn": {"rate": 20},
      "shape": {"type": "point"},
      "init": {"lifetime": 0.06, "size": 1.0, "color": "${'$'}color", "alpha": "=0.8 * ${'$'}intensity"},
      "renderer": {
        "type": "beam", "texture": "storymodengine:vfx/beam", "to": "target", "segments": 18, "width": 0.5,
        "jitter": 0.05, "jitter_speed": 8, "blend": "additive", "emissive": true,
        "width_over_beam": [[0, 0.8], [0.15, 1], [1, 0.9]]
      }
    }
  ]
}
"""

    private const val TRAIL = """
{
  "parameters": {"color": "#BFE8FF", "speed": 8.0},
  "cull": {"distance": 96},
  "max": 400,
  "emitters": [
    {
      "name": "ribbon", "duration": 3.0, "max": 8,
      "spawn": {"bursts": [{"time": 0, "count": 1}]},
      "shape": {"type": "point"},
      "init": {"lifetime": 3.0, "velocity": {"direction": [0, 0, 1], "speed": "=${'$'}speed"}, "size": 1.0, "color": "${'$'}color"},
      "modules": [
        {"type": "oscillate", "axis": [1, 1, 0], "amplitude": 0.8, "frequency": 2.0},
        {"type": "alpha_over_life", "curve": [[0, 0], [0.1, 1], [0.9, 1], [1, 0]]}
      ],
      "renderer": {
        "type": "trail", "texture": "storymodengine:vfx/beam", "length": 20, "width": 0.3,
        "blend": "additive", "emissive": true,
        "width_over_trail": [[0, 1], [1, 0.05]],
        "alpha_over_trail": [[0, 1], [1, 0]]
      }
    }
  ]
}
"""

    private const val MESH = """
{
  "parameters": {"intensity": 1.0, "power": 1.0},
  "cull": {"distance": 96},
  "max": 400,
  "emitters": [
    {
      "name": "debris", "duration": 0.2, "max": 120,
      "spawn": {"bursts": [{"time": 0, "count": "=16 * ${'$'}intensity"}]},
      "shape": {"type": "circle", "radius": 0.4},
      "init": {"lifetime": [1.2, 2.4], "velocity": {"direction": "up", "cone": 55, "speed": "=(4 + rand * 4) * ${'$'}power"}, "size": [0.12, 0.25], "angular_velocity": [-220, 220]},
      "modules": [
        {"type": "gravity", "strength": 16},
        {"type": "collision", "mode": "bounce", "bounce": 0.3, "friction": 0.6, "every": 2}
      ],
      "renderer": {"type": "mesh", "model": "cube", "scale": 1.0, "align": "random"}
    }
  ]
}
"""

    val all: List<VfxTemplate> = listOf(
        VfxTemplate("fire", "Огонь", "star_filled", FIRE),
        VfxTemplate("smoke", "Дым", "filter", SMOKE),
        VfxTemplate("sparks", "Искры", "star_filled", SPARKS),
        VfxTemplate("magic", "Магия", "quest", MAGIC),
        VfxTemplate("explosion", "Взрыв", "warning", EXPLOSION),
        VfxTemplate("beam", "Луч", "link", BEAM),
        VfxTemplate("trail", "Трейл", "move", TRAIL),
        VfxTemplate("mesh", "Mesh-частицы", "model", MESH),
        VfxTemplate("empty", "Пустой", "file", EMPTY),
    )

    fun byId(id: String): VfxTemplate? = all.firstOrNull { it.id == id }
}
