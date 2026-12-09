package ru.trolsoft.therat.viper.compiler

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import ru.trolsoft.compiler.compiler.CompilerException
import ru.trolsoft.therat.avr.compiler.andPrint
import kotlin.test.Test

class ViperCompilerTest {

    @Test fun `test rjmpf` () {
        compileHex("""
            proc first() {
                rjmpf second
            }
            
            proc second() {
                ret
            }
        """.trimIndent()) shouldBe "CC00C6"
    }

    @Test fun `test rjmpf error` () {
        shouldThrow<CompilerException> {
            compileHex("""
            proc first() {
                ret
            }
            
            proc sencond() {
                rjmpf first
            }
        """.trimIndent())
        }.message shouldBe "Wrong RJMPx direction"
    }

    @Test fun `test rjmpb` () {
        compileHex("""
            proc first() {
                ret
            }
            
            proc second() {
                rjmpb first
            }
        """.trimIndent()) shouldBe "C6CD03"
    }

    @Test fun `test rjmpb error` () {
        shouldThrow<CompilerException> {
            compileHex("""
            proc first() {
                rjmpb second
                nop
            }
            
            proc second() {
                ret
            }
        """.trimIndent())
        }.message shouldBe "Wrong RJMPx direction"
    }

    @Test fun `call proc with single pair arg`() {
        val r = compileCode("""
            proc main() {
                call subproc(0x12)
            }

            proc subproc(v: R5) {
                mem[0x10] = R5
            }
        """.trimIndent())
        r shouldHaveSize 4
        r[0] shouldBe "movi R5, 0x12"
        r[1] shouldBe "call subproc"
        r[2] shouldBe "subproc:"
        r[3] shouldBe "storei R5, 0x10"
    }

    @Test fun `saveregs (R3)`() {
        val r = compileProc("""
            saveregs(R3) {
                call    0x1234
            }
        """.trimIndent()
        )
        r shouldHaveSize 3
        r[0] shouldBe "push R3"
        r[1] shouldBe "call 0x1234"
        r[2] shouldBe "pop R3"
    }

    @Test fun `saveregs (R0, RX)`() {
        val r = compileProc("""
            saveregs(R0, RX) {
                call    0x1234
            }
        """.trimIndent()
        )
        r shouldHaveSize 7
        r[0] shouldBe "push R0"
        r[1] shouldBe "push R3"
        r[2] shouldBe "push R2"
        r[3] shouldBe "call 0x1234"
        r[4] shouldBe "pop R2"
        r[5] shouldBe "pop R3"
        r[6] shouldBe "pop R0"
    }

    @Test fun `simple function with argument`() {
        val r = compileCode("""
            proc myProc(arg: R0) {
                R7 = arg
            }
        """.trimIndent())
        r shouldHaveSize 2
        r[1] shouldBe "mov R7, R0"
    }

    @Test fun `syscall inline()`() {
        val r = compileCode("""
            inline proc uartRead() -> (b: r0) {
                syscall 0x00
            }
            
            proc main() {
                uartRead()
            }
        """.trimIndent())
        r shouldHaveSize 1
        r[0] shouldBe "syscall 0"
    }

    @Test fun `syscall inline with assign retval()`() {
        val r = compileCode("""
            inline proc uartRead() -> (b: r0) {
                syscall 0x00
            }
            
            proc main() {
                uartRead() -> r7
            }
        """.trimIndent())
        r shouldHaveSize 2
        r[0] shouldBe "syscall 0"
        r[1] shouldBe "mov R7, R0"
    }

    @Test fun `call proc with assign retval()`() {
        val r = compileCode("""
            proc uartRead() -> (b: r0) {
                ret
            }
            
            proc main() {
                call uartRead() -> r7
            }
        """.trimIndent())
        r shouldHaveSize 5
        r[0] shouldBe "uartRead:"
        r[1] shouldBe "ret"
        r[2] shouldBe "main:"
        r[3] shouldBe "call uartRead"
        r[4] shouldBe "mov R7, R0"
    }

