package ru.trolsoft.therat.riscv.compiler

import io.kotest.matchers.collections.shouldContainExactly
import kotlin.test.Test

class DataTest {

    @Test fun `word variable store and load are gp relative`() {
        val r = compileCode(
            """
                var counter: word

                proc main() {
                    counter = 7
                    a0 = counter
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi T0, ZERO, 7",
            "sh T0, GP, 0",
            "lhu A0, GP, 0",
            "ret"
        )
    }

    @Test fun `byte variable uses sb and lbu`() {
        val r = compileCode(
            """
                var flag: byte

                proc main() {
                    flag = 9
                    a0 = flag
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi T0, ZERO, 9",
            "sb T0, GP, 0",
            "lbu A0, GP, 0",
            "ret"
        )
    }

    @Test fun `ptr variable is 32 bit wide`() {
        val r = compileCode(
            """
                var myptr: ptr

                proc main() {
                    myptr = a0
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "sw A0, GP, 0",
            "ret"
        )
    }

    @Test fun `array element access`() {
        val r = compileCode(
            """
                var arr: byte[4]

                proc main() {
                    arr[2] = 7
                    a0 = arr[2]
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi T0, ZERO, 7",
            "sb T0, GP, 2",
            "lbu A0, GP, 2",
            "ret"
        )
    }

    @Test fun `sizeof word variable`() {
        val r = compileCode(
            """
                var v: word

                proc main() {
                    a0 = sizeof(v)
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, ZERO, 2",
            "ret"
        )
    }

    @Test fun `bitmask builds constant`() {
        val r = compileCode(
            """
                proc main() {
                    a0 = bitmask(0, 3)
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, ZERO, 9",
            "ret"
        )
    }
}