package com.dimalab.storymodengine.client.ui

object UiNumbers {

    fun parse(raw: String): Double? {
        val text = raw.trim().replace(',', '.').removePrefix("=").trim()
        if (text.isEmpty()) return null
        text.toDoubleOrNull()?.let { return it.takeIf { value -> value.isFinite() } }
        return Expression(text).evaluate()?.takeIf { it.isFinite() }
    }

    private class Expression(private val source: String) {

        private var pos = 0

        fun evaluate(): Double? = try {
            val value = sum()
            skipSpaces()
            if (pos == source.length) value else null
        } catch (e: IllegalArgumentException) {
            null
        }

        private fun sum(): Double {
            var value = product()
            while (true) {
                skipSpaces()
                value = when {
                    accept('+') -> value + product()
                    accept('-') -> value - product()
                    else -> return value
                }
            }
        }

        private fun product(): Double {
            var value = unary()
            while (true) {
                skipSpaces()
                value = when {
                    accept('*') -> value * unary()
                    accept('/') -> value / unary()
                    accept('%') -> value % unary()
                    else -> return value
                }
            }
        }

        private fun unary(): Double {
            skipSpaces()
            if (accept('-')) return -unary()
            if (accept('+')) return unary()
            return primary()
        }

        private fun primary(): Double {
            skipSpaces()
            if (accept('(')) {
                val value = sum()
                skipSpaces()
                require(accept(')'))
                return value
            }
            val start = pos
            while (pos < source.length && (source[pos].isDigit() || source[pos] == '.')) pos++
            if (pos < source.length && (source[pos] == 'e' || source[pos] == 'E')) {
                val mark = pos
                pos++
                if (pos < source.length && (source[pos] == '+' || source[pos] == '-')) pos++
                if (pos < source.length && source[pos].isDigit()) {
                    while (pos < source.length && source[pos].isDigit()) pos++
                } else {
                    pos = mark
                }
            }
            val number = source.substring(start, pos).toDoubleOrNull()
            requireNotNull(number)
            return number
        }

        private fun accept(c: Char): Boolean {
            if (pos < source.length && source[pos] == c) {
                pos++
                return true
            }
            return false
        }

        private fun skipSpaces() {
            while (pos < source.length && source[pos] == ' ') pos++
        }
    }
}
