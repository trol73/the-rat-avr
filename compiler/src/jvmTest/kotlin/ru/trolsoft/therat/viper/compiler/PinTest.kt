package ru.trolsoft.therat.viper.compiler

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import ru.trolsoft.compiler.compiler.CompilerException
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

    // --- $chip_size(n) directive ---
    //
    // Pins are declared relative to a DIP-40 panel.
    //
    // A chip of size n is inserted into the panel aligned with pin 1 at the top:
    //  - left column: chip pins 1..n/2 map to panel pins 1..n/2 (no shift);
    //  - right column: chip pins n/2+1..n map to panel pins (40-n+n/2+1)..40,
    //    i.e. panel pin = chip pin + (40 - n).
    //
    // For example, DIP-16: chip pin 1 -> panel pin 1, chip pin 8 -> panel pin 8,
    // chip pin 9 -> panel pin 33, chip pin 16 -> panel pin 40.
    //
    // The default chip size is 40 (identity mapping). The size is set with
    // the $chip_size(n) directive; n must be even and in 2..40. The directive
    // may appear any number of times and affects only the pins declared after
    // it; each pin declaration is remapped with the current size.
    //
    // All pin references (expressions, data blocks, if-conditions) resolve to
    // the 0-based panel pin number, as usual.

    @Test fun `default chip size is DIP-40`() {
        val r = compileCode($$"""
            pin CLK = 30

            proc main() {
                r0 = CLK
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "movi R0, 29"
    }

    @Test fun `explicit chip_size 40 is identity`() {
        val r = compileCode($$"""
            $chip_size(40)

            pin WR = 30

            proc main() {
                r0 = WR
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "movi R0, 29"
    }

    @Test fun `chip_size 16 - pin 1 maps to panel pin 1`() {
        val r = compileCode($$"""
            $chip_size(16)

            pin CLK = 1

            proc main() {
                r0 = CLK
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "xor R0, R0"
    }

    @Test fun `chip_size 16 - pin 16 maps to panel pin 40`() {
        val r = compileCode($$"""
            $chip_size(16)

            pin D7 = 16

            proc main() {
                r0 = D7
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "movi R0, 39"
    }

    @Test fun `chip_size 16 - left column pins are not shifted`() {
        val r = compileCode($$"""
            $chip_size(16)

            pin A7 = 8

            proc main() {
                r0 = A7
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "movi R0, 7"
    }

    @Test fun `chip_size 16 - right column pins are shifted to the panel top`() {
        val r = compileCode($$"""
            $chip_size(16)

            pin Q = 9

            proc main() {
                r0 = Q
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "movi R0, 32"
    }

    @Test fun `chip_size 16 - if (pin) uses remapped number`() {
        val r = compileCode($$"""
            $chip_size(16)

            pin WR = 16

            proc main() {
                if (WR) halt
            }
        """.trimIndent())

        r shouldHaveSize 3
        val lblEnd = r.last().removeSuffix(":")
        r[0] shouldBe "jpc 39, $lblEnd"
        r[1] shouldBe "halt"
        r[2] shouldBe "$lblEnd:"
    }

    @Test fun `chip_size 16 - if (!pin) uses remapped number`() {
        val r = compileCode($$"""
            $chip_size(16)

            pin WR = 16

            proc main() {
                if (!WR) halt
            }
        """.trimIndent())

        r shouldHaveSize 3
        val lblEnd = r.last().removeSuffix(":")
        r[0] shouldBe "jps 39, $lblEnd"
        r[1] shouldBe "halt"
        r[2] shouldBe "$lblEnd:"
    }

    @Test fun `chip_size 16 - data block uses remapped numbers`() {
        val r = compileCode($$"""
            $chip_size(16)

            pin p1 = 1
            pin p8 = 8
            pin p9 = 9
            pin p16 = 16

            proc buses_data() {
                byte[] {
                    p1, p8, p9, p16
                }
            }
        """.trimIndent())

        r shouldHaveSize 5
        r[0] shouldBe "buses_data:"
        r[1] shouldBe ".db 0"
        r[2] shouldBe ".db 7"
        r[3] shouldBe ".db 32"
        r[4] shouldBe ".db 39"
    }

    @Test fun `chip_size 8`() {
        val r = compileCode($$"""
            $chip_size(8)

            pin D4 = 5
            pin D7 = 8

            proc main() {
                r0 = D4
                r1 = D7
            }
        """.trimIndent())

        r shouldHaveSize 2
        r[0] shouldBe "movi R0, 36"
        r[1] shouldBe "movi R1, 39"
    }

    @Test fun `chip_size 20`() {
        val r = compileCode($$"""
            $chip_size(20)

            pin Q0 = 11
            pin Q9 = 20

            proc main() {
                r0 = Q0
                r1 = Q9
            }
        """.trimIndent())

        r shouldHaveSize 2
        r[0] shouldBe "movi R0, 30"
        r[1] shouldBe "movi R1, 39"
    }

    @Test fun `multiple chip_size directives - last one wins`() {
        val r = compileCode($$"""
            $chip_size(16)
            $chip_size(8)

            pin D7 = 8

            proc main() {
                r0 = D7
            }
        """.trimIndent())

        r shouldHaveSize 1
        r[0] shouldBe "movi R0, 39"
    }

    @Test fun `chip_size affects only following pins`() {
        val r = compileCode($$"""
            $chip_size(16)
            pin A = 1

            $chip_size(8)
            pin B = 8

            proc main() {
                r0 = A
                r1 = B
            }
        """.trimIndent())

        r shouldHaveSize 2
        r[0] shouldBe "xor R0, R0"
        r[1] shouldBe "movi R1, 39"
    }

    @Test fun `chip_size 0 is invalid`() {
        shouldThrow<CompilerException> {
            compileCode($$"""
                $chip_size(0)
            """.trimIndent())
        }.message shouldContain "Wrong chip size"
    }

    @Test fun `chip_size odd number is invalid`() {
        shouldThrow<CompilerException> {
            compileCode($$"""
                $chip_size(15)
            """.trimIndent())
        }.message shouldContain "Wrong chip size"
    }

    @Test fun `chip_size greater than 40 is invalid`() {
        shouldThrow<CompilerException> {
            compileCode($$"""
                $chip_size(42)
            """.trimIndent())
        }.message shouldContain "Wrong chip size"
    }

    @Test fun `chip_size without argument is an error`() {
        shouldThrow<CompilerException> {
            compileCode($$"""
                $chip_size
                // no size given

                pin CLK = 1
            """.trimIndent())
        }.message shouldContain "Argument expected"
    }

    @Test fun `pin number greater than chip size is an error`() {
        shouldThrow<CompilerException> {
            compileCode($$"""
                $chip_size(8)

                pin CLK = 12
            """.trimIndent())
        }.message shouldContain "Wrong pin number"
    }
}