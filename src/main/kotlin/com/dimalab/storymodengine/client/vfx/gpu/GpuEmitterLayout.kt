package com.dimalab.storymodengine.client.vfx.gpu

import com.dimalab.storymodengine.client.gpu.ComputeProgram
import com.dimalab.storymodengine.client.gpu.GpuConfig
import com.dimalab.storymodengine.client.gpu.GpuShaderException
import com.dimalab.storymodengine.client.gpu.SmeGpuCaps
import com.dimalab.storymodengine.client.vfx.definition.SimulationBackend
import com.dimalab.storymodengine.client.vfx.ir.CompiledEmitter
import com.dimalab.storymodengine.client.vfx.render.SpriteRenderer
import com.dimalab.storymodengine.client.vfx.render.VfxBlend
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.dimalab.storymodengine.common.logging.EngineLog
import java.util.WeakHashMap

class GpuDecision(val layout: GpuEmitterLayout?, val reason: String)

class GpuEmitterLayout private constructor(val def: CompiledEmitter, val renderer: SpriteRenderer) {

    val updateModules: List<GpuParticleModule> = def.updateModules.map { it as GpuParticleModule }
    val postModules: List<GpuParticleModule> = def.postModules.map { it as GpuParticleModule }
    private val updateOffsets = IntArray(updateModules.size)
    private val postOffsets = IntArray(postModules.size)
    val speedLut: Int
    val sizeLut: Int
    val alphaLut: Int
    val colorLut: IntArray
    val paramCount: Int
    val usesDepth: Boolean = (updateModules + postModules).any { it.usesDepth }
    val signature: String

    private var programs: Array<ComputeProgram>? = null
    private var programGeneration = -1

    init {
        var at = 0
        updateModules.forEachIndexed { i, module -> updateOffsets[i] = at; at += module.gpuParamCount }
        postModules.forEachIndexed { i, module -> postOffsets[i] = at; at += module.gpuParamCount }
        val appearance = def.appearance
        speedLut = if (appearance.speedOverLife != null) at.also { at += GpuLut.size(appearance.speedOverLife) } else -1
        sizeLut = if (appearance.sizeOverLife != null) at.also { at += GpuLut.size(appearance.sizeOverLife) } else -1
        alphaLut = if (appearance.alphaOverLife != null) at.also { at += GpuLut.size(appearance.alphaOverLife) } else -1
        val color = appearance.colorOverLife
        colorLut = if (color != null) {
            val r = at.also { at += GpuLut.size(color.r) }
            val g = at.also { at += GpuLut.size(color.g) }
            val b = at.also { at += GpuLut.size(color.b) }
            val a = at.also { at += GpuLut.size(color.a) }
            intArrayOf(r, g, b, a)
        } else {
            intArrayOf(-1, -1, -1, -1)
        }
        paramCount = at.coerceAtLeast(1)
        signature = buildString {
            updateModules.forEachIndexed { i, m -> append("u:").append(m.gpuSignature).append('@').append(updateOffsets[i]).append(';') }
            postModules.forEachIndexed { i, m -> append("p:").append(m.gpuSignature).append('@').append(postOffsets[i]).append(';') }
            append("speed@").append(speedLut).append(";size@").append(sizeLut).append(";alpha@").append(alphaLut)
            append(";color@").append(colorLut.joinToString(","))
        }
    }

    fun writeParams(emitter: EmitterInstance, dt: Float, out: FloatArray) {
        updateModules.forEachIndexed { i, module -> module.gpuParams(emitter, dt, out, updateOffsets[i]) }
        postModules.forEachIndexed { i, module -> module.gpuParams(emitter, dt, out, postOffsets[i]) }
        val appearance = def.appearance
        appearance.speedOverLife?.let { GpuLut.write(it, out, speedLut) }
        appearance.sizeOverLife?.let { GpuLut.write(it, out, sizeLut) }
        appearance.alphaOverLife?.let { GpuLut.write(it, out, alphaLut) }
        appearance.colorOverLife?.let {
            GpuLut.write(it.r, out, colorLut[0])
            GpuLut.write(it.g, out, colorLut[1])
            GpuLut.write(it.b, out, colorLut[2])
            GpuLut.write(it.a, out, colorLut[3])
        }
    }

