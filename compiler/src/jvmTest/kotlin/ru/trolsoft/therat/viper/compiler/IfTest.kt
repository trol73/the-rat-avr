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
        """.trimIndent()).andPrint()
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
        """.trimIndent()).andPrint()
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
        """.trimIndent()).andPrint()
        r shouldHaveSize 4
        val lblEnd = r[3].removeSuffix(":")
        r[0] shouldBe "cmpi R0, 1"
        r[1] shouldBe "jnz $lblEnd"
        r[2] shouldBe "nop"
        r[3] shouldBe "$lblEnd:"
    }
}