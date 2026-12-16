package ru.trolsoft.therat.viper.compiler

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class PinTest {
    @Test fun `pin to reg`() {
        val r = compileCode("""
            pin CLK = 5
            
            proc main() {
                r0 = CLK 
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "movi R0, 4"
    }

    @Test fun `bus definition`() {
        val r = compileCode("""
            pin pinA0 = 30
            pin pinA1 = 31
            pin pinA2 = 32
            pin pinA3 = 33
            pin pinA4 = 34
            pin pinA5 = 35
            pin pinA6 = 36
            pin pinA7 = 37
                        
            proc buses_data() {
            	byte[] {
                    pinA0, pinA1, pinA2, pinA3, pinA4, pinA5, pinA6, pinA7
                }
            }

        """.trimIndent())

        r shouldHaveSize 9
        r[0] shouldBe "buses_data:"
        r[1] shouldBe ".db 29"
        r[2] shouldBe ".db 30"
        r[3] shouldBe ".db 31"
        r[4] shouldBe ".db 32"
        r[5] shouldBe ".db 33"
        r[6] shouldBe ".db 34"
        r[7] shouldBe ".db 35"
        r[8] shouldBe ".db 36"
    }

    @Test fun `if (pin) halt`() {
        val r = compileCode("""
            pin WR = 30

            proc main() {
                if (WR) halt
            }
        """.trimIndent())

        r shouldHaveSize 3
        val lblEnd = r.last().removeSuffix(":")
        r[0] shouldBe "jpc 29, $lblEnd"
        r[1] shouldBe "halt"
        r[2] shouldBe "$lblEnd:"
    }

    @Test fun `if (!pin) halt`() {
        val r = compileCode("""
            pin WR = 30

            proc main() {
                if (!WR) halt
            }
        """.trimIndent())

        r shouldHaveSize 3
        val lblEnd = r.last().removeSuffix(":")
        r[0] shouldBe "jps 29, $lblEnd"
        r[1] shouldBe "halt"
        r[2] shouldBe "$lblEnd:"
    }

    @Test fun `if (pin1 && pin2) halt`() {
        val r = compileCode("""
            pin WR = 30
            pin MEM = 20

            proc main() {
                if (WR && MEM) halt
            }
        """.trimIndent())

        r shouldHaveSize 4
        val lblEnd = r.last().removeSuffix(":")
        r[0] shouldBe "jpc 29, $lblEnd"
        r[1] shouldBe "jpc 19, $lblEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblEnd:"
    }

    @Test fun `if (pin) r0++ else halt`() {
        val r = compileCode("""
            pin WR = 30

            proc main() {
                if (WR) {
                    r0++
                } else {
                    halt
                }
            }
        """.trimIndent())

        r shouldHaveSize 6
        val lblElse = r[3].removeSuffix(":")
        val lblEnd = r.last().removeSuffix(":")
        r[0] shouldBe "jpc 29, $lblElse"
        r[1] shouldBe "inc R0"
        r[2] shouldBe "jmp $lblEnd"
        r[3] shouldBe "$lblElse:"
        r[4] shouldBe "halt"
        r[5] shouldBe "$lblEnd:"
    }

    @Test fun `if (pin && r0 == 0) r0++ else halt`() {
        val r = compileCode(
            """
            pin WR = 30

            proc main() {
                if (WR && (r0 == 0)) {
                    r0++
                } else {
                    halt
                }
            }
        """.trimIndent())

        r shouldHaveSize 8
        val lblElse = r[5].removeSuffix(":")
        val lblEnd = r.last().removeSuffix(":")

        r[0] shouldBe "jpc 29, $lblElse"
        r[1] shouldBe "and R0, R0"
        r[2] shouldBe "jnz $lblElse"
        r[3] shouldBe "inc R0"
        r[4] shouldBe "jmp $lblEnd"
        r[5] shouldBe "$lblElse:"
        r[6] shouldBe "halt"
        r[7] shouldBe "$lblEnd:"
    }

    @Test fun `if (pin1) halt else (pin2) nop`() {
        val r = compileCode("""
            pin WR = 30
            pin RD = 20

            proc main() {
                if (WR) {
                    halt
                } else if (!RD) {
                    nop
                }
            }
        """.trimIndent())

        r shouldHaveSize 8
        val lblEnd1 = r[7].removeSuffix(":")
        val lblEnd2 = r[6].removeSuffix(":")
        val lblElse = r[3].removeSuffix(":")
        r[0] shouldBe "jpc 29, $lblElse"
        r[1] shouldBe "halt"
        r[2] shouldBe "jmp $lblEnd1"
        r[3] shouldBe "$lblElse:"
        r[4] shouldBe "jps 19, $lblEnd2"
        r[5] shouldBe "nop"
        r[6] shouldBe "$lblEnd2:"
        r[7] shouldBe "$lblEnd1:"
    }
}