    fun programs(): Array<ComputeProgram> {
        val cached = programs
        if (cached != null && programGeneration == ComputeProgram.generation()) return cached
        val source = source()
        val built = Array(3) { stage -> ComputeProgram.fromSource("vfx|$signature", source, linkedMapOf("STAGE" to stage.toString())) }
        programs = built
        programGeneration = ComputeProgram.generation()
        return built
    }

    private fun source(): String = buildString {
        append("#version 430 core\n")
        append("layout (local_size_x = 256) in;\n")
        append("#include \"storymodengine:vfx_common.comp\"\n")
        append(TEMPLATE_HEAD)
        if (usesDepth) append(DEPTH_FUNCTIONS)
        append("void updateParticle(inout vec3 pos, inout vec3 prev, inout vec3 vel, inout float age, float life, float seed,\n")
        append("        inout vec4 color, inout float rot, inout float prot, inout float spin, inout float size, inout uint flags, inout bool dead) {\n")
        append("    float dt = uDt;\n")
        append("    prev = pos;\n    prot = rot;\n    age += dt;\n    if (age >= life) { dead = true; return; }\n")
        updateModules.forEachIndexed { i, module ->
            append("    if (!dead) {\n").append(indent(module.gpuCode(GpuParams(updateOffsets[i])))).append("\n    }\n")
        }
        append("    if (dead) return;\n")
        if (speedLut >= 0) append("    float mul = lutSample($speedLut, age / life) * dt;\n") else append("    float mul = dt;\n")
        append("    pos += vel * mul;\n    rot += spin * dt;\n")
        postModules.forEachIndexed { i, module ->
            append("    if (!dead) {\n").append(indent(module.gpuCode(GpuParams(postOffsets[i])))).append("\n    }\n")
        }
        append("}\n")
        append("#define SIZE_LUT ").append(sizeLut).append('\n')
        append("#define ALPHA_LUT ").append(alphaLut).append('\n')
        append("#define COLOR_LUT_R ").append(colorLut[0]).append('\n')
        append("#define COLOR_LUT_G ").append(colorLut[1]).append('\n')
        append("#define COLOR_LUT_B ").append(colorLut[2]).append('\n')
        append("#define COLOR_LUT_A ").append(colorLut[3]).append('\n')
        append(TEMPLATE_MAIN)
    }

    private fun indent(code: String): String = code.lines().joinToString("\n") { "        $it" }

