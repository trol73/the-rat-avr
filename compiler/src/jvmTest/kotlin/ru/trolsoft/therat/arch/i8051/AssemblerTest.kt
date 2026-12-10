package ru.trolsoft.therat.arch.i8051

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import ru.trolsoft.compiler.compiler.internalError
import ru.trolsoft.compiler.generator.BinaryOutput
import ru.trolsoft.compiler.generator.Endian
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.therat.arch.ArgLabel
import ru.trolsoft.therat.arch.ArgNumber
import ru.trolsoft.therat.arch.AsmArg
import ru.trolsoft.therat.arch.AsmCompileException
import ru.trolsoft.therat.arch.i8051.I8051Cmd.*
import ru.trolsoft.therat.arch.i8051.ArgReg.*
import ru.trolsoft.therat.arch.i8051.ArgSpecial.*

class AssemblerTest {

    @Test fun `simple commands`() {
        compile(NOP) shouldBe 0x00
        compile(RET) shouldBe 0x22
        compile(RETI) shouldBe 0x32
        compile(RR, A) shouldBe 0x03
        compile(RRC, A) shouldBe 0x13
        compile(RL, A) shouldBe 0x23
        compile(RLC, A) shouldBe 0x33
        compile(DA, A) shouldBe 0xD4
        compile(SWAP, A) shouldBe 0xC4
        compile(DIV, AB) shouldBe 0x84
        compile(MUL, AB) shouldBe 0xA4
        compile(JMP, AT_A_PLUS_DPTR) shouldBe 0x73
        compile(MOVC, A, AT_A_PLUS_PC) shouldBe 0x83
        compile(MOVC, A, AT_A_PLUS_DPTR) shouldBe 0x93
        compile(CLR, A) shouldBe 0xE4
        compile(CPL, A) shouldBe 0xF4
        compile(CLR, C) shouldBe 0xC3
        compile(CPL, C) shouldBe 0xB3
        compile(SETB, C) shouldBe 0xD3
        compile(XCHD, A, AT_R0) shouldBe 0xD6
        compile(XCHD, A, AT_R1) shouldBe 0xD7
        compile(MOVX, A, AT_DPTR) shouldBe 0xE0
        compile(MOVX, A, AT_R0) shouldBe 0xE2
        compile(MOVX, A, AT_R1) shouldBe 0xE3
        compile(MOVX, AT_DPTR, A) shouldBe 0xF0
        compile(MOVX, AT_R0, A) shouldBe 0xF2
        compile(MOVX, AT_R1, A) shouldBe 0xF3
    }

    @Test fun `inc and dec commands`() {
        compile(INC, A) shouldBe 0x04
        compile(INC, 0x30.toArg()) shouldBe 0x0530
        compile(INC, AT_R0) shouldBe 0x06
        compile(INC, AT_R1) shouldBe 0x07
        compile(INC, R0) shouldBe 0x08
        compile(INC, R5) shouldBe 0x0D
        compile(INC, R7) shouldBe 0x0F

        compile(DEC, A) shouldBe 0x14
        compile(DEC, 0x30.toArg()) shouldBe 0x1530
        compile(DEC, AT_R0) shouldBe 0x16
        compile(DEC, AT_R1) shouldBe 0x17
        compile(DEC, R0) shouldBe 0x18
        compile(DEC, R7) shouldBe 0x1F
    }

    @Test fun `add addc subb commands`() {
        compile(ADD, A, 0x12.toImm()) shouldBe 0x2412
        compile(ADD, A, 0x30.toArg()) shouldBe 0x2530
        compile(ADD, A, AT_R0) shouldBe 0x26
        compile(ADD, A, AT_R1) shouldBe 0x27
        compile(ADD, A, R0) shouldBe 0x28
        compile(ADD, A, R5) shouldBe 0x2D
        compile(ADD, A, R7) shouldBe 0x2F

        compile(ADDC, A, 0x12.toImm()) shouldBe 0x3412
        compile(ADDC, A, 0x30.toArg()) shouldBe 0x3530
        compile(ADDC, A, AT_R0) shouldBe 0x36
        compile(ADDC, A, AT_R1) shouldBe 0x37
        compile(ADDC, A, R0) shouldBe 0x38
        compile(ADDC, A, R7) shouldBe 0x3F

        compile(SUBB, A, 0x12.toImm()) shouldBe 0x9412
        compile(SUBB, A, 0x30.toArg()) shouldBe 0x9530
        compile(SUBB, A, AT_R0) shouldBe 0x96
        compile(SUBB, A, AT_R1) shouldBe 0x97
        compile(SUBB, A, R0) shouldBe 0x98
        compile(SUBB, A, R7) shouldBe 0x9F
    }

