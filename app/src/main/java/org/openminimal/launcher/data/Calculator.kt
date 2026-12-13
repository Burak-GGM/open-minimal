package org.openminimal.launcher.data

import java.math.BigDecimal
import java.math.MathContext

/** Bounded recursive-descent arithmetic parser. No reflection, scripts, or executable input. */
object Calculator {
    fun calculate(expression: String): String? {
        if (expression.isBlank() || expression.length > 256) return null
        return try {
            val parser = Parser(expression)
            val answer = parser.expression()
            parser.whitespace()
            if (!parser.finished()) null else answer.stripTrailingZeros().toPlainString().takeIf { it.length <= 256 }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    private class Parser(val input: String) {
        var position = 0
        var depth = 0
        val precision = MathContext.DECIMAL64
        fun finished() = position == input.length
        fun whitespace() { while (position < input.length && input[position].isWhitespace()) position++ }
        fun take(char: Char): Boolean {
            whitespace()
            if (input.getOrNull(position) != char) return false
            position++
            return true
        }
        fun expression(): BigDecimal {
            var value = term()
            while (true) value = when {
                take('+') -> value.add(term(), precision)
                take('-') || take('−') -> value.subtract(term(), precision)
                else -> return value
            }
        }
        fun term(): BigDecimal {
            var value = factor()
            while (true) value = when {
                take('*') || take('×') -> value.multiply(factor(), precision)
                take('/') || take('÷') -> value.divide(factor(), precision)
                take('%') -> value.remainder(factor(), precision)
                else -> return value
            }
        }
        fun factor(): BigDecimal {
            require(++depth <= 32)
            val value = when {
                take('+') -> factor()
                take('-') || take('−') -> factor().negate()
                take('(') -> expression().also { require(take(')')) }
                else -> {
                    whitespace()
                    val start = position
                    while (input.getOrNull(position)?.let { it in '0'..'9' || it == '.' } == true) position++
                    require(position > start)
                    input.substring(start, position).toBigDecimal(precision)
                }
            }
            depth--
            return value
        }
    }
}
