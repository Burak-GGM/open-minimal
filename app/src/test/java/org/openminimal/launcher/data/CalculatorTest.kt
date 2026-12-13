package org.openminimal.launcher.data

import org.junit.Assert.*
import org.junit.Test

class CalculatorTest {
    @Test fun multiplicationAndDivisionTakePrecedence() {
        assertEquals("14", Calculator.calculate("2 + 3 * 4"))
        assertEquals("8", Calculator.calculate("12 / 3 + 4"))
    }
    @Test fun parenthesesOverridePrecedence() {
        assertEquals("20", Calculator.calculate("(2 + 3) * 4"))
        assertEquals("3", Calculator.calculate("((9))/3"))
    }
    @Test fun decimalsAvoidBinaryFloatingPointArtifacts() {
        assertEquals("0.3", Calculator.calculate("0.1 + 0.2"))
        assertEquals("0.25", Calculator.calculate(".5 * .5"))
        assertEquals("0.3333333333333333", Calculator.calculate("1/3"))
    }
    @Test fun supportsUnarySignsAndUnicodeOperators() {
        assertEquals("-10", Calculator.calculate("−(2 + 3) × 2"))
        assertEquals("2", Calculator.calculate("8 ÷ 4"))
        assertEquals("5", Calculator.calculate("2 - -3"))
    }
    @Test fun divisionAndSubtractionAreLeftAssociative() {
        assertEquals("2", Calculator.calculate("16 / 4 / 2"))
        assertEquals("4", Calculator.calculate("10 - 4 - 2"))
    }
    @Test fun moduloAndZeroAreHandled() {
        assertEquals("1", Calculator.calculate("10 % 3"))
        assertEquals("0", Calculator.calculate("-0.0"))
        assertNull(Calculator.calculate("1 / 0"))
        assertNull(Calculator.calculate("1 % 0"))
    }
    @Test fun rejectsIncompleteAndMalformedInput() {
        listOf("", " ", "1 +", "1..2", "(1+2", "1+2)", "1 2", "2(3)", "NaN", "Infinity", "2^8").forEach {
            assertNull(it, Calculator.calculate(it))
        }
    }
    @Test fun rejectsExecutableInput() {
        listOf("System.exit(0)", "Math.random()", "1;2", "eval(2+3)").forEach {
            assertNull(it, Calculator.calculate(it))
        }
    }
    @Test fun boundsLengthAndNesting() {
        assertNull(Calculator.calculate("1".repeat(257)))
        assertNull(Calculator.calculate("(".repeat(40) + "1" + ")".repeat(40)))
        assertNull(Calculator.calculate("-".repeat(40) + "1"))
    }
}
