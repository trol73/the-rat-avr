package ru.trolsoft.therat.arch.z80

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
import ru.trolsoft.therat.arch.z80.Z80Cmd.*
import ru.trolsoft.therat.arch.z80.ArgReg.*
import ru.trolsoft.therat.arch.z80.ArgRegPair.*
import ru.trolsoft.therat.arch.z80.ArgCond.*
import ru.trolsoft.therat.arch.z80.ArgReg.C
import ru.trolsoft.therat.arch.z80.ArgRegPair.HL

class AssemblerTest {

    @Test fun `simple commands`() {
        compile(NOP) shouldBe 0x00
        compile(HALT) shouldBe 0x76
        compile(RET) shouldBe 0xC9
        compile(CCF) shouldBe 0x3F
        compile(SCF) shouldBe 0x37
        compile(DAA) shouldBe 0x27
        compile(CPL) shouldBe 0x2F
        compile(DI) shouldBe 0xF3
        compile(EI) shouldBe 0xFB
        compile(EXX) shouldBe 0xD9
        compile(RLCA) shouldBe 0x07
        compile(RRCA) shouldBe 0x0F
        compile(RLA) shouldBe 0x17
        compile(RRA) shouldBe 0x1F
    }

    @Test fun `ed commands`() {
        compile(NEG) shouldBe 0xED44
        compile(RLD) shouldBe 0xED6F
        compile(RRD) shouldBe 0xED67
        compile(RETI) shouldBe 0xED4D
        compile(RETN) shouldBe 0xED45
        compile(IM, 0.toArg()) shouldBe 0xED46
        compile(IM, 1.toArg()) shouldBe 0xED56
        compile(IM, 2.toArg()) shouldBe 0xED5E
    }

    @Test fun `block commands`() {
        compile(LDI) shouldBe 0xEDA0
        compile(LDIR) shouldBe 0xEDB0
        compile(LDD) shouldBe 0xEDA8
        compile(LDDR) shouldBe 0xEDB8
        compile(CPI) shouldBe 0xEDA1
        compile(CPIR) shouldBe 0xEDB1
        compile(CPD) shouldBe 0xEDA9
        compile(CPDR) shouldBe 0xEDB9
        compile(INI) shouldBe 0xEDA2
        compile(INIR) shouldBe 0xEDB2
        compile(IND) shouldBe 0xEDAA
        compile(INDR) shouldBe 0xEDBA
        compile(OUTI) shouldBe 0xEDA3
        compile(OTIR) shouldBe 0xEDB3
        compile(OUTD) shouldBe 0xEDAB
        compile(OTDR) shouldBe 0xEDBB
    }

    @Test fun `rst addresses`() {
        compile(RST, 0.toArg()) shouldBe 0xC7
        compile(RST, 8.toArg()) shouldBe 0xCF
        compile(RST, 16.toArg()) shouldBe 0xD7
        compile(RST, 24.toArg()) shouldBe 0xDF
        compile(RST, 32.toArg()) shouldBe 0xE7
        compile(RST, 40.toArg()) shouldBe 0xEF
        compile(RST, 48.toArg()) shouldBe 0xF7
        compile(RST, 56.toArg()) shouldBe 0xFF
    }

