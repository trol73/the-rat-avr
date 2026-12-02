package ru.trolsoft.therat.viper.compiler

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class LoopTest {
    @Test
    fun `loop with reg alias`() {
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
}