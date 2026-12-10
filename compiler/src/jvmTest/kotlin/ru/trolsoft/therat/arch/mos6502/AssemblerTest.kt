package ru.trolsoft.therat.arch.mos6502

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
import ru.trolsoft.therat.arch.mos6502.MOS6502Cmd.*

class AssemblerTest {

    @Test fun branches() {
        compile(BPL, 0.toArg()) shouldBe 0x1000
        compile(BMI, 0.toArg()) shouldBe 0x3000
        compile(BVC, 0.toArg()) shouldBe 0x5000
        compile(BVS, 0.toArg()) shouldBe 0x7000
        compile(BCC, 0.toArg()) shouldBe 0x9000
        compile(BCS, 0.toArg()) shouldBe 0xB000
        compile(BNE, 0.toArg()) shouldBe 0xD000
        compile(BEQ, 0.toArg()) shouldBe 0xF000
    }

    @Test fun `alu instructions`() {
        compile(ADC, 0x44.toImm()) shouldBe 0x6944
        compile(ADC, 0x44.toArg()) shouldBe 0x6544
        compile(ADC, ArgIndexedX(0x44)) shouldBe 0x7544
        compile(ADC, 0x4400.toArg()) shouldBe 0x6D0044
        compile(ADC, ArgIndexedX(0x4400)) shouldBe 0x7D0044
        compile(ADC, ArgIndexedY(0x4400)) shouldBe 0x790044
        compile(ADC, ArgIndirectX(0x44)) shouldBe 0x6144
        compile(ADC, ArgIndirectY(0x44)) shouldBe 0x7144
        compile(ADC, ArgIndirect(0x12)) shouldBe 0x7212
        compile(AND, 0x44.toImm()) shouldBe 0x2944
        compile(AND, 0x44.toArg()) shouldBe 0x2544
        compile(AND, ArgIndexedX(0x44)) shouldBe 0x3544
        compile(AND, 0x4400.toArg()) shouldBe 0x2D0044
        compile(AND, ArgIndexedX(0x4400)) shouldBe 0x3D0044
        compile(AND, ArgIndexedY(0x4400)) shouldBe 0x390044
        compile(AND, ArgIndirectX(0x44)) shouldBe 0x2144
        compile(AND, ArgIndirectY(0x44)) shouldBe 0x3144
        compile(AND, ArgIndirect(0x12)) shouldBe 0x3212
        compile(CMP, 0x44.toImm()) shouldBe 0xC944
        compile(CMP, 0x44.toArg()) shouldBe 0xC544
        compile(CMP, ArgIndexedX(0x44)) shouldBe 0xD544
        compile(CMP, 0x4400.toArg()) shouldBe 0xCD0044
        compile(CMP, ArgIndexedX(0x4400)) shouldBe 0xDD0044
        compile(CMP, ArgIndexedY(0x4400)) shouldBe 0xD90044
        compile(CMP, ArgIndirectX(0x44)) shouldBe 0xC144
        compile(CMP, ArgIndirectY(0x44)) shouldBe 0xD144
        compile(CMP, ArgIndirect(0x12)) shouldBe 0xD212
        compile(CPX, 0x44.toImm()) shouldBe 0xE044
        compile(CPX, 0x44.toArg()) shouldBe 0xE444
        compile(CPX, 0x4400.toArg()) shouldBe 0xEC0044
        compile(CPY, 0x44.toImm()) shouldBe 0xC044
        compile(CPY, 0x44.toArg()) shouldBe 0xC444
        compile(CPY, 0x4400.toArg()) shouldBe 0xCC0044
        compile(EOR, 0x44.toImm()) shouldBe 0x4944
        compile(EOR, 0x44.toArg()) shouldBe 0x4544
        compile(EOR, ArgIndexedX(0x44)) shouldBe 0x5544
        compile(EOR, 0x4400.toArg()) shouldBe 0x4D0044
        compile(EOR, ArgIndexedX(0x4400)) shouldBe 0x5D0044
        compile(EOR, ArgIndexedY(0x4400)) shouldBe 0x590044
        compile(EOR, ArgIndirectX(0x44)) shouldBe 0x4144
        compile(EOR, ArgIndirectY(0x44)) shouldBe 0x5144
        compile(EOR, ArgIndirect(0x12)) shouldBe 0x5212
        compile(ORA, 0x44.toImm()) shouldBe 0x0944
        compile(ORA, 0x44.toArg()) shouldBe 0x0544
        compile(ORA, ArgIndexedX(0x44)) shouldBe 0x1544
        compile(ORA, 0x4400.toArg()) shouldBe 0x0D0044
        compile(ORA, ArgIndexedX(0x4400)) shouldBe 0x1D0044
        compile(ORA, ArgIndexedY(0x4400)) shouldBe 0x190044
        compile(ORA, ArgIndirectX(0x44)) shouldBe 0x0144
        compile(ORA, ArgIndirectY(0x44)) shouldBe 0x1144
        compile(ORA, ArgIndirect(0x12)) shouldBe 0x1212
        compile(SBC, 0x44.toImm()) shouldBe 0xE944
        compile(SBC, 0x44.toArg()) shouldBe 0xE544
        compile(SBC, ArgIndexedX(0x44)) shouldBe 0xF544
        compile(SBC, 0x4400.toArg()) shouldBe 0xED0044
        compile(SBC, ArgIndexedX(0x4400)) shouldBe 0xFD0044
        compile(SBC, ArgIndexedY(0x4400)) shouldBe 0xF90044
        compile(SBC, ArgIndirectX(0x44)) shouldBe 0xE144
        compile(SBC, ArgIndirectY(0x44)) shouldBe 0xF144
        compile(SBC, ArgIndirect(0x12)) shouldBe 0xF212
    }