    @Test fun `alu with register`() {
        compile(ADD, A, A) shouldBe 0x87
        compile(ADD, A, B) shouldBe 0x80
        compile(ADD, A, C) shouldBe 0x81
        compile(ADD, A, D) shouldBe 0x82
        compile(ADD, A, E) shouldBe 0x83
        compile(ADD, A, H) shouldBe 0x84
        compile(ADD, A, L) shouldBe 0x85
        compile(ADD, A, ArgReg.HL) shouldBe 0x86

        compile(ADC, A, A) shouldBe 0x8F
        compile(ADC, A, B) shouldBe 0x88
        compile(ADC, A, C) shouldBe 0x89
        compile(ADC, A, D) shouldBe 0x8A
        compile(ADC, A, E) shouldBe 0x8B
        compile(ADC, A, H) shouldBe 0x8C
        compile(ADC, A, L) shouldBe 0x8D
        compile(ADC, A, ArgReg.HL) shouldBe 0x8E

        compile(SUB, A) shouldBe 0x97
        compile(SUB, B) shouldBe 0x90
        compile(SUB, C) shouldBe 0x91
        compile(SUB, D) shouldBe 0x92
        compile(SUB, E) shouldBe 0x93
        compile(SUB, H) shouldBe 0x94
        compile(SUB, L) shouldBe 0x95
        compile(SUB, ArgReg.HL) shouldBe 0x96

        compile(SBC, A, A) shouldBe 0x9F
        compile(SBC, A, B) shouldBe 0x98
        compile(SBC, A, ArgReg.HL) shouldBe 0x9E

        compile(AND, A) shouldBe 0xA7
        compile(AND, B) shouldBe 0xA0
        compile(AND, ArgReg.HL) shouldBe 0xA6

        compile(XOR, A) shouldBe 0xAF
        compile(XOR, B) shouldBe 0xA8
        compile(XOR, ArgReg.HL) shouldBe 0xAE

        compile(OR, A) shouldBe 0xB7
        compile(OR, B) shouldBe 0xB0
        compile(OR, ArgReg.HL) shouldBe 0xB6

        compile(CP, A) shouldBe 0xBF
        compile(CP, B) shouldBe 0xB8
        compile(CP, ArgReg.HL) shouldBe 0xBE
    }

    @Test fun `alu with index halves`() {
        // naken_asm encodes the low half as base + 5, not base + 0x0c
        compile(ADD, A, IXH) shouldBe 0xDD84
        compile(ADD, A, IXL) shouldBe 0xDD85
        compile(ADD, A, IYH) shouldBe 0xFD84
        compile(ADD, A, IYL) shouldBe 0xFD85

        compile(ADC, A, IXH) shouldBe 0xDD8C
        compile(ADC, A, IXL) shouldBe 0xDD8D

        compile(SUB, IXH) shouldBe 0xDD94
        compile(SUB, IXL) shouldBe 0xDD95
        compile(SUB, IYL) shouldBe 0xFD95

        compile(SBC, A, IXH) shouldBe 0xDD9C
        compile(SBC, A, IXL) shouldBe 0xDD9D

        compile(AND, IXH) shouldBe 0xDDA4
        compile(AND, IXL) shouldBe 0xDDA5
        compile(AND, IYH) shouldBe 0xFDA4

        compile(XOR, IXH) shouldBe 0xDDAC

        compile(OR, IXH) shouldBe 0xDDB4

        compile(CP, IXH) shouldBe 0xDDBC
        compile(CP, IYL) shouldBe 0xFDBD
    }

    @Test fun `alu with immediate and indexed memory`() {
        compile(ADD, A, 100.toArg()) shouldBe 0xC664
        compile(ADC, A, 100.toArg()) shouldBe 0xCE64
        compile(SUB, 100.toArg()) shouldBe 0xD664
        compile(SBC, A, 100.toArg()) shouldBe 0xDE64
        compile(AND, 100.toArg()) shouldBe 0xE664
        compile(XOR, 100.toArg()) shouldBe 0xEE64
        compile(OR, 100.toArg()) shouldBe 0xF664
        compile(CP, 100.toArg()) shouldBe 0xFE64

        compile(ADD, A, ArgOffIX(10)) shouldBe 0xDD860A
        compile(ADD, A, ArgOffIY(10)) shouldBe 0xFD860A
        compile(SUB, ArgOffIX(10)) shouldBe 0xDD960A
        compile(AND, ArgOffIY(10)) shouldBe 0xFDA60A
        compile(CP, ArgOffIX(10)) shouldBe 0xDDBE0A
    }

