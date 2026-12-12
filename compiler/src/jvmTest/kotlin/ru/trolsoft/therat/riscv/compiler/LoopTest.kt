package ru.trolsoft.therat.riscv.compiler

import io.kotest.matchers.collections.shouldContainExactly
import kotlin.test.Test

class LoopTest {

    @Test fun `loop with counter assignment`() {
        val r = compileProc("""
            loop (a0 = 5) {
                a1 += 1
            }
        """.trimIndent())
        val start = r[3].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, ZERO, 5",
            "$start:",
            "addi A1, A1, 1",
            "addi A0, A0, -1",
            "bne A0, ZERO, $start",
            r[7],
            "ret"
        )
    }

    @Test fun `loop with trailing break folds into one branch`() {
        val r = compileProc("""
            loop {
                a0 += 1
                if (a0 == 10) break
            }
        """.trimIndent())
        val start = r[2].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "$start:",
            "addi A0, A0, 1",
            "mv T0, A0",
            "xori T1, T0, 10",
            "sltiu T0, T1, 1",
            "beq T0, ZERO, $start",
            r[8],
            "ret"
        )
    }

    @Test fun `loop with register condition decrements at the bottom`() {
        val r = compileProc("""
            loop (a0) {
                a0 -= 1
            }
        """.trimIndent())
        val start = r[2].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "$start:",
            "addi A0, A0, -1",
            "addi A0, A0, -1",
            "bne A0, ZERO, $start",
            r[6],
            "ret"
        )
    }

    @Test fun `do while evaluates condition at the bottom`() {
        val r = compileProc("""
            do {
                a0 += 1
            } while (a0 < 10)
        """.trimIndent())
        val start = r[2].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "$start:",
            "addi A0, A0, 1",
            "mv T1, A0",
            "addi T2, ZERO, 10",
            "slt T0, T1, T2",
            "bne T0, ZERO, $start",
            r[8],
            "ret"
        )
    }

    @Test fun `continue jumps to loop start`() {
        val r = compileProc("""
            loop {
                a0 += 1
                continue
                a1 = 9
            }
        """.trimIndent())
        val start = r[2].removeSuffix(":")
        val end = r[7].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "$start:",
            "addi A0, A0, 1",
            "j $start",
            "addi A1, ZERO, 9",
            "j $start",
            "$end:",
            "ret"
        )
    }

    @Test fun `break in the middle of an unconditional loop`() {
        val r = compileProc("""
            loop {
                if (a0 == 1) break
                a0 += 1
            }
        """.trimIndent())
        val start = r[2].removeSuffix(":")
        val end = r[9].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "$start:",
            "mv T0, A0",
            "xori T1, T0, 1",
            "sltiu T0, T1, 1",
            "bne T0, ZERO, $end",
            "addi A0, A0, 1",
            "j $start",
            "$end:",
            "ret"
        )
    }

    @Test fun `goto and label`() {
        val r = compileProc("""
            goto end
            a0 = 1
        end:
            a1 = 2
        """.trimIndent())
        val end = r[4].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "j $end",
            "addi A0, ZERO, 1",
            "$end:",
            "addi A1, ZERO, 2",
            "ret"
        )
    }
}