    @Test fun `load instructions`() {
        compile(LDA, 0x44.toImm()) shouldBe 0xA944
        compile(LDA, 0x44.toArg()) shouldBe 0xA544
        compile(LDA, ArgIndexedX(0x44)) shouldBe 0xB544
        compile(LDA, 0x4400.toArg()) shouldBe 0xAD0044
        compile(LDA, ArgIndexedX(0x4400)) shouldBe 0xBD0044
        compile(LDA, ArgIndexedY(0x4400)) shouldBe 0xB90044
        compile(LDA, ArgIndirectX(0x44)) shouldBe 0xA144
        compile(LDA, ArgIndirectY(0x44)) shouldBe 0xB144
        compile(LDA, ArgIndirect(0x12)) shouldBe 0xB212
        compile(LDX, 0x44.toImm()) shouldBe 0xA244
        compile(LDX, 0x44.toArg()) shouldBe 0xA644
        compile(LDX, ArgIndexedY(0x44)) shouldBe 0xB644
        compile(LDX, 0x4400.toArg()) shouldBe 0xAE0044
        compile(LDX, ArgIndexedY(0x4400)) shouldBe 0xBE0044
        compile(LDY, 0x44.toImm()) shouldBe 0xA044
        compile(LDY, 0x44.toArg()) shouldBe 0xA444
        compile(LDY, ArgIndexedX(0x44)) shouldBe 0xB444
        compile(LDY, 0x4400.toArg()) shouldBe 0xAC0044
        compile(LDY, ArgIndexedX(0x4400)) shouldBe 0xBC0044
    }

    @Test fun `store instructions`() {
        compile(STA, 0x44.toArg()) shouldBe 0x8544
        compile(STA, ArgIndexedX(0x44)) shouldBe 0x9544
        compile(STA, 0x4400.toArg()) shouldBe 0x8D0044
        compile(STA, ArgIndexedX(0x4400)) shouldBe 0x9D0044
        compile(STA, ArgIndexedY(0x4400)) shouldBe 0x990044
        compile(STA, ArgIndirectX(0x44)) shouldBe 0x8144
        compile(STA, ArgIndirectY(0x44)) shouldBe 0x9144
        compile(STA, ArgIndirect(0x12)) shouldBe 0x9212
        compile(STX, 0x44.toArg()) shouldBe 0x8644
        compile(STX, ArgIndexedY(0x44)) shouldBe 0x9644
        compile(STX, 0x4400.toArg()) shouldBe 0x8E0044
        compile(STY, 0x44.toArg()) shouldBe 0x8444
        compile(STY, ArgIndexedX(0x44)) shouldBe 0x9444
        compile(STY, 0x4400.toArg()) shouldBe 0x8C0044
        compile(STZ, 0x12.toArg()) shouldBe 0x6412
        compile(STZ, ArgIndexedX(0x12)) shouldBe 0x7412
        compile(STZ, 0x3456.toArg()) shouldBe 0x9C5634
        compile(STZ, ArgIndexedX(0x3456)) shouldBe 0x9E5634
    }

