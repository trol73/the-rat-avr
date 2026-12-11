package ru.trolsoft.therat.viper.compiler

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class LoopTest {
    @Test fun `loop with reg alias`() {
        val r = compileCode("""
            var v: byte
            
            proc main() {
                use r5 as cnt
            
                loop (cnt = v) {
                }
            }
        """.trimIndent())

        r shouldHaveSize 5
        val lblStart = r[1].removeSuffix(":")
        val lblEnd = r[4].removeSuffix(":")
        r[0] shouldBe "loadi R5, 0"
        r[1] shouldBe "$lblStart:"
        r[2] shouldBe "dec R5"
        r[3] shouldBe "jnz $lblStart"
        r[4] shouldBe "$lblEnd:"
    }

    @Test
    fun `loop with if-break`() {
        val r = compileProc("""
            loop {
		        if (r0 == 10) break
	        }
        """.trimIndent())

        r shouldHaveSize 4
        val lblStart = r[0].removeSuffix(":")
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "$lblStart:"
        r[1] shouldBe "cmpi R0, 10"
        r[2] shouldBe "jnz $lblStart"
        r[3] shouldBe "$lblEnd:"
    }

    @Test
    fun `loop with counter and body`() {
        val r = compileCode("""
            proc main() {
                use r5 as cnt
                
                loop (cnt = 5) {
                    r0 = 1
                }
            }
        """.trimIndent())

        r shouldHaveSize 6
        val lblStart = r[1].removeSuffix(":")
        val lblEnd = r[5].removeSuffix(":")
        r[0] shouldBe "movi R5, 5"
        r[1] shouldBe "$lblStart:"
        r[2] shouldBe "movi R0, 1"
        r[3] shouldBe "dec R5"
        r[4] shouldBe "jnz $lblStart"
        r[5] shouldBe "$lblEnd:"
    }

    @Test
    fun `loop with counter and multiple statements`() {
        val r = compileCode("""
            proc main() {
                use r5 as cnt
                
                loop (cnt = 3) {
                    r0 = 1
                    r1 = 2
                    r2 = 3
                }
            }
        """.trimIndent())

        r shouldHaveSize 8
        val lblStart = r[1].removeSuffix(":")
        val lblEnd = r[7].removeSuffix(":")
        r[0] shouldBe "movi R5, 3"
        r[1] shouldBe "$lblStart:"
        r[2] shouldBe "movi R0, 1"
        r[3] shouldBe "movi R1, 2"
        r[4] shouldBe "movi R2, 3"
        r[5] shouldBe "dec R5"
        r[6] shouldBe "jnz $lblStart"
        r[7] shouldBe "$lblEnd:"
    }

    @Test
    fun `loop with break in middle`() {
        val r = compileCode("""
            proc main() {
                use r5 as cnt
                
                loop (cnt = 10) {
                    r0 = 1
                    if (r0 == 2) break
                    r1 = 2
                }
            }
        """.trimIndent())

        r shouldHaveSize 9
        val lblStart = r[1].removeSuffix(":")
        val lblEnd = r[8].removeSuffix(":")
        r[0] shouldBe "movi R5, 10"
        r[1] shouldBe "$lblStart:"
        r[2] shouldBe "movi R0, 1"
        r[3] shouldBe "cmpi R0, 2"
        r[4] shouldBe "jz $lblEnd"
        r[5] shouldBe "movi R1, 2"
        r[6] shouldBe "dec R5"
        r[7] shouldBe "jnz $lblStart"
        r[8] shouldBe "$lblEnd:"
    }

    @Test
    fun `loop with continue`() {
        val r = compileCode("""
            proc main() {
                use r5 as cnt
                
                loop (cnt = 5) {
                    if (r0 == 0) continue
                    r1 = 1
                }
            }
        """.trimIndent())

        r shouldHaveSize 8
        val lblStart = r[1].removeSuffix(":")
        val lblEnd = r[7].removeSuffix(":")
        r[0] shouldBe "movi R5, 5"
        r[1] shouldBe "$lblStart:"
        r[2] shouldBe "and R0, R0"
        r[3] shouldBe "jz $lblStart"
        r[4] shouldBe "movi R1, 1"
        r[5] shouldBe "dec R5"
        r[6] shouldBe "jnz $lblStart"
        r[7] shouldBe "$lblEnd:"
    }

    @Test
    fun `nested loops`() {
        val r = compileCode("""
            proc main() {
                use r5 as i
                use r6 as j
                
                loop (i = 3) {
                    loop (j = 2) {
                        r0 = 1
                    }
                }
            }
        """.trimIndent())

        r shouldHaveSize 11
        val lblOuterStart = r[1].removeSuffix(":")
        val lblInnerStart = r[3].removeSuffix(":")
        val lblInnerEnd = r[7].removeSuffix(":")
        val lblOuterEnd = r[10].removeSuffix(":")
        
        r[0] shouldBe "movi R5, 3"
        r[1] shouldBe "$lblOuterStart:"
        r[2] shouldBe "movi R6, 2"
        r[3] shouldBe "$lblInnerStart:"
        r[4] shouldBe "movi R0, 1"
        r[5] shouldBe "dec R6"
        r[6] shouldBe "jnz $lblInnerStart"
        r[7] shouldBe "$lblInnerEnd:"
        r[8] shouldBe "dec R5"
        r[9] shouldBe "jnz $lblOuterStart"
        r[10] shouldBe "$lblOuterEnd:"
    }

    @Test
    fun `infinite loop without break`() {
        val r = compileProc("""
            loop {
                r0 = 1
                nop
            }
        """.trimIndent())

        r shouldHaveSize 4
        val lblStart = r[0].removeSuffix(":")
        r[0] shouldBe "$lblStart:"
        r[1] shouldBe "movi R0, 1"
        r[2] shouldBe "nop"
        r[3] shouldBe "jmp $lblStart"
    }

    @Test
    fun `loop with break only`() {
        val r = compileProc("""
            loop {
                nop
                if (r0 == 1) break
            }
        """.trimIndent())

        r shouldHaveSize 5
        val lblStart = r[0].removeSuffix(":")
        val lblEnd = r[4].removeSuffix(":")
        r[0] shouldBe "$lblStart:"
        r[1] shouldBe "nop"
        r[2] shouldBe "cmpi R0, 1"
        r[3] shouldBe "jnz $lblStart"
        r[4] shouldBe "$lblEnd:"
    }

    @Test
    fun `loop with counter using direct register`() {
        val r = compileCode("""
            proc main() {
                loop (r5 = 4) {
                    r0++
                }
            }
        """.trimIndent())

        r shouldHaveSize 6
        val lblStart = r[1].removeSuffix(":")
        val lblEnd = r[5].removeSuffix(":")
        r[0] shouldBe "movi R5, 4"
        r[1] shouldBe "$lblStart:"
        r[2] shouldBe "inc R0"
        r[3] shouldBe "dec R5"
        r[4] shouldBe "jnz $lblStart"
        r[5] shouldBe "$lblEnd:"
    }

    @Test
    fun `loop with break and code after break`() {
        val r = compileCode("""
            proc main() {
                use r5 as cnt
                
                loop (cnt = 5) {
                    if (r0 == 3) break
                    r1++
                }
                r2 = 99
            }
        """.trimIndent())

        r shouldHaveSize 9
        val lblStart = r[1].removeSuffix(":")
        val lblEnd = r[7].removeSuffix(":")
        
        r[0] shouldBe "movi R5, 5"
        r[1] shouldBe "$lblStart:"
        r[2] shouldBe "cmpi R0, 3"
        r[3] shouldBe "jz $lblEnd"
        r[4] shouldBe "inc R1"
        r[5] shouldBe "dec R5"
        r[6] shouldBe "jnz $lblStart"
        r[7] shouldBe "$lblEnd:"
        r[8] shouldBe "movi R2, 99"
    }

    @Test fun `multiple breaks in loop compile`() {
        val r = compileCode("""
            proc main() {
                use r5 as cnt
                loop (cnt = 10) {
                    if (r0 == 1) break
                    if (r0 == 2) break
                    nop
                }
            }
        """.trimIndent())

        r shouldHaveSize 10
        r[0] shouldBe "movi R5, 10"
        r[1] shouldBe "main@loop@3:"
        r[2] shouldBe "cmpi R0, 1"
        r[3] shouldBe "jz main@loopEnd@3"
        r[4] shouldBe "cmpi R0, 2"
        r[5] shouldBe "jz main@loopEnd@3"
        r[6] shouldBe "nop"
        r[7] shouldBe "dec R5"
        r[8] shouldBe "jnz main@loop@3"
        r[9] shouldBe "main@loopEnd@3:"
    }

}