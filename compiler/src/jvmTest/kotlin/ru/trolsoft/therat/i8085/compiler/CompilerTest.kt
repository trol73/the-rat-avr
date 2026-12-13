package ru.trolsoft.therat.i8085.compiler

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class CompilerTest {
    @Test fun `byte array with const`() {
        val r = compileCode(
            """
            const C1 = 1
            const C2 = 10
            
            byte[] { C1, C2 }
        """.trimIndent())
        r shouldHaveSize 2

        r[0] shouldBe ".db 1"
        r[1] shouldBe ".db 10"
    }
}