    @Test fun `increment and decrement`() {
        compile(DEC) shouldBe 0x3A
        compile(DEC, 0x44.toArg()) shouldBe 0xC644
        compile(DEC, ArgIndexedX(0x44)) shouldBe 0xD644
        compile(DEC, 0x4400.toArg()) shouldBe 0xCE0044
        compile(DEC, ArgIndexedX(0x4400)) shouldBe 0xDE0044
        compile(INC) shouldBe 0x1A
        compile(INC, 0x44.toArg()) shouldBe 0xE644
        compile(INC, ArgIndexedX(0x44)) shouldBe 0xF644
        compile(INC, 0x4400.toArg()) shouldBe 0xEE0044
        compile(INC, ArgIndexedX(0x4400)) shouldBe 0xFE0044
        compile(DEX) shouldBe 0xCA
        compile(INX) shouldBe 0xE8
        compile(DEY) shouldBe 0x88
    }

    @Test fun `shift and rotate`() {
        compile(ASL) shouldBe 0x0A
        compile(ASL, 0x44.toArg()) shouldBe 0x0644
        compile(ASL, ArgIndexedX(0x44)) shouldBe 0x1644
        compile(ASL, 0x4400.toArg()) shouldBe 0x0E0044
        compile(ASL, ArgIndexedX(0x4400)) shouldBe 0x1E0044
        compile(LSR) shouldBe 0x4A
        compile(LSR, 0x44.toArg()) shouldBe 0x4644
        compile(LSR, 0x4400.toArg()) shouldBe 0x4E0044
        compile(LSR, ArgIndexedX(0x4400)) shouldBe 0x5E0044
        compile(ROL) shouldBe 0x2A
        compile(ROL, 0x44.toArg()) shouldBe 0x2644
        compile(ROL, ArgIndexedX(0x44)) shouldBe 0x3644
        compile(ROL, 0x4400.toArg()) shouldBe 0x2E0044
        compile(ROL, ArgIndexedX(0x4400)) shouldBe 0x3E0044
        compile(ROR) shouldBe 0x6A
        compile(ROR, 0x44.toArg()) shouldBe 0x6644
        compile(ROR, ArgIndexedX(0x44)) shouldBe 0x7644
        compile(ROR, 0x4400.toArg()) shouldBe 0x6E0044
        compile(ROR, ArgIndexedX(0x4400)) shouldBe 0x7E0044
    }

    @Test fun transfers() {
        compile(TAX) shouldBe 0xAA
        compile(TXA) shouldBe 0x8A
        compile(TAY) shouldBe 0xA8
        compile(TYA) shouldBe 0x98
        compile(TXS) shouldBe 0x9A
        compile(TSX) shouldBe 0xBA
    }

    @Test fun `flag instructions`() {
        compile(CLC) shouldBe 0x18
        compile(SEC) shouldBe 0x38
        compile(CLI) shouldBe 0x58
        compile(SEI) shouldBe 0x78
        compile(CLV) shouldBe 0xB8
        compile(CLD) shouldBe 0xD8
        compile(SED) shouldBe 0xF8
    }

    @Test fun `stack instructions`() {
        compile(PHA) shouldBe 0x48
        compile(PLA) shouldBe 0x68
        compile(PHP) shouldBe 0x08
        compile(PLP) shouldBe 0x28
        compile(PHX) shouldBe 0xDA
        compile(PHY) shouldBe 0x5A
        compile(PLX) shouldBe 0xFA
        compile(PLY) shouldBe 0x7A
    }

