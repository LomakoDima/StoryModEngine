package com.dimalab.storymodengine.client.vfx.ir

import com.dimalab.storymodengine.client.vfx.sim.ValueNoise
import java.util.SplittableRandom
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

fun interface ExprNode {
    fun eval(ctx: EvalContext, rng: SplittableRandom): Float
}

object WorldState {
    fun daylight(): Float {
        val level = net.minecraft.client.Minecraft.getInstance()?.level ?: return 1f
        val angle = level.getTimeOfDay(1f)
        return (cos(angle * Math.PI.toFloat() * 2f) * 2f + 0.5f).coerceIn(0f, 1f)
    }

    fun rain(): Float = net.minecraft.client.Minecraft.getInstance()?.level?.getRainLevel(1f) ?: 0f

    fun thunder(): Float = net.minecraft.client.Minecraft.getInstance()?.level?.getThunderLevel(1f) ?: 0f
}

class VfxExpressionException(message: String) : RuntimeException(message)

class ExpressionIR(val source: String, private val root: ExprNode, private val constant: Boolean) : ScalarIR {

    override fun eval(ctx: EvalContext, rng: SplittableRandom): Float = root.eval(ctx, rng)

    override val isConstant: Boolean get() = constant

    override fun maxEstimate(defaults: FloatArray): Float {
        val ctx = EvalContext(defaults.copyOf())
        val rng = SplittableRandom(0x5EED)
        var best = Float.NEGATIVE_INFINITY
        for (step in 0..16) {
            ctx.emitterProgress = step / 16f
            ctx.time = step * 0.25f
            ctx.effectTime = ctx.time
            val value = root.eval(ctx, rng)
            if (value.isFinite() && value > best) best = value
        }
        return if (best.isFinite()) best else 0f
    }
}

object VfxExpression {

    private val FUNCTIONS: Map<String, Pair<IntRange, (FloatArray) -> Float>> = mapOf(
        "sin" to (1..1 to { a -> sin(a[0]) }),
        "cos" to (1..1 to { a -> cos(a[0]) }),
        "tan" to (1..1 to { a -> tan(a[0]) }),
        "asin" to (1..1 to { a -> asin(a[0].coerceIn(-1f, 1f)) }),
        "acos" to (1..1 to { a -> acos(a[0].coerceIn(-1f, 1f)) }),
        "atan2" to (2..2 to { a -> atan2(a[0], a[1]) }),
        "abs" to (1..1 to { a -> abs(a[0]) }),
        "sign" to (1..1 to { a -> sign(a[0]) }),
        "floor" to (1..1 to { a -> floor(a[0]) }),
        "ceil" to (1..1 to { a -> ceil(a[0]) }),
        "round" to (1..1 to { a -> round(a[0]) }),
        "fract" to (1..1 to { a -> a[0] - floor(a[0]) }),
        "sqrt" to (1..1 to { a -> sqrt(a[0].coerceAtLeast(0f)) }),
        "exp" to (1..1 to { a -> exp(a[0]) }),
        "log" to (1..1 to { a -> ln(a[0].coerceAtLeast(1e-9f)) }),
        "pow" to (2..2 to { a -> a[0].pow(a[1]) }),
        "min" to (2..8 to { a -> a.min() }),
        "max" to (2..8 to { a -> a.max() }),
        "clamp" to (3..3 to { a -> a[0].coerceIn(minOf(a[1], a[2]), maxOf(a[1], a[2])) }),
        "saturate" to (1..1 to { a -> a[0].coerceIn(0f, 1f) }),
        "lerp" to (3..3 to { a -> a[0] + (a[1] - a[0]) * a[2] }),
        "step" to (2..2 to { a -> if (a[1] >= a[0]) 1f else 0f }),
        "smoothstep" to (3..3 to { a ->
            val t = ((a[2] - a[0]) / (a[1] - a[0]).let { if (abs(it) < 1e-9f) 1e-9f else it }).coerceIn(0f, 1f)
            t * t * (3f - 2f * t)
        }),
        "remap" to (5..5 to { a ->
            val span = (a[2] - a[1]).let { if (abs(it) < 1e-9f) 1e-9f else it }
            a[3] + (a[4] - a[3]) * ((a[0] - a[1]) / span)
        }),
        "pulse" to (2..2 to { a -> if ((a[0] - floor(a[0] / a[1].coerceAtLeast(1e-4f)) * a[1].coerceAtLeast(1e-4f)) < a[1] * 0.5f) 1f else 0f }),
        "triangle" to (1..1 to { a -> 1f - abs((a[0] - floor(a[0])) * 2f - 1f) }),
        "noise" to (1..3 to { a -> ValueNoise.sample(a[0], a.getOrElse(1) { 0f }, a.getOrElse(2) { 0f }) }),
    )

