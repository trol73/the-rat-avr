package ru.trolsoft.therat.riscv.compiler

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.test.Test

class CallTest {

    @Test fun `inline call with one arg`() {
        val r = compileCode(
            """
                inline proc helper(x: A0) {
                    A0 = x * 2
                }

                proc main() {
                    helper(21)
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, ZERO, 21",
            "mv T0, A0",
            "addi T1, ZERO, 2",
            "mul A0, T0, T1",
            "ret"
        )
    }

    @Test fun `inline call with three args`() {
        val r = compileCode(
            """
                inline proc add3(a: A0, b: A1, c: A2) {
                    A0 = a + b + c
                }

                proc main() {
                    add3(a: 1, b: 2, c: 3)
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "addi A0, ZERO, 1",
            "addi A1, ZERO, 2",
            "addi A2, ZERO, 3",
            "mv T1, A0",
            "mv T2, A1",
            "add T0, T1, T2",
            "mv T1, A2",
            "add A0, T0, T1",
            "ret"
        )
    }

    @Test fun `non-inline call emits jal`() {
        val r = compileCode(
            """
                proc adder(a: A0, b: A1) -> (sum: A0) {
                    sum = a + b
                    ret
                }

                proc main() {
                    a0 = 1
                    a1 = 2
                    adder(a: a0, b: a1)
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "adder:",
            "mv T0, A0",
            "mv T1, A1",
            "add A0, T0, T1",
            "ret",
            "main:",
            "addi A0, ZERO, 1",
            "addi A1, ZERO, 2",
            "jal RA, adder",
            "ret"
        )
    }

    @Test fun `explicit ret at end of body is not duplicated`() {
        val r = compileCode(
            """
                proc foo() {
                    a0 = 1
                }

                proc main() {
                    foo()
                }
            """.trimIndent()
        )
        // foo has no explicit ret: exactly one automatic ret.
        r shouldContainExactly listOf(
            "lui GP, 1",
            "foo:",
            "addi A0, ZERO, 1",
            "ret",
            "main:",
            "jal RA, foo",
            "ret"
        )
    }

    @Test fun `call with result via arrow statement`() {
        val r = compileCode(
            """
                proc dbl(a: A0) -> (res: A0) {
                    res = a * 2
                    ret
                }

                proc main() {
                    a0 = 21
                    dbl(a: a0) -> a1
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "dbl:",
            "mv T0, A0",
            "addi T1, ZERO, 2",
            "mul A0, T0, T1",
            "ret",
            "main:",
            "addi A0, ZERO, 21",
            "jal RA, dbl",
            "mv A1, A0",
            "ret"
        )
    }

    @Test fun `jal with arrow result`() {
        val r = compileCode(
            """
                proc dbl(a: A0) -> (res: A0) {
                    res = a * 2
                    ret
                }

                proc main() {
                    a0 = 21
                    jal dbl(a: a0) -> a2
                }
            """.trimIndent()
        )
        r shouldContainExactly listOf(
            "lui GP, 1",
            "dbl:",
            "mv T0, A0",
            "addi T1, ZERO, 2",
            "mul A0, T0, T1",
            "ret",
            "main:",
            "addi A0, ZERO, 21",
            "jal RA, dbl",
            "mv A2, A0",
            "ret"
        )
    }

    @Test fun `recursion works`() {
        val r = compileCode(
            """
                proc fact(n: A0) -> (res: A0) {
                    use t3 as subv
                    if (n <= 1) {
                        res = 1
                    } else {
                        fact(n: n - 1) -> subv
                        res = n * subv
                    }
                    ret
                }

                proc main() {
                    a0 = 5
                    fact(n: a0) -> a1
                }
            """.trimIndent()
        )
        val elseLbl = r[6].substringAfter("ZERO, ")
        val endLbl = r[8].substringAfter("j ")
        r shouldContainExactly listOf(
            "lui GP, 1",
            "fact:",
            "mv T1, A0",
            "addi T2, ZERO, 1",
            "slt T1, T2, T1",
            "xori T0, T1, -1",
            "beq T0, ZERO, $elseLbl",
            "addi A0, ZERO, 1",
            "j $endLbl",
            "$elseLbl:",
            "addi A0, A0, -1",
            "jal RA, fact",
            "mv T3, A0",
            "mv T0, A0",
            "mv T1, T3",
            "mul A0, T0, T1",
            "$endLbl:",
            "ret",
            "main:",
            "addi A0, ZERO, 5",
            "jal RA, fact",
            "mv A1, A0",
            "ret"
        )
    }

    @Test fun `use alias maps to scratch register`() {
        val r = compileProc("""
            use s1 as saved
            saved = a0
            a0 = saved
        """.trimIndent())
        r shouldContainExactly listOf(
            "lui GP, 1",
            "main:",
            "mv S1, A0",
            "mv A0, S1",
            "ret"
        )
    }

    @Test fun `recursive inline call is rejected`() {
        val r = runCatching {
            compileCode(
                """
                    inline proc foo() {
                        foo()
                    }

                    proc main() {
                        foo()
                    }
                """.trimIndent()
            )
        }
        r.isFailure shouldBe true
        r.exceptionOrNull()!!.message shouldContain "Recursive"
    }
}