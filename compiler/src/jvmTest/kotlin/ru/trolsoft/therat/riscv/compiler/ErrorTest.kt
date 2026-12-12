package ru.trolsoft.therat.riscv.compiler

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import ru.trolsoft.compiler.compiler.CompilerException
import kotlin.test.Test

class ErrorTest {

    @Test fun `unknown identifier in assignment`() {
        shouldThrow<CompilerException> {
            compileProc("a0 = unknown_var")
        }.message shouldContain "Wrong expression"
    }

    @Test fun `duplicate procedure name`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc foo() {
                }

                proc foo() {
                }
            """.trimIndent())
        }.message shouldContain "already defined"
    }

    @Test fun `duplicate variable name`() {
        shouldThrow<CompilerException> {
            compileCode("""
                var x: byte
                var x: byte

                proc main() {
                }
            """.trimIndent())
        }.message shouldContain "already exists"
    }

    @Test fun `invalid bit number in bitmask`() {
        shouldThrow<CompilerException> {
            compileProc("a0 = bitmask(32)")
        }.message shouldContain "Invalid bit number"
    }

    @Test fun `break without parent loop`() {
        shouldThrow<CompilerException> {
            compileProc("break")
        }.message shouldContain "Parent cycle not found"
    }

    @Test fun `sizeof on literal`() {
        shouldThrow<CompilerException> {
            compileProc("a0 = sizeof(10)")
        }.message shouldContain "Wrong expression"
    }

    @Test fun `undefined procedure call`() {
        shouldThrow<CompilerException> {
            compileProc("undefined_proc()")
        }.message shouldContain "not found"
    }

    @Test fun `saveregs is unsupported in v1`() {
        shouldThrow<CompilerException> {
            compileCode(
                """
                    proc main() {
                        saveregs(a0, a1) {
                            a0 = 1
                        }
                    }
                """.trimIndent()
            )
        }.message shouldContain "Unsupported"
    }
}