    @Test fun `16 bit alu`() {
        compile(ADD, HL, BC) shouldBe 0x09
        compile(ADD, HL, DE) shouldBe 0x19
        compile(ADD, HL, ArgRegPair.HL) shouldBe 0x29
        compile(ADD, HL, SP) shouldBe 0x39

        compile(ADD, IX, BC) shouldBe 0xDD09
        compile(ADD, IX, DE) shouldBe 0xDD19
        compile(ADD, IX, IX) shouldBe 0xDD29
        compile(ADD, IX, SP) shouldBe 0xDD39
        compile(ADD, IY, BC) shouldBe 0xFD09
        compile(ADD, IY, IY) shouldBe 0xFD29
        compile(ADD, IY, SP) shouldBe 0xFD39

        compile(ADC, HL, BC) shouldBe 0xED4A
        compile(ADC, HL, SP) shouldBe 0xED7A
        compile(SBC, HL, BC) shouldBe 0xED42
        compile(SBC, HL, SP) shouldBe 0xED72
    }
    @Test fun `inc and dec`() {
        compile(INC, B) shouldBe 0x04
        compile(INC, C) shouldBe 0x0C
        compile(INC, D) shouldBe 0x14
        compile(INC, E) shouldBe 0x1C
        compile(INC, H) shouldBe 0x24
        compile(INC, L) shouldBe 0x2C
        compile(INC, ArgReg.HL) shouldBe 0x34
        compile(INC, A) shouldBe 0x3C

        compile(DEC, B) shouldBe 0x05
        compile(DEC, C) shouldBe 0x0D
        compile(DEC, L) shouldBe 0x2D
        compile(DEC, ArgReg.HL) shouldBe 0x35
        compile(DEC, A) shouldBe 0x3D

        compile(INC, IXH) shouldBe 0xDD24
        compile(INC, IXL) shouldBe 0xDD2C
        compile(INC, IYH) shouldBe 0xFD24
        compile(INC, IYL) shouldBe 0xFD2C
        compile(DEC, IXH) shouldBe 0xDD25
        compile(DEC, IXL) shouldBe 0xDD2D

        compile(INC, ArgOffIX(10)) shouldBe 0xDD340A
        compile(DEC, ArgOffIX(10)) shouldBe 0xDD350A
        compile(INC, ArgOffIY(10)) shouldBe 0xFD340A

        compile(INC, IX) shouldBe 0xDD23
        compile(INC, IY) shouldBe 0xFD23
        compile(DEC, IX) shouldBe 0xDD2B
        compile(DEC, IY) shouldBe 0xFD2B

        compile(INC, BC) shouldBe 0x03
        compile(INC, DE) shouldBe 0x13
        compile(INC, HL) shouldBe 0x23
        compile(INC, SP) shouldBe 0x33
        compile(DEC, BC) shouldBe 0x0B
        compile(DEC, DE) shouldBe 0x1B
        compile(DEC, HL) shouldBe 0x2B
        compile(DEC, SP) shouldBe 0x3B
    }

    @Test fun `cb rotate and shift`() {
        compile(RLC, B) shouldBe 0xCB00
        compile(RLC, C) shouldBe 0xCB01
        compile(RLC, ArgReg.HL) shouldBe 0xCB06
        compile(RLC, A) shouldBe 0xCB07

        compile(RRC, B) shouldBe 0xCB08
        compile(RR, A) shouldBe 0xCB1F
        compile(RL, A) shouldBe 0xCB17
        compile(RR, B) shouldBe 0xCB18
        compile(SLA, A) shouldBe 0xCB27
        compile(SRA, A) shouldBe 0xCB2F
        compile(SLL, B) shouldBe 0xCB30
        compile(SRL, A) shouldBe 0xCB3F

        compile(RLC, ArgOffIX(10)) shouldBe 0xDDCB0A06.toInt()
        compile(RL, ArgOffIX(10)) shouldBe 0xDDCB0A16.toInt()
        compile(RLC, ArgOffIY(10)) shouldBe 0xFDCB0A06.toInt()
        compile(SRL, ArgOffIX(10)) shouldBe 0xDDCB0A3E.toInt()
    }

    @Test fun `cb bit operations`() {
        compile(BIT, 3.toArg(), A) shouldBe 0xCB5F
        compile(BIT, 3.toArg(), B) shouldBe 0xCB58
        compile(BIT, 3.toArg(), ArgReg.HL) shouldBe 0xCB5E
        compile(BIT, 3.toArg(), ArgOffIX(10)) shouldBe 0xDDCB0A5E.toInt()
        compile(BIT, 3.toArg(), ArgOffIY(10)) shouldBe 0xFDCB0A5E.toInt()

        compile(RES, 5.toArg(), A) shouldBe 0xCBAF
        compile(RES, 5.toArg(), ArgReg.HL) shouldBe 0xCBAE
        compile(RES, 5.toArg(), ArgOffIX(6)) shouldBe 0xDDCB06AE.toInt()

        compile(SET, 5.toArg(), A) shouldBe 0xCBEF
        compile(SET, 5.toArg(), ArgReg.HL) shouldBe 0xCBEE
        compile(SET, 5.toArg(), ArgOffIY(6)) shouldBe 0xFDCB06EE.toInt()
    }