    @Test fun `jumps and control`() {
        compile(BRK) shouldBe 0x00
        compile(JMP, 0x5597.toArg()) shouldBe 0x4C9755
        compile(JMP, ArgIndirect(0x5597)) shouldBe 0x6C9755
        compile(JMP, ArgIndirect(0x55)) shouldBe 0x6C5500
        compile(JMP, ArgIndirectX(0x5597)) shouldBe 0x7C9755
        compile(JMP, ArgIndirectX(0x55)) shouldBe 0x7C5500
        compile(JSR, 0x5597.toArg()) shouldBe 0x209755
        compile(NOP) shouldBe 0xEA
        compile(RTI) shouldBe 0x40
        compile(RTS) shouldBe 0x60
    }

    @Test fun `bit instructions`() {
        compile(BIT, 0x44.toArg()) shouldBe 0x2444
        compile(BIT, 0x4400.toArg()) shouldBe 0x2C0044
        compile(BIT, 0x12.toImm()) shouldBe 0x8912
        compile(BIT, ArgIndexedX(0x34)) shouldBe 0x3434
        compile(BIT, ArgIndexedX(0x5678)) shouldBe 0x3C7856
        compile(TSB, 0x12.toArg()) shouldBe 0x0412
        compile(TSB, 0x3456.toArg()) shouldBe 0x0C5634
        compile(TRB, 0x12.toArg()) shouldBe 0x1412
        compile(TRB, 0x3456.toArg()) shouldBe 0x1C5634
    }
    @Test fun `instructions missing from the golden file`() {
        // BRA, STP, WAI are W65C816 extensions; INY simply has no golden line
        compile(BRA, 0.toArg()) shouldBe 0x8000
        compile(STP) shouldBe 0xDB
        compile(WAI) shouldBe 0xCB
        compile(INY) shouldBe 0xC8
    }

    @Test fun `bbr and bbs instructions`() {
        compile(BBR0, 0x12.toArg(), 0.toArg()) shouldBe 0x0F1200
        compile(BBR7, 0x34.toArg(), 2.toArg()) shouldBe 0x7F3402
        compile(BBS0, 0x12.toArg(), (-1).toArg()) shouldBe 0x8F12FF
        compile(BBS7, 0x34.toArg(), 0.toArg()) shouldBe 0xFF3400
    }

    @Test fun `rmb and smb instructions`() {
        compile(RMB0, 0x12.toArg()) shouldBe 0x0712
        compile(RMB7, 0x34.toArg()) shouldBe 0x7734
        compile(SMB0, 0x12.toArg()) shouldBe 0x8712
        compile(SMB7, 0x34.toArg()) shouldBe 0xF734
    }

    @Test fun `all bbr bbs rmb smb entries follow the opcode pattern`() {
        // BBRn = 0x0f + 0x10*n, BBSn = 0x8f + 0x10*n, RMBn = 0x07 + 0x10*n, SMBn = 0x87 + 0x10*n
        for (i in 0..7) {
            val addr = 0x20.toArg()
            val rel = 1.toArg()
            compile(MOS6502Cmd.getByName("bbr$i")!!, addr, rel) shouldBe
                    ((0x0f + 0x10 * i) shl 16) + (0x20 shl 8) + 1
            compile(MOS6502Cmd.getByName("bbs$i")!!, addr, rel) shouldBe
                    ((0x8f + 0x10 * i) shl 16) + (0x20 shl 8) + 1
            compile(MOS6502Cmd.getByName("rmb$i")!!, addr) shouldBe
                    ((0x07 + 0x10 * i) shl 8) + 0x20
            compile(MOS6502Cmd.getByName("smb$i")!!, addr) shouldBe
                    ((0x87 + 0x10 * i) shl 8) + 0x20
        }
    }

    @Test fun `instructions without zero page forms fall back to absolute`() {
        // JMP/JSR have no zero page address mode: the absolute one is used
        compile(JMP, 0x44.toArg()) shouldBe 0x4C4400
        compile(JSR, 0x44.toArg()) shouldBe 0x204400
    }

