package ru.trolsoft.therat.viper.compiler

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import ru.trolsoft.compiler.generator.ListingRec
import ru.trolsoft.therat.avr.compiler.andPrint
import kotlin.test.Test

class ViperListingTest {

    @Test fun `RX = proc`() {
        val r = compileToStrings("""
            proc main() {
                RX = my_proc
                ret
            }
            
            proc my_proc() {
            }
        """.trimIndent())

        r shouldHaveSize 5
        r[0] shouldBe "file.viper:1\t00000000: main:"
        r[1] shouldBe "file.viper:2\t00000000: 83 00    movi   R3, 0x0"
        r[2] shouldBe "file.viper:2\t00000002: 82 05    movi   R2, 0x5"
        r[3] shouldBe "file.viper:3\t00000004: C6       ret"
        r[4] shouldBe "file.viper:6\t00000005: my_proc:"
    }

    @Test
    fun `deferred numbers resolved as hex number`() {
        val r = compileToStrings("""
            proc main() {
                R1 = sizeof(str_game_over)
            }
            
            proc str_game_over() {
            	byte[] { "Game over!" }
            }
            """.trimIndent()).andPrint()

        r[1] shouldBe "file.viper:2\t00000000: 81 0A    movi   R1, 0xA"
    }

    private fun compile(code: String): List<ListingRec> =
        mutableListOf<ListingRec>().also {
            compileCode(code, listing = it)
        }

    private fun compileToStrings(code: String): List<String> =
        compile(code).map { it.toString() }
}