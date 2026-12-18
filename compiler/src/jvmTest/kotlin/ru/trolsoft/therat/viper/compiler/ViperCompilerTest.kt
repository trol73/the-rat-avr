package ru.trolsoft.therat.viper.compiler

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import ru.trolsoft.compiler.compiler.CompilerException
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

    @Test fun `var = ++r1`() {
        val r = compileCode("""
            var x: byte
            
            proc main() {
                x = ++r1                
            }
        """.trimIndent())
        r shouldHaveSize 2
        r[0] shouldBe "inc R1"
        r[1] shouldBe "storei R1, 0"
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

    @Test fun `RX = str, multiple`() {
        val r = compileCode("""
            proc main() {
                RX = my_str_1
                RX = my_str_2
                RX = my_str_3
            }
            
            my_str_1: byte[] { "ABC" }
            my_str_2: byte[] { "def" }
            my_str_3: byte[] { "FGH" }
        """.trimIndent())

        r shouldHaveSize 18
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 12"
        r[2] shouldBe "movi R3, 0"
        r[3] shouldBe "movi R2, 15"
        r[4] shouldBe "movi R3, 0"
        r[5] shouldBe "movi R2, 18"
        r[6] shouldBe "my_str_1:"
        r[7] shouldBe ".db 65"
        r[8] shouldBe ".db 66"
        r[9] shouldBe ".db 67"
        r[10] shouldBe "my_str_2:"
        r[11] shouldBe ".db 100"
        r[12] shouldBe ".db 101"
        r[13] shouldBe ".db 102"
        r[14] shouldBe "my_str_3:"
        r[15] shouldBe ".db 70"
        r[16] shouldBe ".db 71"
        r[17] shouldBe ".db 72"
    }

    @Test fun `RX = str, even sizes`() {
        val r = compileCode("""
            proc main() {
                RX = my_str_1
                RX = my_str_2
            }
            
            my_str_1: byte[] { "ABCD" }
            my_str_2: byte[] { "efgh" }
        """.trimIndent())

        r shouldHaveSize 14
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 8"
        r[2] shouldBe "movi R3, 0"
        r[3] shouldBe "movi R2, 12"
        r[4] shouldBe "my_str_1:"
        r[5] shouldBe ".db 65"
        r[6] shouldBe ".db 66"
        r[7] shouldBe ".db 67"
        r[8] shouldBe ".db 68"
        r[9] shouldBe "my_str_2:"
        r[10] shouldBe ".db 101"
        r[11] shouldBe ".db 102"
        r[12] shouldBe ".db 103"
        r[13] shouldBe ".db 104"
    }

    @Test fun `RX = str, odd and even sizes`() {
        val r = compileCode("""
            proc main() {
                RX = my_str_1
                RX = my_str_2
                RX = my_str_3
            }
            
            my_str_1: byte[] { "AB" }
            my_str_2: byte[] { "CDE" }
            my_str_3: byte[] { "FGHIJ" }
        """.trimIndent())

        r shouldHaveSize 19
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 12"
        r[2] shouldBe "movi R3, 0"
        r[3] shouldBe "movi R2, 14"
        r[4] shouldBe "movi R3, 0"
        r[5] shouldBe "movi R2, 17"
        r[6] shouldBe "my_str_1:"
        r[7] shouldBe ".db 65"
        r[8] shouldBe ".db 66"
        r[9] shouldBe "my_str_2:"
        r[10] shouldBe ".db 67"
        r[11] shouldBe ".db 68"
        r[12] shouldBe ".db 69"
        r[13] shouldBe "my_str_3:"
        r[14] shouldBe ".db 70"
        r[15] shouldBe ".db 71"
        r[16] shouldBe ".db 72"
        r[17] shouldBe ".db 73"
        r[18] shouldBe ".db 74"
    }

    @Test fun `RX = data, numeric arrays`() {
        val r = compileCode("""
            proc main() {
                RX = my_data
                RX = my_other
            }
            
            my_data: byte[] { 1, 2, 3 }
            my_other: byte[] { 4, 5, 6, 7 }
        """.trimIndent())

        r shouldHaveSize 13
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 8"
        r[2] shouldBe "movi R3, 0"
        r[3] shouldBe "movi R2, 11"
        r[4] shouldBe "my_data:"
        r[5] shouldBe ".db 1"
        r[6] shouldBe ".db 2"
        r[7] shouldBe ".db 3"
        r[8] shouldBe "my_other:"
        r[9] shouldBe ".db 4"
        r[10] shouldBe ".db 5"
        r[11] shouldBe ".db 6"
        r[12] shouldBe ".db 7"
    }

    @Test fun `RX = str after unlabeled data`() {
        val r = compileCode("""
            proc main() {
                RX = my_str
            }
            
            byte[] { 1, 2, 3, 4, 5 }
            my_str: byte[] { "AB" }
        """.trimIndent())

        r shouldHaveSize 10
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 9"
        r[2] shouldBe ".db 1"
        r[3] shouldBe ".db 2"
        r[4] shouldBe ".db 3"
        r[5] shouldBe ".db 4"
        r[6] shouldBe ".db 5"
        r[7] shouldBe "my_str:"
        r[8] shouldBe ".db 65"
        r[9] shouldBe ".db 66"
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

    @Test fun `RX = proc after data block`() {
        val r = compileCode("""
            proc main() {
                RX = my_proc
            }
            
            my_str: byte[] { "ABC" }
            
            proc my_proc() {
            }
        """.trimIndent())

        r shouldHaveSize 7
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 7"
        r[2] shouldBe "my_str:"
        r[3] shouldBe ".db 65"
        r[4] shouldBe ".db 66"
        r[5] shouldBe ".db 67"
        r[6] shouldBe "my_proc:"
    }

    @Test fun `RX = proc after even data block`() {
        val r = compileCode("""
            proc main() {
                RX = my_proc
            }
            
            my_str: byte[] { "AB" }
            
            proc my_proc() {
            }
        """.trimIndent())

        // A 2-byte (even) data block is not padded, so my_proc starts right
        // after it at 6 (main code 4 bytes + data 2 bytes).
        r shouldHaveSize 6
        r[0] shouldBe "movi R3, 0"
        r[1] shouldBe "movi R2, 6"
        r[2] shouldBe "my_str:"
        r[3] shouldBe ".db 65"
        r[4] shouldBe ".db 66"
        r[5] shouldBe "my_proc:"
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
        """.trimIndent())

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

    @Test fun `empty procedure compiles`() {
        val r = compileCode("""
            proc main() {
            }
        """.trimIndent())
        r shouldHaveSize 0
    }

    @Test fun `byte array with const`() {
        val r = compileCode("""
            const C1 = 1
            const C2 = 10
            
            byte[] { C1, C2 }
        """.trimIndent())

        r shouldHaveSize 2
        r[0] shouldBe ".db 1"
        r[1] shouldBe ".db 10"
    }

    @Test fun `r1_r0 = var ptr`() {
        val r = compileCode("""
            var a1: byte[10]
            var a2: byte[20]
            
            proc main() {
                r1.r0 = a1
                r1.r0 = a2
            }
        """.trimIndent())
        r shouldHaveSize 4
        r[0] shouldBe "movi R1, 0"
        r[1] shouldBe "xor R0, R0"
        r[2] shouldBe "movi R1, 0"
        r[3] shouldBe "movi R0, 0xA"
    }

    @Test fun `r1, r0 = var ptr`() {
        val r = compileCode("""
            var a1: byte[10]
            var a2: byte[20]
            
            proc main() {
                r1 = high(a1)
                r0 = low(a1)
                r1 = high(a2)
                r0 = low(a2)
            }
        """.trimIndent())
        r shouldHaveSize 4
        r[0] shouldBe "movi R1, 0"
        r[1] shouldBe "xor R0, R0"
        r[2] shouldBe "movi R1, 0"
        r[3] shouldBe "movi R0, 0xA"
    }


    @Test fun `r7_r6 move r3_r2 + ptr`() {
        val r = compileCodeCheck("""
            var a1: byte[300]
            var a2: byte[10]
            
            proc main() {
                r7.r6 <- r3.r2 + a2            
            }
        """.trimIndent())

        r shouldHaveSize 6
        r[0] shouldBe "mov R0, R2"
        r[1] shouldBe "addi R0, 44"
        r[2] shouldBe "mov R6, R0"
        r[3] shouldBe "mov R0, R3"
        r[4] shouldBe "adci R0, 1"
        r[5] shouldBe "mov R7, R0"
    }

    @Test fun `RZ move RX + ptr`() {
        val r = compileCodeCheck("""
            var a1: byte[300]
            var a2: byte[10]
            
            proc main() {
                RZ <- RX + a2            
            }
        """.trimIndent())
        r shouldHaveSize 6
        r[0] shouldBe "mov R0, R2"
        r[1] shouldBe "addi R0, 44"
        r[2] shouldBe "mov R6, R0"
        r[3] shouldBe "mov R0, R3"
        r[4] shouldBe "adci R0, 1"
        r[5] shouldBe "mov R7, R0"
    }

    @Test fun `RZ move ptr + RX`() {
        val r = compileCodeCheck("""
            var a1: byte[300]
            var a2: byte[10]
            
            proc main() {
                RZ <- a2 + RX            
            }
        """.trimIndent())
        r shouldHaveSize 6
        r[0] shouldBe "mov R0, R2"
        r[1] shouldBe "addi R0, 44"
        r[2] shouldBe "mov R6, R0"
        r[3] shouldBe "mov R0, R3"
        r[4] shouldBe "adci R0, 1"
        r[5] shouldBe "mov R7, R0"
    }

}