    @Test fun `resolved label argument`() {
        val resolver = { _: Int, labelOffset: Int -> labelOffset }
        val label = ArgLabel("loop", "loop", SourceLocation("test", 1, 1), resolver, resolved = 0x3456)
        compile(JMP, label) shouldBe 0x4C5634

        val relResolver = { currentOffset: Int, labelOffset: Int -> (labelOffset - currentOffset) - 2 }
        val relLabel = ArgLabel("loop", "loop", SourceLocation("test", 2, 1), relResolver, resolved = -3)
        compile(BRA, relLabel) shouldBe 0x80FD
    }

    @Test fun `unresolved label argument`() {
        val resolver = { _: Int, labelOffset: Int -> labelOffset }
        val label = ArgLabel("loop", "loop", SourceLocation("test", 1, 1), resolver)
        shouldThrow<AsmCompileException> {
            compile(JMP, label)
        }.message shouldBe "Label unresolved: loop"
    }

    @Test fun `immediate out of range`() {
        shouldThrow<AsmCompileException> {
            compile(ADC, 256.toImm())
        }.message shouldBe "Operand out of range (-128 <= s <= 255): 256"

        shouldThrow<AsmCompileException> {
            compile(ADC, (-129).toImm())
        }.message shouldBe "Operand out of range (-128 <= s <= 255): -129"
    }

    @Test fun `relative offset out of range`() {
        shouldThrow<AsmCompileException> {
            compile(BPL, 128.toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): 128"

        shouldThrow<AsmCompileException> {
            compile(BRA, (-129).toArg())
        }.message shouldBe "Operand out of range (-128 <= s <= 127): -129"
    }

    @Test fun `address out of range`() {
        shouldThrow<AsmCompileException> {
            compile(JMP, 0x10000.toArg())
        }.message shouldBe "Operand out of range (0 <= s <= 65535): 65536"

        shouldThrow<AsmCompileException> {
            compile(LDA, ArgIndirectY(0x1234))
        }.message shouldBe "Operand out of range (0 <= s <= 255): 4660"
    }

    @Test fun `missing and extra arguments`() {
        shouldThrow<AsmCompileException> {
            compile(LDA)
        }.message shouldBe "Argument expected"

        shouldThrow<AsmCompileException> {
            compile(BBR0, 0x12.toArg())
        }.message shouldBe "Argument expected"

        shouldThrow<AsmCompileException> {
            compile(ADC, 0x44.toArg(), 0x44.toArg())
        }.message shouldBe "Garbage after instruction: 68"
    }

    @Test fun `wrong operand type`() {
        val bogus = object : AsmArg {
            override fun toString(): String = "bogus"
        }
        shouldThrow<AsmCompileException> {
            compile(ADC, bogus)
        }.message shouldBe "Wrong operand: bogus"
    }

    @Test fun `no opcode for addressing mode`() {
        // STX has no 16-bit indexed Y form and no fallback beyond it
        shouldThrow<AsmCompileException> {
            compile(STX, ArgIndexedY(0x4400))
        }.message shouldBe "No instruction found for addressing mode: IDX16Y"
    }

    @Test fun predicates() {
        is6502Instruction("lda") shouldBe true
        is6502Instruction("LDA") shouldBe true
        is6502Instruction("bbr0") shouldBe true
        is6502Instruction("halt") shouldBe false
    }

    @Test fun `str and getByName`() {
        NOP.str() shouldBe "nop"
        BRK.str() shouldBe "brk"
        ADC.str(0x44.toImm()) shouldBe "adc\t#68"
        ADC.str(0x44.toArg()) shouldBe "adc\t68"
        ADC.str(ArgIndexedX(0x5678)) shouldBe "adc\t22136,x"
        JMP.str(ArgIndirect(0x55)) shouldBe "jmp\t(85)"

        MOS6502Cmd.getByName("lda") shouldBe LDA
        MOS6502Cmd.getByName("BBR0") shouldBe BBR0
        MOS6502Cmd.getByName("nonexistent") shouldBe null
    }

    private fun compile(cmd: MOS6502Cmd, vararg args: AsmArg): Int {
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