package ru.trolsoft.therat.arch.riscv

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import ru.trolsoft.compiler.generator.BinaryOutput
import ru.trolsoft.compiler.generator.Endian
import ru.trolsoft.therat.arch.ArgNumber
import ru.trolsoft.therat.arch.AsmArg
import ru.trolsoft.therat.arch.AsmCompileException
import ru.trolsoft.therat.arch.riscv.RiscvCmd.*
import ru.trolsoft.therat.arch.riscv.ArgReg.*

class AssemblerTest {

    @Test fun `fixed encoding commands`() {
        compile(NOP) shouldBe 0x00000013
        compile(RET) shouldBe 0x00008067
        compile(ECALL) shouldBe 0x00000073
        compile(EBREAK) shouldBe 0x00100073
        compile(FENCE) shouldBe 0x0ff0000f
        compile(FENCE_I) shouldBe 0x0000100f
    }

    @Test fun `r-type commands`() {
        compile(ADD, RA, T0, T1) shouldBe 0x006280B3
        compile(SUB, A0, A1, A2) shouldBe 0x40C58533
        compile(SLL, ZERO, ZERO, ZERO) shouldBe 0x00001033
        compile(SRA, SP, RA, SP) shouldBe 0x4020D133

        compile(MUL, A0, A1, A2) shouldBe 0x02C58533
        compile(DIVU, T0, T1, T2) shouldBe 0x027352B3
        compile(REM, GP, TP, S0) shouldBe 0x028261B3
    }

    @Test fun `i-type commands`() {
        compile(ADDI, SP, SP, (-16).toArg()) shouldBe 0xFF010113
        compile(ADDI, SP, SP, 2047.toArg()) shouldBe 0x7FF10113
        compile(SLTI, A0, A1, (-2048).toArg()) shouldBe 0x8005A513
        compile(XORI, A0, A0, (-1).toArg()) shouldBe 0xFFF54513
        compile(JALR, RA, T0, (-8).toArg()) shouldBe 0xFF8280E7

        compile(SLLI, A0, A0, 3.toArg()) shouldBe 0x00351513
        compile(SRLI, A0, A0, 31.toArg()) shouldBe 0x01F55513
        compile(SRAI, A0, A0, 3.toArg()) shouldBe 0x40355513
    }

    @Test fun `u-type commands`() {
        compile(LUI, A0, 0x12345.toArg()) shouldBe 0x12345537
        compile(LUI, A0, (-1).toArg()) shouldBe 0xFFFFF537
        compile(AUIPC, GP, (-1).toArg()) shouldBe 0xFFFFF197
    }

    @Test fun `load commands`() {
        compile(LB, A0, SP, (-1).toArg()) shouldBe 0xFFF10503
        compile(LW, A0, SP, 8.toArg()) shouldBe 0x00812503
        compile(LBU, A0, SP, 8.toArg()) shouldBe 0x00814503
        compile(LHU, T0, S1, 2047.toArg()) shouldBe 0x7FF4D283
    }

    @Test fun `store commands`() {
        compile(SB, A1, SP, (-1).toArg()) shouldBe 0xFEB10FA3
        compile(SW, A1, SP, 4.toArg()) shouldBe 0x00B12223
        compile(SH, A1, SP, 2047.toArg()) shouldBe 0x7EB11FA3
    }

    @Test fun `branch commands`() {
        compile(BEQ, T0, T1, 16.toArg()) shouldBe 0x00628863
        compile(BNE, T0, T1, (-8).toArg()) shouldBe 0xFE629CE3
        compile(BGE, T0, ZERO, (-8).toArg()) shouldBe 0xFE02DCE3
        compile(BLTU, RA, A0, (-1024).toArg()) shouldBe 0xC0A0E0E3
        compile(BGEU, RA, A0, (-1024).toArg()) shouldBe 0xC0A0F0E3
    }

    @Test fun `jump commands`() {
        compile(JAL, RA, 0x1000.toArg()) shouldBe 0x000010EF
        compile(JAL, RA, (-1024).toArg()) shouldBe 0xC01FF0EF
        compile(JAL, ZERO, 1048574.toArg()) shouldBe 0x7FFFF06F
    }

    @Test fun `wrong arguments`() {
        shouldThrow<AsmCompileException> {
            compile(ADD, RA, T0)
        }

        shouldThrow<AsmCompileException> {
            compile(ADDI, RA, RA, 2048.toArg())
        }

        shouldThrow<AsmCompileException> {
            compile(ADDI, RA, RA, (-2049).toArg())
        }

        shouldThrow<AsmCompileException> {
            compile(SLLI, A0, A0, 32.toArg())
        }

        shouldThrow<AsmCompileException> {
            compile(BEQ, T0, T1, (-4097).toArg())
        }

        shouldThrow<AsmCompileException> {
            compile(JAL, RA, 1048576.toArg())
        }

        shouldThrow<AsmCompileException> {
            compile(NOP, RA)
        }

        shouldThrow<AsmCompileException> {
            compile(ADD, ArgNumber(1), T0, T1)
        }
    }

    @Test fun `command lookup by name`() {
        RiscvCmd.getByName("add") shouldBe ADD
        RiscvCmd.getByName("fence.i") shouldBe FENCE_I
        RiscvCmd.getByName("lbu") shouldBe LBU
        RiscvCmd.getByName("unknown") shouldBe null
    }

    @Test fun `instruction and register predicates`() {
        isRiscvInstruction("Lw") shouldBe true
        isRiscvInstruction("fence.i") shouldBe true
        isRiscvInstruction("foobar") shouldBe false
        isRiscvRegister("a0") shouldBe true
        isRiscvRegister("ZERO") shouldBe true
        isRiscvRegister("x10") shouldBe false
    }

    @Test fun `command string representation`() {
        ADD.str() shouldBe "add"
        NOP.str() shouldBe "nop"
    }

    private fun compile(cmd: RiscvCmd, vararg args: AsmArg): Long {
        val sz = cmd.size(*args)
        sz shouldBe 4
        val out = BinaryOutput(Endian.LITTLE).apply {
            gotoAddress(0)
            reserve(sz)
            allocatePages()
            gotoAddress(0)
        }
        cmd.compile(out, *args)
        val page = out.pages[0]
        return (page[3].toLong() shl 24) + (page[2].toLong() shl 16) + (page[1].toLong() shl 8) + page[0]
    }

    private fun Int.toArg(): ArgNumber = ArgNumber(this)
}