    val functionNames: Set<String> get() = FUNCTIONS.keys

    fun compile(source: String, resolveParam: (String) -> Int?): ExpressionIR {
        val parser = Parser(source, resolveParam)
        val node = parser.parse()
        return ExpressionIR(source, node.node, node.constant)
    }

    private class Built(val node: ExprNode, val constant: Boolean, val value: Float = 0f)

    private class Parser(private val source: String, private val resolveParam: (String) -> Int?) {
        private var pos = 0

        fun parse(): Built {
            val result = ternary()
            skip()
            if (pos < source.length) fail("unexpected '${source[pos]}'")
            return result
        }

        private fun fail(message: String): Nothing = throw VfxExpressionException("expression '$source' at ${pos + 1}: $message")

        private fun skip() {
            while (pos < source.length && source[pos].isWhitespace()) pos++
        }

        private fun peek(text: String): Boolean {
            skip()
            return source.startsWith(text, pos)
        }

        private fun accept(text: String): Boolean {
            if (!peek(text)) return false
            pos += text.length
            return true
        }

        private fun constant(value: Float) = Built({ _, _ -> value }, true, value)

        private fun fold(a: Built, b: Built, op: (Float, Float) -> Float): Built {
            if (a.constant && b.constant) return constant(op(a.value, b.value))
            val na = a.node
            val nb = b.node
            return Built({ ctx, rng -> op(na.eval(ctx, rng), nb.eval(ctx, rng)) }, false)
        }

        private fun ternary(): Built {
            val condition = comparison()
            if (!accept("?")) return condition
            val yes = ternary()
            if (!accept(":")) fail("expected ':' in a ? b : c")
            val no = ternary()
            if (condition.constant) return if (condition.value != 0f) yes else no
            val c = condition.node
            val y = yes.node
            val n = no.node
            return Built({ ctx, rng -> if (c.eval(ctx, rng) != 0f) y.eval(ctx, rng) else n.eval(ctx, rng) }, false)
        }

        private fun comparison(): Built {
            var left = additive()
            while (true) {
                left = when {
                    accept("<=") -> fold(left, additive()) { a, b -> if (a <= b) 1f else 0f }
                    accept(">=") -> fold(left, additive()) { a, b -> if (a >= b) 1f else 0f }
                    accept("==") -> fold(left, additive()) { a, b -> if (a == b) 1f else 0f }
                    accept("!=") -> fold(left, additive()) { a, b -> if (a != b) 1f else 0f }
                    accept("<") -> fold(left, additive()) { a, b -> if (a < b) 1f else 0f }
                    accept(">") -> fold(left, additive()) { a, b -> if (a > b) 1f else 0f }
                    else -> return left
                }
            }
        }

        private fun additive(): Built {
            var left = multiplicative()
            while (true) {
                left = when {
                    accept("+") -> fold(left, multiplicative()) { a, b -> a + b }
                    accept("-") -> fold(left, multiplicative()) { a, b -> a - b }
                    else -> return left
                }
            }
        }

        private fun multiplicative(): Built {
            var left = unary()
            while (true) {
                left = when {
                    accept("*") -> fold(left, unary()) { a, b -> a * b }
                    accept("/") -> fold(left, unary()) { a, b -> if (b == 0f) 0f else a / b }
                    accept("%") -> fold(left, unary()) { a, b -> if (b == 0f) 0f else a - floor(a / b) * b }
                    else -> return left
                }
            }
        }

        private fun unary(): Built {
            if (accept("-")) {
                val inner = unary()
                if (inner.constant) return constant(-inner.value)
                val n = inner.node
                return Built({ ctx, rng -> -n.eval(ctx, rng) }, false)
            }
            if (accept("+")) return unary()
            if (accept("!")) {
                val inner = unary()
                if (inner.constant) return constant(if (inner.value == 0f) 1f else 0f)
                val n = inner.node
                return Built({ ctx, rng -> if (n.eval(ctx, rng) == 0f) 1f else 0f }, false)
            }
            return power()
        }

