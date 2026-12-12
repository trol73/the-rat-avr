package ru.trolsoft.therat.riscv.compiler

import io.kotest.matchers.collections.shouldContainExactly
import kotlin.test.Test

class IfTest {

    @Test fun `if without else`() {
        val r = compileProc("""
            if (a0 == 1) {
                a1 = 2
            }
        """.trimIndent())
        val end = r[5].substringAfter("ZERO, ")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T0, A0",
            "xori T1, T0, 1",
            "sltiu T0, T1, 1",
            "beq T0, ZERO, $end",
            "addi A1, ZERO, 2",
            "$end:",
            "ret"
        )
    }

    @Test fun `if else`() {
        val r = compileProc("""
            a0 = 5
            a1 = a0 + 3
            if (a1 == 8) {
                a2 = 1
            } else {
                a2 = 0
            }
        """.trimIndent())
        val elseLbl = r[8].substringAfter("ZERO, ")
        val endLbl = r[10].substringAfter("j ")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, ZERO, 5",
            "mv A1, A0",
            "addi A1, A1, 3",
            "mv T0, A1",
            "xori T1, T0, 8",
            "sltiu T0, T1, 1",
            "beq T0, ZERO, $elseLbl",
            "addi A2, ZERO, 1",
            "j $endLbl",
            "$elseLbl:",
            "addi A2, ZERO, 0",
            "$endLbl:",
            "ret"
        )
    }

    @Test fun `empty then block with else`() {
        val r = compileProc("""
            if (a0 == 1) {
            } else {
                a1 = 2
            }
        """.trimIndent())
        val end = r[5].substringAfter("ZERO, ")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T0, A0",
            "xori T1, T0, 1",
            "sltiu T0, T1, 1",
            "bne T0, ZERO, $end",
            "addi A1, ZERO, 2",
            "$end:",
            "ret"
        )
    }

    @Test fun `logical or decomposes into gotos`() {
        val r = compileProc("""
            if (a0 == 1 || a1 == 2) {
                a2 = 1
            } else {
                a2 = 0
            }
        """.trimIndent())
        val thenLbl = r[5].substringAfter("ZERO, ")
        val elseLbl = r[9].substringAfter("ZERO, ")
        val endLbl = r[15].removeSuffix(":")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T0, A0",
            "xori T1, T0, 1",
            "sltiu T0, T1, 1",
            "bne T0, ZERO, $thenLbl",
            "mv T0, A1",
            "xori T1, T0, 2",
            "sltiu T0, T1, 1",
            "beq T0, ZERO, $elseLbl",
            "$thenLbl:",
            "addi A2, ZERO, 1",
            "j $endLbl",
            "$elseLbl:",
            "addi A2, ZERO, 0",
            "$endLbl:",
            "ret"
        )
    }

    @Test fun `logical and evaluates both sides`() {
        val r = compileProc("""
            if (a0 > 1 && a1 < 2) {
                a2 = 1
            }
        """.trimIndent())
        val end = r[11].substringAfter("ZERO, ")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T2, A0",
            "addi T3, ZERO, 1",
            "slt T1, T3, T2",
            "mv T3, A1",
            "addi T4, ZERO, 2",
            "slt T2, T3, T4",
            "sltu T1, ZERO, T1",
            "sltu T2, ZERO, T2",
            "and T0, T1, T2",
            "beq T0, ZERO, $end",
            "addi A2, ZERO, 1",
            "$end:",
            "ret"
        )
    }

    @Test fun `negated condition`() {
        val r = compileProc("""
            if (!(a0 == 1)) {
                a2 = 1
            }
        """.trimIndent())
        val end = r[6].substringAfter("ZERO, ")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv T1, A0",
            "xori T2, T1, 1",
            "sltiu T1, T2, 1",
            "sltiu T0, T1, 1",
            "beq T0, ZERO, $end",
            "addi A2, ZERO, 1",
            "$end:",
            "ret"
        )
    }
}