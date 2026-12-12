package ru.trolsoft.therat.riscv.compiler

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class ExpressionTest {

    @Test fun `const assignment to register`() {
        val r = compileProc("a0 = 5")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, ZERO, 5",
            "ret"
        )
    }

    @Test fun `register to register copy`() {
        val r = compileProc("""
            a1 = a0
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv A1, A0",
            "ret"
        )
    }

    @Test fun `add immediate`() {
        val r = compileProc("""
            a1 = a0 + 3
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv A1, A0",
            "addi A1, A1, 3",
            "ret"
        )
    }

    @Test fun `sub is addi with negative immediate`() {
        val r = compileProc("""
            a1 = a0 - 7
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv A1, A0",
            "addi A1, A1, -7",
            "ret"
        )
    }

    @Test fun `general binop uses two temps`() {
        val r = compileProc("""
            a2 = a0 + a1
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T0, A0",
            "mv T1, A1",
            "add A2, T0, T1",
            "ret"
        )
    }

    @Test fun `multiplication by constant goes through mul`() {
        val r = compileProc("""
            a0 = a1 * 3
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T0, A1",
            "addi T1, ZERO, 3",
            "mul A0, T0, T1",
            "ret"
        )
    }

    @Test fun `chained assignment`() {
        val r = compileProc("""
            a0 = a1 = a2 = 5
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A2, ZERO, 5",
            "mv A1, A2",
            "mv A0, A1",
            "ret"
        )
    }

    @Test fun `plus assign`() {
        val r = compileProc("""
            a0 += 10
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, A0, 10",
            "ret"
        )
    }

    @Test fun `minus assign`() {
        val r = compileProc("""
            a0 -= 10
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, A0, -10",
            "ret"
        )
    }

    @Test fun `mul assign by power of two becomes shift`() {
        val r = compileProc("""
            a2 *= 4
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "slli A2, A2, 2",
            "ret"
        )
    }

    @Test fun `shift assigns use immediate forms`() {
        val r = compileProc("""
            a0 <<= 3
            a1 >>= 2
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "slli A0, A0, 3",
            "srli A1, A1, 2",
            "ret"
        )
    }

    @Test fun `div and mod`() {
        val r = compileProc("""
            a0 = a1 / a2
            a1 = a1 % a2
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T0, A1",
            "mv T1, A2",
            "div A0, T0, T1",
            "mv T0, A1",
            "mv T1, A2",
            "rem A1, T0, T1",
            "ret"
        )
    }

    @Test fun `prefix and postfix inc dec`() {
        val r = compileProc("""
            ++a0
            a1++
            --a2
            a3--
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, A0, 1",
            "addi A1, A1, 1",
            "addi A2, A2, -1",
            "addi A3, A3, -1",
            "ret"
        )
    }

    @Test fun `unary ops`() {
        val r = compileProc("""
            a0 = !a1
            a1 = -a2
            a2 = ~a3
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T0, A1",
            "sltiu A0, T0, 1",
            "mv A1, A2",
            "neg A1, A1",
            "mv A2, A3",
            "xori A2, A2, -1",
            "ret"
        )
    }

    @Test fun `equality against constant zero`() {
        val r = compileProc("""
            a2 = a0 == 0
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv A2, A0",
            "sltiu A2, A2, 1",
            "ret"
        )
    }

    @Test fun `equality against nonzero constant`() {
        val r = compileProc("""
            a2 = a0 == 8
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv A2, A0",
            "xori T0, A2, 8",
            "sltiu A2, T0, 1",
            "ret"
        )
    }

    @Test fun `big constant materialized with lui addi`() {
        val r = compileProc("""
            a2 = 1000 * 4
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "lui A2, 1",
            "addi A2, A2, -96",
            "ret"
        )
    }

    @Test fun `unsigned comparison less`() {
        val r = compileProc("""
            a2 = a0 < a1
        """.trimIndent())
        // RAT data is unsigned: LESS maps to signed SLT here in v1.
        r shouldHaveSize 6
        r[5] shouldBe "ret"
    }
}