        private fun power(): Built {
            val base = primary()
            if (accept("^")) {
                val exponent = unary()
                return fold(base, exponent) { a, b -> a.pow(b) }
            }
            return base
        }

        private fun primary(): Built {
            skip()
            if (pos >= source.length) fail("unexpected end")
            val c = source[pos]
            if (c == '(') {
                pos++
                val inner = ternary()
                if (!accept(")")) fail("expected ')'")
                return inner
            }
            if (c.isDigit() || c == '.') return number()
            if (c == '$' || c.isLetter() || c == '_') return identifier()
            fail("unexpected '$c'")
        }

        private fun number(): Built {
            val start = pos
            while (pos < source.length && (source[pos].isDigit() || source[pos] == '.')) pos++
            if (pos < source.length && (source[pos] == 'e' || source[pos] == 'E')) {
                val save = pos
                pos++
                if (pos < source.length && (source[pos] == '+' || source[pos] == '-')) pos++
                if (pos < source.length && source[pos].isDigit()) {
                    while (pos < source.length && source[pos].isDigit()) pos++
                } else {
                    pos = save
                }
            }
            val text = source.substring(start, pos)
            return constant(text.toFloatOrNull() ?: fail("bad number '$text'"))
        }

        private fun identifier(): Built {
            val param = source[pos] == '$'
            if (param) pos++
            val start = pos
            while (pos < source.length && (source[pos].isLetterOrDigit() || source[pos] == '_')) pos++
            val name = source.substring(start, pos)
            if (name.isEmpty()) fail("expected a name after '$'")
            if (!param && peek("(")) return call(name)
            if (!param) {
                builtin(name)?.let { return it }
            }
            val slot = resolveParam(name) ?: fail(
                if (param) "unknown parameter '$name'" else "unknown name '$name' (variables: t, progress, age, rand, seed, pi, daylight, night, rain, thunder; parameters: \$name)",
            )
            return Built({ ctx, _ -> ctx.params[slot] }, false)
        }

        private fun builtin(name: String): Built? = when (name) {
            "pi", "PI" -> constant(Math.PI.toFloat())
            "tau" -> constant((Math.PI * 2.0).toFloat())
            "e" -> constant(Math.E.toFloat())
            "t", "time" -> Built({ ctx, _ -> ctx.time }, false)
            "age" -> Built({ ctx, _ -> ctx.effectTime }, false)
            "progress", "p" -> Built({ ctx, _ -> ctx.emitterProgress }, false)
            "rand", "random" -> Built({ _, rng -> rng.nextDouble().toFloat() }, false)
            "seed" -> Built({ ctx, _ -> ctx.seed }, false)
            "daylight", "day" -> Built({ _, _ -> WorldState.daylight() }, false)
            "night" -> Built({ _, _ -> 1f - WorldState.daylight() }, false)
            "rain" -> Built({ _, _ -> WorldState.rain() }, false)
            "thunder" -> Built({ _, _ -> WorldState.thunder() }, false)
            else -> null
        }

        private fun call(name: String): Built {
            val function = FUNCTIONS[name] ?: fail("unknown function '$name', known: ${FUNCTIONS.keys.joinToString()}")
            if (!accept("(")) fail("expected '('")
            val args = ArrayList<Built>()
            if (!accept(")")) {
                do {
                    args += ternary()
                } while (accept(","))
                if (!accept(")")) fail("expected ')' after the arguments of $name")
            }
            val (arity, op) = function
            if (args.size !in arity) fail("$name takes ${if (arity.first == arity.last) "${arity.first}" else "${arity.first}..${arity.last}"} arguments, got ${args.size}")
            if (args.all { it.constant }) return constant(op(FloatArray(args.size) { args[it].value }))
            val nodes = args.map { it.node }.toTypedArray()
            val values = FloatArray(nodes.size)
            return Built({ ctx, rng ->
                for (i in nodes.indices) values[i] = nodes[i].eval(ctx, rng)
                op(values)
            }, false)
        }
    }
}