    @Test fun `call proc without call error`() {
        shouldThrow<CompilerException>{
            compileCode("""
                proc uartRead() -> (b: r0) {
                    ret
                }
                
                proc main() {
                    uartRead() -> r7
                }
            """.trimIndent())
        }.message shouldBe "Procedure 'uartRead' is not inline and must be called with assembler command"
    }

    @Test fun `var = r0 = const div 2()`() {
        val r = compileCode("""
            const SIZE = 10
            var x: byte
            
            proc main() {
                x = r0 = SIZE/2                
            }
        """.trimIndent())
        r shouldHaveSize 2
        r[0] shouldBe "movi R0, 5"
        r[1] shouldBe "storei R0, 0"
    }

    @Test fun `reg = var`() {
        val r = compileCode("""
            var x: byte
            
            proc main() {
                r0 = x                
            }
        """.trimIndent())
        r shouldHaveSize 1
        r.first() shouldBe "loadi R0, 0"
    }

    @Test fun `reg = var hex`() {
        val r = compileHex("""
            var x: byte
            
            proc main() {
                r0 = x                
            }
        """.trimIndent())
        r shouldBe "8800"
    }

    @Test fun `procedures with reg pair arg`() {
        val r = compileCode("""
            inline proc setBackground(color: RX) {
                syscall 5
            }
            
            proc drawBlack(color: RX) {
                drawBy(0x0000)
            }
            
            proc drawBy(color: RX) {
            	setBackground(color)
            }
        """.trimIndent())
        r[0] shouldBe "drawBlack:"
        r[1] shouldBe "movi R3, 0"
        r[2] shouldBe "movi R2, 0"
        r[3] shouldBe "drawBy:"
        r[4] shouldBe "syscall 5"
    }

    @Test fun `functions calls with default args`() {
        val r = compileCode("""
            const DEFAULT_COLOR = 0
            
            proc drawObject(x: r4, y: r5) {
                drawObjectBy(color: DEFAULT_COLOR, x: r4, y: r5)
            }
            
            proc drawObjectBy(color: RX, x: r4, y: r5) {
            }
        """.trimIndent())
        r shouldHaveSize 4
        r[0] shouldBe "drawObject:"
        r[1] shouldBe "movi R3, 0"
        r[2] shouldBe "movi R2, 0"
        r[3] shouldBe "drawObjectBy:"
    }

    @Test fun `local use alias`() {
        val r = compileProc("""
            use r5 as x
            use r6 as y
            x = 1
            y = 2
        """.trimIndent())
        r shouldHaveSize 2
        r[0] shouldBe "movi R5, 1"
        r[1] shouldBe "movi R6, 2"
    }

    @Test fun `RX = var ptr`() {
        val r = compileCode("""
            var a1: byte[10]
            var a2: byte[20]
            
            proc main() {
                RX = a1
                RY = a2
            }
        """.trimIndent())
        r shouldHaveSize 4
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 0"
        r[2] shouldBe "movi R5, 0"
        r[3] shouldBe "movi R4, 0xA"
    }

    @Test fun `array with const size`() {
        val r = compileCode("""
            const SIZE = 10
            var a: byte[SIZE]
            
            proc main() {
                r0 = sizeof(a)
            }
        """.trimIndent())

        r shouldHaveSize 1
        r.first() shouldBe "movi R0, 10"
    }

    @Test fun `write to array const index`() {
        val r = compileCode("""
            var a: byte[10]
            
            proc main() {
                a[1] = r0
            }
        """.trimIndent())

        r shouldHaveSize 1
        r.first() shouldBe "storei R0, 0x1"
    }

    @Test fun `read from array const index`() {
        val r = compileCode("""
            var a: byte[10]
            
            proc main() {
                r0 = a[3]
            }
        """.trimIndent())

        r shouldHaveSize 1
        r.first() shouldBe "loadi R0, 0x3"
    }

    @Test fun `RX = str`() {
        val r = compileCode("""
            proc main() {
                RX = my_str
            }
            
            my_str: byte[] { "Str" }
        """.trimIndent())

        r shouldHaveSize 6
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 4"
        r[2] shouldBe "my_str:"
        r[3] shouldBe ".db 83"
        r[4] shouldBe ".db 116"
        r[5] shouldBe ".db 114"
    }