    @Test fun `ld register forms`() {
        compile(LD, A, B) shouldBe 0x78
        compile(LD, A, C) shouldBe 0x79
        compile(LD, A, D) shouldBe 0x7A
        compile(LD, A, E) shouldBe 0x7B
        compile(LD, A, H) shouldBe 0x7C
        compile(LD, A, L) shouldBe 0x7D
        compile(LD, A, ArgReg.HL) shouldBe 0x7E
        compile(LD, A, A) shouldBe 0x7F

        compile(LD, B, A) shouldBe 0x47
        compile(LD, B, B) shouldBe 0x40
        compile(LD, B, ArgReg.HL) shouldBe 0x46
        compile(LD, L, A) shouldBe 0x6F

        compile(LD, ArgReg.HL, A) shouldBe 0x77
        compile(LD, ArgReg.HL, B) shouldBe 0x70
        compile(LD, ArgReg.HL, C) shouldBe 0x71
        compile(LD, ArgReg.HL, L) shouldBe 0x75
    }

    @Test fun `ld immediate forms`() {
        compile(LD, A, 50.toArg()) shouldBe 0x3E32
        compile(LD, B, 50.toArg()) shouldBe 0x0632
        compile(LD, C, 50.toArg()) shouldBe 0x0E32
        compile(LD, D, 50.toArg()) shouldBe 0x1632
        compile(LD, E, 50.toArg()) shouldBe 0x1E32
        compile(LD, H, 50.toArg()) shouldBe 0x2632
        compile(LD, L, 50.toArg()) shouldBe 0x2E32
        compile(LD, ArgReg.HL, 50.toArg()) shouldBe 0x3632
    }

    @Test fun `ld index half forms`() {
        compile(LD, B, IXH) shouldBe 0xDD44
        compile(LD, B, IXL) shouldBe 0xDD45
        compile(LD, C, IXH) shouldBe 0xDD4C
        compile(LD, A, IXH) shouldBe 0xDD7C
        compile(LD, A, IXL) shouldBe 0xDD7D
        compile(LD, B, IYH) shouldBe 0xFD44
        compile(LD, B, IYL) shouldBe 0xFD45
    }

    @Test fun `ld special registers`() {
        compile(LD, A, ArgIR.I) shouldBe 0xED57
        compile(LD, A, ArgIR.R) shouldBe 0xED5F
        compile(LD, ArgIR.I, A) shouldBe 0xED47
        compile(LD, ArgIR.R, A) shouldBe 0xED4F
    }
    @Test fun `ld memory forms`() {
        compile(LD, A, BC) shouldBe 0x0A
        compile(LD, A, DE) shouldBe 0x1A
        compile(LD, BC, A) shouldBe 0x02
        compile(LD, DE, A) shouldBe 0x12

        compile(LD, A, ArgIndirect(500)) shouldBe 0x3AF401
        compile(LD, ArgIndirect(5000), A) shouldBe 0x328813

        compile(LD, A, ArgOffIX(50)) shouldBe 0xDD7E32
        compile(LD, B, ArgOffIX(50)) shouldBe 0xDD4632
        compile(LD, A, ArgOffIY(50)) shouldBe 0xFD7E32
        compile(LD, ArgOffIX(5), A) shouldBe 0xDD7705
        compile(LD, ArgOffIX(5), B) shouldBe 0xDD7005
        compile(LD, ArgOffIY(5), A) shouldBe 0xFD7705
        compile(LD, ArgOffIX(5), 50.toArg()) shouldBe 0xDD360532.toInt()
        compile(LD, ArgReg.HL, ArgOffIX(5)) shouldBe 0xDD7605
    }