    companion object {
        const val AUTO_THRESHOLD = 2000
        private val decisions = WeakHashMap<CompiledEmitter, GpuDecision>()
        private val failed = WeakHashMap<CompiledEmitter, String>()
        private var configVersion = -1
        private var failedGeneration = -1

        fun decide(def: CompiledEmitter): GpuDecision {
            if (configVersion != GpuConfig.version()) {
                decisions.clear()
                configVersion = GpuConfig.version()
            }
            if (failedGeneration != ComputeProgram.generation()) {
                failed.clear()
                decisions.clear()
                failedGeneration = ComputeProgram.generation()
            }
            return decisions.getOrPut(def) { evaluate(def) }
        }

        fun markFailed(def: CompiledEmitter, error: Throwable) {
            failed[def] = error.message ?: error.toString()
            decisions[def] = GpuDecision(null, "ошибка GPU: ${error.message}")
            EngineLog.channel("GPU").error("GPU-эмиттер ${def.name} откатился на CPU", error)
        }

        private fun evaluate(def: CompiledEmitter): GpuDecision {
            if (def.simulation == SimulationBackend.CPU) return GpuDecision(null, "задан CPU")
            val forced = def.simulation == SimulationBackend.GPU
            fun refuse(reason: String): GpuDecision {
                if (forced) EngineLog.channel("Vfx").warn("Эмиттер {} просит GPU, но остаётся на CPU: {}", def.name, reason)
                return GpuDecision(null, reason)
            }
            failed[def]?.let { return GpuDecision(null, "ошибка GPU: $it") }
            if (!SmeGpuCaps.computeAvailable()) return refuse(SmeGpuCaps.computeUnavailableReason() ?: "нет compute")
            if (GpuConfig.vfx() == GpuConfig.Vfx.CPU) return refuse("VFX на CPU в настройках")
            val renderer = def.renderer as? SpriteRenderer ?: return refuse("рендерер не sprite")
            val incompatible = (def.updateModules + def.postModules).filter { it !is GpuParticleModule }
            if (incompatible.isNotEmpty()) return refuse("модули без GPU-версии: " + incompatible.joinToString { it.javaClass.simpleName })
            if (def.onDeath.isNotEmpty() || def.onCollide.isNotEmpty()) return refuse("события onDeath/onCollide")
            if (def.trailLength > 1) return refuse("трейлы")
            if (def.shaded) return refuse("освещённые частицы")
            val alphaSorted = def.sort && renderer.def.blend == VfxBlend.ALPHA
            if (alphaSorted && !forced) return GpuDecision(null, "нужна сортировка ALPHA")
            if (!forced && def.max < AUTO_THRESHOLD) return GpuDecision(null, "мало частиц (${def.max} < $AUTO_THRESHOLD)")
            if (alphaSorted) EngineLog.channel("Vfx").warn("Эмиттер {} на GPU рисуется без сортировки", def.name)
            val layout = try {
                GpuEmitterLayout(def, renderer).also { it.programs() }
            } catch (e: GpuShaderException) {
                failed[def] = e.message ?: "shader"
                return refuse("шейдер не собран")
            }
            return GpuDecision(layout, if (forced) "задан GPU" else "авто")
        }

        private val TEMPLATE_HEAD = """
layout (std430, binding = 0) buffer StateIn { Particle inP[]; };
layout (std430, binding = 1) buffer StateOut { Particle outP[]; };
layout (std430, binding = 2) buffer Counters { uint counts[]; };
layout (std430, binding = 3) readonly buffer Spawn { Particle spawnP[]; };
layout (std430, binding = 5) writeonly buffer Vertices { uint verts[]; };
layout (std430, binding = 6) buffer Command { uint cmd[]; };

uniform float uDt;
uniform uint uIn;
uniform uint uOut;
uniform uint uCapacity;
uniform uint uSpawnCount;

uniform vec3 uBase;
uniform vec3 uRight;
uniform vec3 uUp;
uniform float uPartial;
uniform float uStep;
uniform vec4 uSprite;
uniform vec4 uFlip;
uniform int uRandomStart;
uniform int uAlign;
uniform float uStretch;
uniform float uLength;
uniform int uFrameBlend;
uniform uint uLight;
uniform uint uQuadsMax;
uniform float uAlphaScale;

"""

        private val DEPTH_FUNCTIONS = """
uniform sampler2D uDepth;
uniform mat4 uDepthViewProj;
uniform mat4 uDepthInvViewProj;
uniform vec3 uDepthOrigin;
uniform vec2 uDepthTexel;
uniform int uDepthValid;
uniform float uDepthThickness;

vec3 depthPoint(vec2 uv) {
    float d = textureLod(uDepth, uv, 0.0).r;
    vec4 world = uDepthInvViewProj * vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
    return world.xyz / world.w;
}

void depthCollide(inout vec3 pos, inout vec3 prev, inout vec3 vel, inout uint flags, inout bool dead, int mode, float bounce, float friction) {
    if (uDepthValid == 0 || (flags & FLAG_RESTING) != 0u) return;
    vec3 rel = uDepthOrigin + pos;
    vec4 clip = uDepthViewProj * vec4(rel, 1.0);
    if (clip.w <= 0.05) return;
    vec3 ndc = clip.xyz / clip.w;
    if (abs(ndc.x) >= 1.0 || abs(ndc.y) >= 1.0) return;
    vec2 uv = ndc.xy * 0.5 + 0.5;
    vec3 surface = depthPoint(uv);
    float particleDistance = length(rel);
    float surfaceDistance = length(surface);
    if (particleDistance <= surfaceDistance || particleDistance - surfaceDistance > uDepthThickness) return;
    vec3 dx = depthPoint(uv + vec2(uDepthTexel.x, 0.0)) - surface;
    vec3 dy = depthPoint(uv + vec2(0.0, uDepthTexel.y)) - surface;
    vec3 n = cross(dx, dy);
    float nl = length(n);
    n = nl > 1.0e-6 ? n / nl : vec3(0.0, 1.0, 0.0);
    if (dot(n, -surface) < 0.0) n = -n;
    if (mode == 2) {
        dead = true;
        return;
    }
    flags |= FLAG_COLLIDED;
    if (mode == 1) {
        pos = prev;
        vel = vec3(0.0);
        flags |= FLAG_RESTING;
        return;
    }
    float vn = dot(vel, n);
    if (vn < 0.0) {
        vec3 normalPart = n * vn;
        vel = (vel - normalPart) * friction - normalPart * bounce;
    }
    pos = prev;
    if (n.y > 0.7 && abs(vel.y) < 0.35) {
        float speed = vel.x * vel.x + vel.z * vel.z;
        vel.y = 0.0;
        if (speed < 0.02) {
            vel.x = 0.0;
            vel.z = 0.0;
            flags |= FLAG_RESTING;
        }
    }
}

"""

        private val TEMPLATE_MAIN = """
uint packColor(vec4 c) {
    uvec4 b = uvec4(clamp(c, 0.0, 1.0) * 255.0);
    return b.x | (b.y << 8u) | (b.z << 16u) | (b.w << 24u);
}

void writeVertex(uint index, vec3 p, vec2 uv, uint color) {
    uint base = index * 7u;
    verts[base] = floatBitsToUint(p.x);
    verts[base + 1u] = floatBitsToUint(p.y);
    verts[base + 2u] = floatBitsToUint(p.z);
    verts[base + 3u] = floatBitsToUint(uv.x);
    verts[base + 4u] = floatBitsToUint(uv.y);
    verts[base + 5u] = color;
    verts[base + 6u] = uLight;
}

void writeQuad(uint quad, vec3 p, vec3 a, vec3 b, vec4 uv, uint color) {
    uint v = quad * 4u;
    writeVertex(v, p - a - b, vec2(uv.x, uv.w), color);
    writeVertex(v + 1u, p - a + b, vec2(uv.x, uv.y), color);
    writeVertex(v + 2u, p + a + b, vec2(uv.z, uv.y), color);
    writeVertex(v + 3u, p + a - b, vec2(uv.z, uv.w), color);
}

vec4 frameUv(int frame, int columns, float du, float dv) {
    float u0 = uSprite.x + float(frame % columns) * du;
    float v0 = uSprite.y + float(frame / columns) * dv;
    return vec4(u0, v0, u0 + du, v0 + dv);
}

int floorMod(int a, int b) {
    int m = a % b;
    return m < 0 ? m + b : m;
}

void main() {
    uint i = gl_GlobalInvocationID.x;
#if STAGE == 0
    uint alive = min(counts[uIn], uCapacity);
    if (i >= alive) return;
    Particle p = inP[i];
    vec3 pos = p.posAge.xyz;
    float age = p.posAge.w;
    vec3 prev = p.prevLife.xyz;
    float life = p.prevLife.w;
    vec3 vel = p.velSeed.xyz;
    float seed = p.velSeed.w;
    vec4 color = p.color;
    float rot = p.rotation.x;
    float prot = p.rotation.y;
    float spin = p.rotation.z;
    float size = p.rotation.w;
    uint flags = p.extra.x;
    bool dead = false;
    updateParticle(pos, prev, vel, age, life, seed, color, rot, prot, spin, size, flags, dead);
    if (dead) return;
    uint o = atomicAdd(counts[uOut], 1u);
    if (o >= uCapacity) return;
    outP[o] = Particle(vec4(pos, age), vec4(prev, life), vec4(vel, seed), color, vec4(rot, prot, spin, size), uvec4(flags, 0u, 0u, 0u));
#elif STAGE == 1
    if (i >= uSpawnCount) return;
    uint o = atomicAdd(counts[uOut], 1u);
    if (o >= uCapacity) return;
    outP[o] = spawnP[i];
#else
    uint alive = min(counts[uIn], uCapacity);
    if (i >= alive) return;
    Particle p = inP[i];
    float life = p.prevLife.w;
    float t = clamp((p.posAge.w + uPartial * uStep) / life, 0.0, 1.0);
    vec4 color = p.color;
#if COLOR_LUT_R >= 0
    color.r *= lutSample(COLOR_LUT_R, t);
    color.g *= lutSample(COLOR_LUT_G, t);
    color.b *= lutSample(COLOR_LUT_B, t);
    color.a *= lutSample(COLOR_LUT_A, t);
#endif
#if ALPHA_LUT >= 0
    color.a *= lutSample(ALPHA_LUT, t);
#endif
    color.a *= uAlphaScale;
    if (color.a <= 0.004) return;
    float size = p.rotation.w;
#if SIZE_LUT >= 0
    size *= lutSample(SIZE_LUT, t);
#endif
    if (size <= 0.0005) return;
    vec3 prev = p.prevLife.xyz;
    vec3 x = uBase + prev + (p.posAge.xyz - prev) * uPartial;
    int columns = max(int(uFlip.x), 1);
    int rows = max(int(uFlip.y), 1);
    int frames = max(int(uFlip.z), 1);
    float fps = uFlip.w;
    bool cycling = fps > 0.0;
    float position = 0.0;
    if (frames > 1) {
        if (cycling) {
            int start = uRandomStart != 0 ? int(p.velSeed.w * float(frames)) : 0;
            position = p.posAge.w * fps + float(start);
        } else {
            position = t * float(frames);
        }
    }
    int frameA = 0;
    int frameB = 0;
    float blend = 0.0;
    if (frames > 1) {
        if (uFrameBlend != 0) {
            float base = floor(position);
            float f = position - base;
            blend = f * f * (3.0 - 2.0 * f);
            int index = int(base);
            if (cycling) {
                frameA = floorMod(index, frames);
                frameB = floorMod(index + 1, frames);
            } else {
                frameA = clamp(index, 0, frames - 1);
                frameB = min(index + 1, frames - 1);
            }
            if (frameB == frameA) blend = 0.0;
        } else {
            frameA = cycling ? floorMod(int(position), frames) : min(int(position), frames - 1);
            frameB = frameA;
        }
    }
    float half_ = size * 0.5;
    float tall = uLength > 0.0 ? uLength * 0.5 : half_;
    vec3 axisA;
    vec3 axisB;
    if (uAlign == 0) {
        float angle = p.rotation.y + (p.rotation.x - p.rotation.y) * uPartial;
        float c = cos(angle);
        float s = sin(angle);
        axisA = (uRight * c + uUp * s) * half_;
        axisB = (-uRight * s + uUp * c) * tall;
    } else if (uAlign == 1) {
        vec3 v = p.velSeed.xyz;
        float speed = length(v);
        if (speed < 1.0e-4) {
            axisA = uRight * half_;
            axisB = uUp * half_;
        } else {
            vec3 d = v / speed;
            vec3 toCamera = -x / max(length(x), 1.0e-4);
            vec3 side = cross(d, toCamera);
            side /= max(length(side), 1.0e-4);
            float stretched = (size + speed * uStretch) * 0.5;
            axisA = side * half_;
            axisB = d * stretched;
        }
    } else if (uAlign == 2) {
        float angle = p.rotation.y + (p.rotation.x - p.rotation.y) * uPartial;
        float c = cos(angle) * half_;
        float s = sin(angle) * half_;
        axisA = vec3(c, 0.0, s);
        axisB = vec3(-s, 0.0, c);
    } else {
        float lenCam = max(length(x.xz), 1.0e-4);
        axisA = vec3(-x.z / lenCam * half_, 0.0, x.x / lenCam * half_);
        axisB = vec3(0.0, tall, 0.0);
    }
    float du = (uSprite.z - uSprite.x) / float(columns);
    float dv = (uSprite.w - uSprite.y) / float(rows);
    float alphaA = blend > 0.0 ? color.a * (1.0 - blend) : color.a;
    bool second = blend > 0.0 && frameB != frameA && color.a * blend > 0.004;
    bool first = alphaA > 0.004;
    uint quads = (first ? 1u : 0u) + (second ? 1u : 0u);
    if (quads == 0u) return;
    uint quad = atomicAdd(cmd[0], 6u * quads) / 6u;
    if (quad + quads > uQuadsMax) return;
    if (first) {
        writeQuad(quad, x, axisA, axisB, frameUv(frameA, columns, du, dv), packColor(vec4(color.rgb, alphaA)));
        quad += 1u;
    }
    if (second) {
        writeQuad(quad, x, axisA, axisB, frameUv(frameB, columns, du, dv), packColor(vec4(color.rgb, color.a * blend)));
    }
#endif
}
"""
    }
}