    @Test fun `orl anl xrl commands`() {
        compile(ORL, 0x30.toArg(), A) shouldBe 0x4230
        compile(ORL, 0x30.toArg(), 0x12.toImm()) shouldBe 0x4312
        compile(ORL, A, 0x12.toImm()) shouldBe 0x4412
        compile(ORL, A, 0x30.toArg()) shouldBe 0x4530
        compile(ORL, A, AT_R0) shouldBe 0x46
        compile(ORL, A, AT_R1) shouldBe 0x47
        compile(ORL, A, R0) shouldBe 0x48
        compile(ORL, A, R7) shouldBe 0x4F
        compile(ORL, C, 0xD0.toArg()) shouldBe 0x72D0
        compile(ORL, C, ArgSlashBit(0xD0)) shouldBe 0xA0D0

        compile(ANL, 0x30.toArg(), A) shouldBe 0x5230
        compile(ANL, 0x30.toArg(), 0x12.toImm()) shouldBe 0x5312
        compile(ANL, A, 0x12.toImm()) shouldBe 0x5412
        compile(ANL, A, 0x30.toArg()) shouldBe 0x5530
        compile(ANL, A, AT_R0) shouldBe 0x56
        compile(ANL, A, AT_R1) shouldBe 0x57
        compile(ANL, A, R0) shouldBe 0x58
        compile(ANL, A, R7) shouldBe 0x5F
        compile(ANL, C, 0xD0.toArg()) shouldBe 0x82D0
        compile(ANL, C, ArgSlashBit(0xD0)) shouldBe 0xB0D0

        compile(XRL, 0x30.toArg(), A) shouldBe 0x6230
        compile(XRL, 0x30.toArg(), 0x12.toImm()) shouldBe 0x6312
        compile(XRL, A, 0x12.toImm()) shouldBe 0x6412
        compile(XRL, A, 0x30.toArg()) shouldBe 0x6530
        compile(XRL, A, AT_R0) shouldBe 0x66
        compile(XRL, A, AT_R1) shouldBe 0x67
        compile(XRL, A, R0) shouldBe 0x68
        compile(XRL, A, R7) shouldBe 0x6F
    }

    @Test fun `mov commands`() {
        compile(MOV, A, 0x12.toImm()) shouldBe 0x7412
        compile(MOV, 0x30.toArg(), 0x12.toImm()) shouldBe 0x7512
        compile(MOV, AT_R0, 0x12.toImm()) shouldBe 0x7612
        compile(MOV, AT_R1, 0x12.toImm()) shouldBe 0x7712
        compile(MOV, R0, 0x12.toImm()) shouldBe 0x7812
        compile(MOV, R3, 0x12.toImm()) shouldBe 0x7B12
        compile(MOV, R7, 0x12.toImm()) shouldBe 0x7F12

        // MOV direct, direct emits the source byte before the destination byte
        compile(MOV, 0x30.toArg(), 0x40.toArg()) shouldBe 0x854030

        compile(MOV, 0x30.toArg(), AT_R0) shouldBe 0x8630
        compile(MOV, 0x30.toArg(), AT_R1) shouldBe 0x8730
        compile(MOV, 0x30.toArg(), R0) shouldBe 0x8830
        compile(MOV, 0x30.toArg(), R7) shouldBe 0x8F30
        compile(MOV, DPTR, 0x1234.toImm()) shouldBe 0x901234
        compile(MOV, 0xD0.toArg(), C) shouldBe 0x92D0
        compile(MOV, C, 0xD0.toArg()) shouldBe 0xA2D0
        compile(MOV, AT_R0, 0x30.toArg()) shouldBe 0xA630
        compile(MOV, AT_R1, 0x30.toArg()) shouldBe 0xA730
        compile(MOV, R0, 0x30.toArg()) shouldBe 0xA830
        compile(MOV, R7, 0x30.toArg()) shouldBe 0xAF30
        compile(MOV, A, 0x30.toArg()) shouldBe 0xE530
        compile(MOV, A, AT_R0) shouldBe 0xE6
        compile(MOV, A, AT_R1) shouldBe 0xE7
        compile(MOV, A, R0) shouldBe 0xE8
        compile(MOV, A, R7) shouldBe 0xEF
        compile(MOV, 0x30.toArg(), A) shouldBe 0xF530
        compile(MOV, AT_R0, A) shouldBe 0xF6
        compile(MOV, AT_R1, A) shouldBe 0xF7
        compile(MOV, R0, A) shouldBe 0xF8
        compile(MOV, R7, A) shouldBe 0xFF
    }