    @Test fun `ld pair forms`() {
        compile(LD, BC, 1000.toArg()) shouldBe 0x01E803
        compile(LD, DE, 1000.toArg()) shouldBe 0x11E803
        compile(LD, HL, 1000.toArg()) shouldBe 0x21E803
        compile(LD, SP, 1000.toArg()) shouldBe 0x31E803
        compile(LD, IX, 1000.toArg()) shouldBe 0xDD21E803.toInt()
        compile(LD, IY, 1000.toArg()) shouldBe 0xFD21E803.toInt()

        compile(LD, SP, ArgRegPair.HL) shouldBe 0xF9
        compile(LD, SP, IX) shouldBe 0xDDF9
        compile(LD, SP, IY) shouldBe 0xFDF9

        compile(LD, ArgIndirect(5000), BC) shouldBe 0xED438813.toInt()
        compile(LD, ArgIndirect(5000), DE) shouldBe 0xED538813.toInt()
        compile(LD, ArgIndirect(5000), HL) shouldBe 0x228813
        compile(LD, ArgIndirect(5000), SP) shouldBe 0xED738813.toInt()
        compile(LD, ArgIndirect(5000), IX) shouldBe 0xDD228813.toInt()
        compile(LD, ArgIndirect(5000), IY) shouldBe 0xFD228813.toInt()

        // 1000 = 0x03e8, little-endian: e8 03
        compile(LD, BC, ArgIndirect(1000)) shouldBe 0xED4BE803.toInt()
        compile(LD, DE, ArgIndirect(1000)) shouldBe 0xED5BE803.toInt()
        compile(LD, HL, ArgIndirect(1000)) shouldBe 0x2AE803
        compile(LD, SP, ArgIndirect(1000)) shouldBe 0xED7BE803.toInt()
        compile(LD, IX, ArgIndirect(1000)) shouldBe 0xDD2AE803.toInt()
        compile(LD, IY, ArgIndirect(1000)) shouldBe 0xFD2AE803.toInt()
    }

    @Test fun `jumps`() {
        compile(JP, 1000.toArg()) shouldBe 0xC3E803
        compile(JP, NZ, 1000.toArg()) shouldBe 0xC2E803
        compile(JP, Z, 1000.toArg()) shouldBe 0xCAE803
        compile(JP, NC, 1000.toArg()) shouldBe 0xD2E803
        compile(JP, ArgCond.C, 1000.toArg()) shouldBe 0xDAE803
        compile(JP, PO, 1000.toArg()) shouldBe 0xE2E803
        compile(JP, PE, 1000.toArg()) shouldBe 0xEAE803
        compile(JP, P, 1000.toArg()) shouldBe 0xF2E803
        compile(JP, M, 1000.toArg()) shouldBe 0xFAE803

        compile(JP, HL) shouldBe 0xE9
        compile(JP, IX) shouldBe 0xDDE9
        compile(JP, IY) shouldBe 0xFDE9
    }

    @Test fun `calls and returns`() {
        compile(CALL, 1000.toArg()) shouldBe 0xCDE803
        compile(CALL, NZ, 1000.toArg()) shouldBe 0xC4E803
        compile(CALL, Z, 1000.toArg()) shouldBe 0xCCE803
        compile(CALL, NC, 1000.toArg()) shouldBe 0xD4E803
        compile(CALL, ArgCond.C, 1000.toArg()) shouldBe 0xDCE803
        compile(CALL, PO, 1000.toArg()) shouldBe 0xE4E803
        compile(CALL, PE, 1000.toArg()) shouldBe 0xECE803
        compile(CALL, P, 1000.toArg()) shouldBe 0xF4E803
        compile(CALL, M, 1000.toArg()) shouldBe 0xFCE803

        compile(RET) shouldBe 0xC9
        compile(RET, NZ) shouldBe 0xC0
        compile(RET, Z) shouldBe 0xC8
        compile(RET, NC) shouldBe 0xD0
        compile(RET, ArgCond.C) shouldBe 0xD8
        compile(RET, PO) shouldBe 0xE0
        compile(RET, PE) shouldBe 0xE8
        compile(RET, P) shouldBe 0xF0
        compile(RET, M) shouldBe 0xF8

        compile(RETI) shouldBe 0xED4D
        compile(RETN) shouldBe 0xED45
    }

    @Test fun `relative jumps`() {
        compile(DJNZ, (-2).toArg()) shouldBe 0x10FE
        compile(JR, (-2).toArg()) shouldBe 0x18FE
        compile(JR, NZ, (-2).toArg()) shouldBe 0x20FE
        compile(JR, Z, (-2).toArg()) shouldBe 0x28FE
        compile(JR, NC, (-2).toArg()) shouldBe 0x30FE
        compile(JR, ArgCond.C, (-2).toArg()) shouldBe 0x38FE
    }

