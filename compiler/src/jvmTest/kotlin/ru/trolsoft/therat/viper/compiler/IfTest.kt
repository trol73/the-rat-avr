package ru.trolsoft.therat.viper.compiler

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class IfTest {

    @Test fun `if (r0 gr= 10)`() {
        val r = compileProc("""
            if (r0 >= 10) {
                r0 = 0
            }
        """.trimIndent())
        r shouldHaveSize 4
        r[0] shouldBe "cmpi R0, 10"
        r[1] shouldBe "main@if_end@2"
        r[2] shouldBe "xor R0, R0"
        r[3] shouldBe "main@if_end@:"
    }

}