    @Test fun `jumps and calls`() {
        compile(LJMP, 0x1234.toArg()) shouldBe 0x021234
        compile(LCALL, 0x1234.toArg()) shouldBe 0x121234

        // AJMP/ACALL: bits 10..8 of the address go into bits 7..5 of the opcode
        compile(AJMP, 0x0000.toArg()) shouldBe 0x0100
        compile(AJMP, 0x0100.toArg()) shouldBe 0x2100
        compile(AJMP, 0x0203.toArg()) shouldBe 0x4103
        compile(ACALL, 0x0000.toArg()) shouldBe 0x1100
        compile(ACALL, 0x0203.toArg()) shouldBe 0x5103

        compile(SJMP, 0x02.toArg()) shouldBe 0x8002
        compile(SJMP, (-3).toArg()) shouldBe 0x80FD
        compile(JC, 0x05.toArg()) shouldBe 0x4005
        compile(JNC, 0x05.toArg()) shouldBe 0x5005
        compile(JZ, (-1).toArg()) shouldBe 0x60FF
        compile(JNZ, 0x7F.toArg()) shouldBe 0x707F

        compile(JB, 0xD0.toArg(), 0x05.toArg()) shouldBe 0x20D005
        compile(JNB, 0xD0.toArg(), 0x05.toArg()) shouldBe 0x30D005
        compile(JBC, 0xD0.toArg(), 0x05.toArg()) shouldBe 0x10D005
    }

    @Test fun `resolved label argument`() {
        val resolver = { _: Int, labelOffset: Int -> labelOffset }
        val label = ArgLabel("loop", "loop", SourceLocation("test", 1, 1), resolver, resolved = 0x1234)
        compile(LJMP, label) shouldBe 0x021234

        val relResolver = { currentOffset: Int, labelOffset: Int -> (labelOffset - currentOffset) - 2 }
        val relLabel = ArgLabel("loop", "loop", SourceLocation("test", 2, 1), relResolver, resolved = -3)
        compile(SJMP, relLabel) shouldBe 0x80FD
    }

    @Test fun `cjne and djnz commands`() {
        compile(CJNE, A, 0x12.toImm(), 0x05.toArg()) shouldBe 0xB41205
        compile(CJNE, A, 0x30.toArg(), 0x05.toArg()) shouldBe 0xB53005
        compile(CJNE, AT_R0, 0x12.toImm(), (-2).toArg()) shouldBe 0xB612FE
        compile(CJNE, AT_R1, 0x12.toImm(), 0x05.toArg()) shouldBe 0xB71205
        compile(CJNE, R0, 0x12.toImm(), 0x05.toArg()) shouldBe 0xB81205
        compile(CJNE, R7, 0x12.toImm(), 0x05.toArg()) shouldBe 0xBF1205

        compile(DJNZ, 0x30.toArg(), 0x05.toArg()) shouldBe 0xD53005
        compile(DJNZ, R0, (-2).toArg()) shouldBe 0xD8FE
        compile(DJNZ, R7, 0x05.toArg()) shouldBe 0xDF05
    }

    @Test fun `push pop and bit commands`() {
        compile(PUSH, 0x30.toArg()) shouldBe 0xC030
        compile(POP, 0x30.toArg()) shouldBe 0xD030
        compile(CPL, 0xD0.toArg()) shouldBe 0xB2D0
        compile(CLR, 0xD0.toArg()) shouldBe 0xC2D0
        compile(SETB, 0xD0.toArg()) shouldBe 0xD2D0
    }

    @Test fun `xch command`() {
        compile(XCH, A, 0x30.toArg()) shouldBe 0xC530
        compile(XCH, A, AT_R0) shouldBe 0xC6
        compile(XCH, A, AT_R1) shouldBe 0xC7
        compile(XCH, A, R0) shouldBe 0xC8
        compile(XCH, A, R7) shouldBe 0xCF
    }

    @Test fun `immediate out of range`() {
        shouldThrow<AsmCompileException> {
            compile(ADD, A, 256.toImm())
        }.message shouldBe "Operand out of range (-128 <= s <= 255): 256"

        shouldThrow<AsmCompileException> {
            compile(MOV, DPTR, 0x10000.toImm())
        }.message shouldBe "Operand out of range (-32768 <= s <= 65535): 65536"
    }