    @Test fun `push and pop`() {
        compile(PUSH, BC) shouldBe 0xC5
        compile(PUSH, DE) shouldBe 0xD5
        compile(PUSH, HL) shouldBe 0xE5
        compile(PUSH, AF) shouldBe 0xF5
        compile(PUSH, IX) shouldBe 0xDDE5
        compile(PUSH, IY) shouldBe 0xFDE5

        compile(POP, BC) shouldBe 0xC1
        compile(POP, DE) shouldBe 0xD1
        compile(POP, HL) shouldBe 0xE1
        compile(POP, AF) shouldBe 0xF1
        compile(POP, IX) shouldBe 0xDDE1
        compile(POP, IY) shouldBe 0xFDE1
    }

    @Test fun `in and out`() {
        compile(IN, A, ArgPortC) shouldBe 0xED78
        compile(IN, B, ArgPortC) shouldBe 0xED40
        compile(IN, C, ArgPortC) shouldBe 0xED48
        compile(IN, L, ArgPortC) shouldBe 0xED68
        compile(IN, A, 55.toArg()) shouldBe 0xDB37

        compile(OUT, ArgPortC, A) shouldBe 0xED79
        compile(OUT, ArgPortC, B) shouldBe 0xED41
        compile(OUT, ArgPortC, L) shouldBe 0xED69
        compile(OUT, ArgPortC, 0.toArg()) shouldBe 0xED71
        compile(OUT, 55.toArg(), A) shouldBe 0xD337
    }

    @Test fun `ex commands`() {
        compile(EX, DE, HL) shouldBe 0xEB
        compile(EX, AF, ArgAfPrime) shouldBe 0x08
        compile(EX, HL) shouldBe 0xE3
        compile(EX, IX) shouldBe 0xDDE3
        compile(EX, IY) shouldBe 0xFDE3
    }
    @Test fun `resolved label argument`() {
        val resolver = { _: Int, labelOffset: Int -> labelOffset }
        val label = ArgLabel("loop", "loop", SourceLocation("test", 1, 1), resolver, resolved = 0x3456)
        compile(JP, label) shouldBe 0xC35634

        val relResolver = { currentOffset: Int, labelOffset: Int -> (labelOffset - currentOffset) - 2 }
        val relLabel = ArgLabel("loop", "loop", SourceLocation("test", 2, 1), relResolver, resolved = -3)
        compile(JR, relLabel) shouldBe 0x18FD
    }

    @Test fun `unresolved label argument`() {
        val resolver = { _: Int, labelOffset: Int -> labelOffset }
        val label = ArgLabel("loop", "loop", SourceLocation("test", 1, 1), resolver)
        shouldThrow<AsmCompileException> {
            compile(JP, label)
        }.message shouldBe "Label unresolved: loop"
    }

    @Test fun `ld hl hl is rejected`() {
        // It would encode as 0x76 (HALT); naken_asm assembles it as halt, we reject it
        shouldThrow<AsmCompileException> {
            compile(LD, ArgReg.HL, ArgReg.HL)
        }.message shouldBe "Invalid operands: ld (hl), (hl)"
    }

    @Test fun `wrong pair commands`() {
        shouldThrow<AsmCompileException> {
            compile(PUSH, SP)
        }.message shouldBe "Unexpected pair: SP"

        shouldThrow<AsmCompileException> {
            compile(POP, SP)
        }.message shouldBe "Unexpected pair: SP"

        shouldThrow<AsmCompileException> {
            compile(LD, AF, 100.toArg())
        }.message shouldBe "Unexpected pair: AF"
    }

    @Test fun `wrong alu operands`() {
        shouldThrow<AsmCompileException> {
            compile(ADD, B, A)
        }.message shouldBe "Register expected: A"

        shouldThrow<AsmCompileException> {
            compile(ADC, IX, BC)
        }.message shouldBe "Wrong operands: IX, BC"

        shouldThrow<AsmCompileException> {
            compile(ADD, IX, IY)
        }.message shouldBe "Wrong operand: IY"

        shouldThrow<AsmCompileException> {
            compile(ADD)
        }.message shouldBe "Argument expected"

        shouldThrow<AsmCompileException> {
            compile(SUB, A, B)
        }.message shouldBe "Garbage after instruction: B"
    }

