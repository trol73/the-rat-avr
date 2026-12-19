package ru.trolsoft.therat.viper.compiler

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import ru.trolsoft.compiler.compiler.CompilerException
import kotlin.test.Test

class ErrorTest {

    @Test fun `unknown identifier in assignment`() {
        shouldThrow<CompilerException> {
            compileProc("r0 = unknown_var")
        }.message shouldContain "Unknown identifier: unknown_var"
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

    @Test fun `pin number out of range`() {
        shouldThrow<CompilerException> {
            compileCode("""
                pin CLK = 0
            """.trimIndent())
        }.message shouldContain "Wrong pin number"

        shouldThrow<CompilerException> {
            compileCode("""
                pin CLK = 41
            """.trimIndent())
        }.message shouldContain "Wrong pin number"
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

    @Test fun `duplicate constant name`() {
        shouldThrow<CompilerException> {
            compileCode("""
                const A = 10
                const A = 20
                
                proc main() {
                }
            """.trimIndent())
        }.message shouldContain "already defined"
    }

    @Test fun `duplicate label name`() {
        shouldThrow<Exception> {
            compileCode("""
                proc main() {
                    lbl:
                        nop
                    lbl:
                        nop
                }
            """.trimIndent())
        }.message shouldContain "already defined"
    }


    @Test fun `invalid bit number in bitmask negative`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    r0 = bitmask(-1)
                }
            """.trimIndent())
        }.message shouldContain "Invalid bit number"
    }

    @Test fun `invalid bit number in bitmask too large`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    r0 = bitmask(10)
                }
            """.trimIndent())
        }.message shouldContain "Invalid bit number"
    }

    @Test fun `bitmask with bit 16`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    r0 = bitmask(16)
                }
            """.trimIndent())
        }.message shouldContain "Invalid bit number"
    }

    @Test fun `break without parent loop`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    break
                }
            """.trimIndent())
        }.message shouldContain "Unexpected expression"
    }

    @Test fun `continue without parent loop`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    continue
                }
            """.trimIndent())
        }.message shouldContain "Unexpected expression"
    }

    @Test fun `undefined constant in expression`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    r0 = UNDEFINED_CONST
                }
            """.trimIndent())
        }.message shouldContain "Unknown identifier: UNDEFINED_CONST"
    }

    @Test fun `undefined procedure call`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    undefined_proc()
                }
            """.trimIndent())
        }.message shouldContain "not found"
    }

    @Test fun `duplicate use alias in procedure`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    use r5 as tmp
                    use r6 as tmp
                    tmp = 1
                }
            """.trimIndent())
        }.message shouldContain "already defined"
    }

    @Test fun `reuse without alias in procedure`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    reuse r0 as local_tmp
                }
            """.trimIndent())
        }.message shouldContain "No alias found"
    }

    @Test fun `sizeof on non-variable literal`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    r0 = sizeof(10)
                }
            """.trimIndent())
        }.message shouldContain "Wrong expression"
    }

    @Test fun `high on register not allowed`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    r0 = high(r0)
                }
            """.trimIndent())
        }.message shouldContain "Wrong expression"
    }

    @Test fun `low on register not allowed`() {
        shouldThrow<CompilerException> {
            compileCode("""
                proc main() {
                    r0 = low(r0)
                }
            """.trimIndent())
        }.message shouldContain "Wrong expression"
    }

    @Test fun `duplicate data array`() {
        shouldThrow<CompilerException> {
            compileCode("""
                my_data: byte[] { 1, 2, 3 }
                
                proc main() {
                    RX = my_data
                }
                
                my_data: byte[] { 4, 5, 6 }
            """.trimIndent())
        }.message shouldContain "already defined"
    }

    @Test fun `recursive inline call`() {
        shouldThrow<CompilerException> {
            compileCode("""
                inline proc foo() {
                    foo()
                }
                
                proc main() {
                    foo()
                }
            """.trimIndent())
        }.message shouldContain "Recursive"
    }

    @Test fun `wrong arg name`() {
        shouldThrow<CompilerException> {
            compileCode("""
                inline proc pinOutput(p: r0) {
                	syscall 0x17
                }
                
                proc main() {
                    pinOutput(unexists)
                }
            """.trimIndent())
        }.message shouldContain "Unknown identifier: unexists"
    }

    @Test fun `r1 = mem(Z)`() {
        shouldThrow<CompilerException> {
            compileProc("r1 = mem[Z]")
        }.message shouldContain "Memory load requires RZ register pair as index"
    }

    @Test fun `r1 = mem(RX)`() {
        shouldThrow<CompilerException> {
            compileProc("r1 = mem[RX]")
        }.message shouldContain "Memory load requires RZ register pair as index"
    }
}