    @Test fun `relative offset out of range`() {
        shouldThrow<AsmCompileException> {
            compile(SJMP, 128.toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): 128"

        shouldThrow<AsmCompileException> {
            compile(SJMP, (-129).toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): -129"

        shouldThrow<AsmCompileException> {
            compile(DJNZ, R0, 128.toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): 128"
    }

    @Test fun `wrong arguments`() {
        shouldThrow<AsmCompileException> {
            compile(NOP, 0x01.toArg())
        }.message shouldBe "Garbage after instruction: 1"

        shouldThrow<AsmCompileException> {
            compile(PUSH)
        }.message shouldBe "Argument expected"

        shouldThrow<AsmCompileException> {
            compile(RR, C)
        }.message shouldBe "A expected: c"

        shouldThrow<AsmCompileException> {
            compile(DIV, A)
        }.message shouldBe "AB expected: a"

        shouldThrow<AsmCompileException> {
            compile(JMP, A)
        }.message shouldBe "@A+DPTR expected: a"

        shouldThrow<AsmCompileException> {
            compile(MOVC, A, AT_DPTR)
        }.message shouldBe "@A+PC or @A+DPTR expected: @dptr"

        shouldThrow<AsmCompileException> {
            compile(ORL, C, A)
        }.message shouldBe "Bit expected: a"

        shouldThrow<AsmCompileException> {
            compile(MOV, A, ArgSlashBit(0x10))
        }.message shouldBe "Wrong source operand: /16"

        shouldThrow<AsmCompileException> {
            compile(SETB, A)
        }.message shouldBe "Bit or C expected: a"
    }

    @Test fun `compute bit address`() {
        // SFRs: address >= 0x80 and (address and 7) == 0
        computeBitAddress(0x80, 0) shouldBe 0x80
        computeBitAddress(0xA0, 5) shouldBe 0xA5
        computeBitAddress(0xD0, 7) shouldBe 0xD7
        // lower RAM 0x20..0x2f
        computeBitAddress(0x20, 0) shouldBe 0x00
        computeBitAddress(0x20, 7) shouldBe 0x07
        computeBitAddress(0x2F, 7) shouldBe 0x7F

        shouldThrow<AsmCompileException> {
            computeBitAddress(0x81, 0)
        }.message shouldBe "Not bit addressable"

        shouldThrow<AsmCompileException> {
            computeBitAddress(0x30, 0)
        }.message shouldBe "Not bit addressable"

        shouldThrow<AsmCompileException> {
            computeBitAddress(0xD0, 8)
        }.message shouldBe "Operand out of range (0 <= s <= 7): 8"
    }

    @Test fun predicates() {
        is8051Instruction("mov") shouldBe true
        is8051Instruction("SJMP") shouldBe true
        is8051Instruction("halt") shouldBe false

        is8051Register("r0") shouldBe true
        is8051Register("R7") shouldBe true
        is8051Register("A") shouldBe false

        is8051SpecialRegister("a") shouldBe true
        is8051SpecialRegister("DPTR") shouldBe true
        is8051SpecialRegister("R0") shouldBe false
    }

    @Test fun `str and getByName`() {
        NOP.str() shouldBe "nop"
        ADD.str(A, 0x12.toImm()) shouldBe "add\ta, #18"
        MOV.str(0x30.toArg(), 0x40.toArg()) shouldBe "mov\t48, 64"
        CJNE.str(A, 0x12.toImm(), 0x05.toArg()) shouldBe "cjne\ta, #18, 5"

        I8051Cmd.getByName("mov") shouldBe MOV
        I8051Cmd.getByName("MUL") shouldBe MUL
        I8051Cmd.getByName("nonexistent") shouldBe null
    }

    private fun compile(cmd: I8051Cmd, vararg args: AsmArg): Int {
        val sz = cmd.size(*args)
        val out = BinaryOutput(Endian.LITTLE).apply {
            gotoAddress(0)
            reserve(sz)
            allocatePages()
            gotoAddress(0)
        }
        cmd.compile(out, *args)
        val page = out.pages[0]
        sz shouldBeGreaterThan 0
        sz shouldBeLessThanOrEqual 3
        return when (sz) {
            3 -> (page[0] shl 16) + (page[1] shl 8) + page[2]
            2 -> (page[0] shl 8) + page[1]
            1 -> page[0]
            else -> internalError()
        }
    }

    private fun Int.toArg(): ArgNumber = ArgNumber(this)
    private fun Int.toImm(): ArgImm = ArgImm(this)
}