    @Test fun `wrong condition and restart operands`() {
        shouldThrow<AsmCompileException> {
            compile(JR, PO, 0.toArg())
        }.message shouldBe "Condition expected: NZ, Z, NC or C"

        shouldThrow<AsmCompileException> {
            compile(RST, 1.toArg())
        }.message shouldBe "Illegal restart address: 1"

        shouldThrow<AsmCompileException> {
            compile(IM, 3.toArg())
        }.message shouldBe "Operand out of range (0 <= s <= 2): 3"
    }

    @Test fun `wrong ld operands`() {
        shouldThrow<AsmCompileException> {
            compile(LD, IXH, A)
        }.message shouldBe "Wrong operand: IXH"

        shouldThrow<AsmCompileException> {
            compile(LD, ArgReg.HL, IXH)
        }.message shouldBe "Wrong operand: HL"

        shouldThrow<AsmCompileException> {
            compile(LD, A, ArgIndirect(0x10000))
        }.message shouldBe "Operand out of range (0 <= s <= 65535): 65536"
    }

    @Test fun `wrong in and out operands`() {
        shouldThrow<AsmCompileException> {
            compile(IN, ArgReg.HL, ArgPortC)
        }.message shouldBe "Wrong operand: HL"

        shouldThrow<AsmCompileException> {
            compile(OUT, ArgPortC, 5.toArg())
        }.message shouldBe "Wrong operand: 5"

        shouldThrow<AsmCompileException> {
            compile(EX, BC, DE)
        }.message shouldBe "Wrong operands: BC, DE"
    }

    @Test fun `operand out of range`() {
        shouldThrow<AsmCompileException> {
            compile(BIT, 8.toArg(), A)
        }.message shouldBe "Operand out of range (0 <= s <= 7): 8"

        shouldThrow<AsmCompileException> {
            compile(INC, ArgOffIX(200))
        }.message shouldBe "Operand out of range (-128 <= s <= 127): 200"

        shouldThrow<AsmCompileException> {
            compile(JR, 128.toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): 128"
    }

    @Test fun `garbage after instruction`() {
        shouldThrow<AsmCompileException> {
            compile(NOP, B)
        }.message shouldBe "Garbage after instruction: B"
    }

    @Test fun predicates() {
        isZ80Instruction("ld") shouldBe true
        isZ80Instruction("OUTI") shouldBe true
        isZ80Instruction("djnz") shouldBe true
        isZ80Instruction("jmp") shouldBe false

        isZ80Register("ixh") shouldBe true
        isZ80Register("IYL") shouldBe true
        isZ80Register("af") shouldBe false

        isZ80Pair("af") shouldBe true
        isZ80Pair("xy") shouldBe false

        isZ80Condition("nz") shouldBe true
        isZ80Condition("x") shouldBe false
    }

    @Test fun `str and getByName`() {
        NOP.str() shouldBe "nop"
        HALT.str() shouldBe "halt"
        ADD.str(A, B) shouldBe "add\tA, B"
        SUB.str(B) shouldBe "sub\tB"
        LD.str(B, ArgReg.HL) shouldBe "ld\tB, HL"
        LD.str(A, ArgIndirect(4660)) shouldBe "ld\tA, (4660)"
        LD.str(A, ArgOffIX(5)) shouldBe "ld\tA, (ix+5)"
        OUT.str(ArgPortC, A) shouldBe "out\t(c), A"
        EX.str(AF, ArgAfPrime) shouldBe "ex\tAF, af'"
        JR.str(NZ, (-2).toArg()) shouldBe "jr\tNZ, -2"
        BIT.str(3.toArg(), A) shouldBe "bit\t3, A"

        Z80Cmd.getByName("ld") shouldBe LD
        Z80Cmd.getByName("DJNZ") shouldBe DJNZ
        Z80Cmd.getByName("otdr") shouldBe OTDR
        Z80Cmd.getByName("nonexistent") shouldBe null
    }

    private fun compile(cmd: Z80Cmd, vararg args: AsmArg): Int {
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
        sz shouldBeLessThanOrEqual 4
        return when (sz) {
            4 -> (page[0] shl 24) + (page[1] shl 16) + (page[2] shl 8) + page[3]
            3 -> (page[0] shl 16) + (page[1] shl 8) + page[2]
            2 -> (page[0] shl 8) + page[1]
            1 -> page[0]
            else -> internalError()
        }
    }

    private fun Int.toArg(): ArgNumber = ArgNumber(this)
}