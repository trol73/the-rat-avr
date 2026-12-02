package ru.trolsoft.therat.viper.compiler

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import ru.trolsoft.therat.avr.compiler.andPrint

class IfTest {

    @Test fun `if (r0 gr= 10)`() {
        val r = compileProc("""
            if (r0 >= 10) {
                r0 = 0
            }
        """.trimIndent())
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmpi R0, 10"
        r[1] shouldBe "jc $lblEnd"
        r[2] shouldBe "xor R0, R0"
        r[3] shouldBe "$lblEnd:"
    }

    @Test fun `if (r0 == 0) nop`() {
        val r = compileProc("""
            if (r0 == 0) {
                nop
            }
        """.trimIndent())
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmpi R0, 0"
        r[1] shouldBe "jnz $lblEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "$lblEnd:"
    }

    @Test fun `if (r0 == 1) nop`() {
        val r = compileProc("""
            if (r0 == 1) {
                nop
            }
        """.trimIndent())
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmpi R0, 1"
        r[1] shouldBe "jnz $lblEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "$lblEnd:"
    }

    @Test fun `if (r0 &= bitmask(1)) halt`() {
        val r = compileProc("if (r0 &= bitmask(1)) halt")
        r shouldHaveSize 4
        val lblIfEnd = r[3].removeSuffix(":")
        r[0] shouldBe "andi R0, 0b10"
        r[1] shouldBe "jz $lblIfEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (r0 &= 1) halt`() {
        val r = compileProc("if (r0 &= 1) halt")
        r shouldHaveSize 4
        val lblIfEnd = r[3].removeSuffix(":")
        r[0] shouldBe "andi R0, 1"
        r[1] shouldBe "jz $lblIfEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblIfEnd:"
    }
    @Test fun `if (r0 &= bitmask(7)) nop halt`() {
        val r = compileProc("""
            if (r0 &= bitmask(7)) {
                nop
                halt
            }
        """.trimIndent())
        r shouldHaveSize 5
        val lblIfEnd = r[4].removeSuffix(":")
        r[0] shouldBe "andi R0, 0b10000000"
        r[1] shouldBe "jz $lblIfEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "halt"
        r[4] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (!(r0 &= bitmask(1))) halt`() {
        val r = compileProc("if (!(r0 &= bitmask(1))) halt")
        r shouldHaveSize 4
        val lblIfEnd = r[3].removeSuffix(":")
        r[0] shouldBe "andi R0, 0b10"
        r[1] shouldBe "jnz $lblIfEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (!(r0 &= bitmask(7))) nop halt`() {
        val r = compileProc("""
            if (!(r0 &= bitmask(7))) {
                nop
                halt
            }
        """.trimIndent())
        r shouldHaveSize 5
        val lblIfEnd = r[4].removeSuffix(":")
        r[0] shouldBe "andi R0, 0b10000000"
        r[1] shouldBe "jnz $lblIfEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "halt"
        r[4] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (r0 or= bitmask(1)) halt`() {
        val r = compileProc("if (r0 |= bitmask(1)) halt")
        r shouldHaveSize 4
        val lblIfEnd = r[3].removeSuffix(":")
        r[0] shouldBe "ori R0, 0b10"
        r[1] shouldBe "jz $lblIfEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (r0 or= bitmask(7)) nop halt`() {
        val r = compileProc("""
            if (r0 |= bitmask(7)) {
                nop
                halt
            }
        """.trimIndent())
        r shouldHaveSize 5
        val lblIfEnd = r[4].removeSuffix(":")
        r[0] shouldBe "ori R0, 0b10000000"
        r[1] shouldBe "jz $lblIfEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "halt"
        r[4] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (!(r0 or= bitmask(1))) halt`() {
        val r = compileProc("if (!(r0 |= bitmask(1))) halt")
        r shouldHaveSize 4
        val lblIfEnd = r[3].removeSuffix(":")
        r[0] shouldBe "ori R0, 0b10"
        r[1] shouldBe "jnz $lblIfEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (!(r0 or= bitmask(7))) nop halt`() {
        val r = compileProc("""
            if (!(r0 |= bitmask(7))) {
                nop
                halt
            }
        """.trimIndent())
        r shouldHaveSize 5
        val lblIfEnd = r[4].removeSuffix(":")
        r[0] shouldBe "ori R0, 0b10000000"
        r[1] shouldBe "jnz $lblIfEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "halt"
        r[4] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (r0 ^= bitmask(1)) halt`() {
        val r = compileProc("if (r0 ^= bitmask(1)) halt")
        r shouldHaveSize 4
        val lblIfEnd = r[3].removeSuffix(":")
        r[0] shouldBe "xori R0, 0b10"
        r[1] shouldBe "jz $lblIfEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (r0 ^= bitmask(7)) nop halt`() {
        val r = compileProc("""
            if (r0 ^= bitmask(7)) {
                nop
                halt
            }
        """.trimIndent())
        r shouldHaveSize 5
        val lblIfEnd = r[4].removeSuffix(":")
        r[0] shouldBe "xori R0, 0b10000000"
        r[1] shouldBe "jz $lblIfEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "halt"
        r[4] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (!(r0 ^= bitmask(1))) halt`() {
        val r = compileProc("if (!(r0 ^= bitmask(1))) halt")
        r shouldHaveSize 4
        val lblIfEnd = r[3].removeSuffix(":")
        r[0] shouldBe "xori R0, 0b10"
        r[1] shouldBe "jnz $lblIfEnd"
        r[2] shouldBe "halt"
        r[3] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (!(r0 ^= bitmask(7))) nop halt`() {
        val r = compileProc("""
            if (!(r0 ^= bitmask(7))) {
                nop
                halt
            }
        """.trimIndent())
        r shouldHaveSize 5
        val lblIfEnd = r[4].removeSuffix(":")
        r[0] shouldBe "xori R0, 0b10000000"
        r[1] shouldBe "jnz $lblIfEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "halt"
        r[4] shouldBe "$lblIfEnd:"
    }

    @Test fun `if (r0 == r1) nop`() {
        val r = compileProc("""
            if (r0 == r1) {
                nop
            }
        """.trimIndent()).andPrint()
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmp R1, R0"
        r[1] shouldBe "jnz $lblEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "$lblEnd:"
    }

    @Test fun `if (r3 == r1) nop`() {
        val r = compileProc("""
            if (r3 == r0) {
                nop
            }
        """.trimIndent()).andPrint()
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmp R3, R0"
        r[1] shouldBe "jnz $lblEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "$lblEnd:"
    }

    @Test fun `if (r0 != r1) nop`() {
        val r = compileProc("""
            if (r0 != r1) {
                nop
            }
        """.trimIndent()).andPrint()
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmp R1, R0"
        r[1] shouldBe "jz $lblEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "$lblEnd:"
    }

    @Test fun `if (r3 != r0) nop`() {
        val r = compileProc("""
            if (r3 != r0) {
                nop
            }
        """.trimIndent()).andPrint()
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmp R3, R0"
        r[1] shouldBe "jz $lblEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "$lblEnd:"
    }
}