    @Test fun `RX = proc`() {
        val r = compileCode("""
            proc main() {
                RX = my_proc
            }
            
            proc my_proc() {
            }
        """.trimIndent())

        r shouldHaveSize 3
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 4"
        r[2] shouldBe "my_proc:"
    }

    @Test fun `RX = proc2`() {
        val r = compileCode("""
            proc main() {
                RX = my_proc
                nop
            }
            
            proc my_proc() {
            }
        """.trimIndent())

        r shouldHaveSize 4
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 5"
        r[2] shouldBe "nop"
        r[3] shouldBe "my_proc:"
    }

    @Test fun `proc with code offset arg`() {
        val r = compileCode("""
            proc main() {
                jmp    my_proc(my_proc)
            }
            
            proc my_proc(str: RZ) {
            }
        """.trimIndent())

        r shouldHaveSize 4
        r[0] shouldBe "movi R7, 0"
        r[1] shouldBe "movi R6, 7"
        r[2] shouldBe "jmp my_proc"
        r[3] shouldBe "my_proc:"
    }

    @Test fun `inline proc with code offset arg`() {
        val r = compileCode("""
            inline proc drawString(x: r0, y: r1, s: RX) {
                syscall 0x10
            }
            
            proc main() {
                drawString(x: 10, y: 20, s: my_str)
            }
            
            my_str: byte[] { "hi!" }
        """.trimIndent()).andPrint()

        r shouldHaveSize 9
        r[0] shouldBe "movi R0, 10"
        r[1] shouldBe "movi R1, 20"
        r[2] shouldBe "movi R3, 0"
        r[3] shouldBe "movi R2, 10"
        r[4] shouldBe "syscall 0x10"
        r[5] shouldBe "my_str:"
        r[6] shouldBe ".db 104"
        r[7] shouldBe ".db 105"
        r[8] shouldBe ".db 33"
    }

    @Test fun `R = sizeof(proc) simple data`() {
        val r = compileCode("""
            proc main() {
                r1 = sizeof(my_str)
            }
            
            proc my_str() {
                byte[] { "Str" }
            }
        """.trimIndent())

        r shouldHaveSize 5
        r[0] shouldBe "movi R1, 3"
        r[1] shouldBe "my_str:"
        r[2] shouldBe ".db 83"
        r[3] shouldBe ".db 116"
        r[4] shouldBe ".db 114"
    }

    @Test fun `R = sizeof(proc) simple code`() {
        val r = compileCode("""
            proc main() {
                r1 = sizeof(my_proc)
            }
            
            proc my_proc() {
                nop
            }
        """.trimIndent())

        r shouldHaveSize 3
        r[0] shouldBe "movi R1, 1"
        r[1] shouldBe "my_proc:"
        r[2] shouldBe "nop"
    }

    @Test fun `R = sizeof(proc) multiple data`() {
        val r = compileCode("""
            proc main() {
                r1 = sizeof(my_str)
            }
            
            proc my_str() {
                byte[] { "Str" }
                byte[] { "Next" }
            }
        """.trimIndent())

        r shouldHaveSize 9
        r[0] shouldBe "movi R1, 7"
        r[1] shouldBe "my_str:"
        r[2] shouldBe ".db 83"
        r[3] shouldBe ".db 116"
        r[4] shouldBe ".db 114"
        r[5] shouldBe ".db 78"
        r[6] shouldBe ".db 101"
        r[7] shouldBe ".db 120"
        r[8] shouldBe ".db 116"
    }

    @Test fun `R = sizeof(proc) code and data`() {
        val r = compileCode("""
            proc main() {
                r1 = sizeof(my_proc)
            }
            
            proc my_proc() {
                nop
                byte[] { "Str" }
            }
        """.trimIndent())

        r shouldHaveSize 6
        r[0] shouldBe "movi R1, 4"
        r[1] shouldBe "my_proc:"
        r[2] shouldBe "nop"
        r[3] shouldBe ".db 83"
        r[4] shouldBe ".db 116"
        r[5] shouldBe ".db 114"

    }
}