package ru.trolsoft.therat.arch.riscv

import ru.trolsoft.therat.arch.*

enum class ArgType {
    CONST,
    REG,
    LABEL
}

enum class ArgReg : AsmArg {
    ZERO, RA, SP, GP, TP,
    T0, T1, T2, S0, S1,
    A0, A1, A2, A3, A4, A5, A6, A7,
    S2, S3, S4, S5, S6, S7, S8, S9, S10, S11,
    T3, T4, T5, T6;

    companion object {
        fun fromStr(s: String): ArgReg? =
            try {
                valueOf(s.uppercase())
            } catch (_: Exception) {
                null
            }
    }
}

enum class RiscvCmd(
    val arg1: ArgType? = null,
    val arg2: ArgType? = null,
    val arg3: ArgType? = null
) : AsmCmd {
    // R-type: rd, rs1, rs2
    ADD(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x00, out, *args)
    },
    SUB(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x20, 0x00, out, *args)
    },
    SLL(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x01, out, *args)
    },
    SLT(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x02, out, *args)
    },
    SLTU(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x03, out, *args)
    },
    XOR(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x04, out, *args)
    },
    SRL(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x05, out, *args)
    },
    SRA(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x20, 0x05, out, *args)
    },
    OR(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x06, out, *args)
    },
    AND(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x00, 0x07, out, *args)
    },

    // M-extension: rd, rs1, rs2
    MUL(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x00, out, *args)
    },
    MULH(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x01, out, *args)
    },
    MULHSU(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x02, out, *args)
    },
    MULHU(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x03, out, *args)
    },
    DIV(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x04, out, *args)
    },
    DIVU(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x05, out, *args)
    },
    REM(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x06, out, *args)
    },
    REMU(ArgType.REG, ArgType.REG, ArgType.REG) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRType(0x01, 0x07, out, *args)
    },

    // I-type arithmetic: rd, rs1, imm
    ADDI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIType(0x13, 0x00, out, *args)
    },
    SLTI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIType(0x13, 0x02, out, *args)
    },
    SLTIU(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIType(0x13, 0x03, out, *args)
    },
    XORI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIType(0x13, 0x04, out, *args)
    },
    ORI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIType(0x13, 0x06, out, *args)
    },
    ANDI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIType(0x13, 0x07, out, *args)
    },
    // Shifts: shamt in imm[4:0], upper imm bits are fixed by the instruction
    SLLI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileShiftType(0x00, 0x01, out, *args)
    },
    SRLI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileShiftType(0x00, 0x05, out, *args)
    },
    SRAI(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileShiftType(0x20, 0x05, out, *args)
    },
    JALR(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIType(0x67, 0x00, out, *args)
    },

    // U-type: rd, imm20
    LUI(ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileUType(0x37, out, *args)
    },
    AUIPC(ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileUType(0x17, out, *args)
    },

    // Loads: rd, offset(rs1)
    LB(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileLoadType(0x00, out, *args)
    },
    LH(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileLoadType(0x01, out, *args)
    },
    LW(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileLoadType(0x02, out, *args)
    },
    LBU(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileLoadType(0x04, out, *args)
    },
    LHU(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileLoadType(0x05, out, *args)
    },

    // Stores: rs2, offset(rs1)
    SB(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileStoreType(0x00, out, *args)
    },
    SH(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileStoreType(0x01, out, *args)
    },
    SW(ArgType.REG, ArgType.REG, ArgType.CONST) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileStoreType(0x02, out, *args)
    },

    // B-type: rs1, rs2, offset (branch target relative to current instruction)
    BEQ(ArgType.REG, ArgType.REG, ArgType.LABEL) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBType(0x00, out, *args)
    },
    BNE(ArgType.REG, ArgType.REG, ArgType.LABEL) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBType(0x01, out, *args)
    },
    BLT(ArgType.REG, ArgType.REG, ArgType.LABEL) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBType(0x04, out, *args)
    },
    BGE(ArgType.REG, ArgType.REG, ArgType.LABEL) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBType(0x05, out, *args)
    },
    BLTU(ArgType.REG, ArgType.REG, ArgType.LABEL) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBType(0x06, out, *args)
    },
    BGEU(ArgType.REG, ArgType.REG, ArgType.LABEL) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBType(0x07, out, *args)
    },

    // J-type: rd, offset (jump target relative to current instruction)
    JAL(ArgType.REG, ArgType.LABEL) {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileJType(out, *args)
    },

    // Pseudo-instructions (1:1 aliases encoded into real instructions)
    MV(ArgType.REG, ArgType.REG) {
        // mv rd, rs  ==  addi rd, rs, 0
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            ADDI.compile(out, args[0], args[1], ArgNumber(0))
    },
    NOT(ArgType.REG, ArgType.REG) {
        // not rd, rs  ==  xori rd, rs, -1
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            XORI.compile(out, args[0], args[1], ArgNumber(-1))
    },
    NEG(ArgType.REG, ArgType.REG) {
        // neg rd, rs  ==  sub rd, zero, rs
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            SUB.compile(out, args[0], ArgReg.ZERO, args[1])
    },
    J(ArgType.LABEL) {
        // j label  ==  jal zero, label
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            JAL.compile(out, ArgReg.ZERO, args[0])
    },
    JR(ArgType.REG) {
        // jr rs  ==  jalr zero, rs, 0
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            JALR.compile(out, ArgReg.ZERO, args[0], ArgNumber(0))
    },

    // Fixed encoding instructions
    NOP {
        // addi x0, x0, 0
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x00000013, out, *args)
    },
    RET {
        // jalr x0, x1, 0
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x00008067, out, *args)
    },
    ECALL {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x00000073, out, *args)
    },
    EBREAK {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x00100073, out, *args)
    },
    FENCE {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x0ff0000f, out, *args)
    },
    FENCE_I {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x0000100f, out, *args)
    };

    override fun size(vararg args: AsmArg): Int = 4

    override fun str(vararg args: AsmArg): String {
        val name = this.toString().lowercase()
        return if (args.isEmpty()) {
            name
        } else {
            "$name\t${args.joinToString(", ")}"
        }
    }

    // R-type: funct7[31:25] rs2[24:20] rs1[19:15] funct3[14:12] rd[11:7] opcode[6:0]
    protected fun compileRType(funct7: Int, funct3: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(3, *args)
        val rd = checkReg(args[0])
        val rs1 = checkReg(args[1])
        val rs2 = checkReg(args[2])
        out.addDword(
            (funct7 shl 25) or
                    (rs2 shl 20) or
                    (rs1 shl 15) or
                    (funct3 shl 12) or
                    (rd shl 7) or
                    0x33
        )
    }

    // I-type: imm[31:20] rs1[19:15] funct3[14:12] rd[11:7] opcode[6:0]
    protected fun compileIType(opcode: Int, funct3: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(3, *args)
        val rd = checkReg(args[0])
        val rs1 = checkReg(args[1])
        val imm = checkImm(args[2], 12)
        out.addDword(
            (imm shl 20) or
                    (rs1 shl 15) or
                    (funct3 shl 12) or
                    (rd shl 7) or
                    opcode
        )
    }

    // Shifts: imm[11:5] is fixed (0 or 0x20), shamt[4:0] is the operand
    protected fun compileShiftType(funct7: Int, funct3: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(3, *args)
        val rd = checkReg(args[0])
        val rs1 = checkReg(args[1])
        val shamt = checkNumber(args[2], 31)
        val imm = (funct7 shl 5) or shamt
        out.addDword(
            (imm shl 20) or
                    (rs1 shl 15) or
                    (funct3 shl 12) or
                    (rd shl 7) or
                    0x13
        )
    }

    // U-type: imm[31:12] rd[11:7] opcode[6:0]
    protected fun compileUType(opcode: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        val rd = checkReg(args[0])
        val imm = checkImm(args[1], 20)
        out.addDword(
            (imm shl 12) or
                    (rd shl 7) or
                    opcode
        )
    }

    // Load: imm[31:20] rs1[19:15] funct3[14:12] rd[11:7] opcode=0x03
    protected fun compileLoadType(funct3: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(3, *args)
        val rd = checkReg(args[0])
        val rs1 = checkReg(args[1])
        val imm = checkImm(args[2], 12)
        out.addDword(
            (imm shl 20) or
                    (rs1 shl 15) or
                    (funct3 shl 12) or
                    (rd shl 7) or
                    0x03
        )
    }

    // Store: imm[31:25] rs2[24:20] rs1[19:15] funct3[14:12] imm[11:7] opcode=0x23
    protected fun compileStoreType(funct3: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(3, *args)
        val rs2 = checkReg(args[0])
        val rs1 = checkReg(args[1])
        val imm = checkImm(args[2], 12)
        out.addDword(
            ((imm shr 5 and 0x7f) shl 25) or
                    (rs2 shl 20) or
                    (rs1 shl 15) or
                    (funct3 shl 12) or
                    ((imm and 0x1f) shl 7) or
                    0x23
        )
    }

    // B-type: imm[31|30:25] rs2[24:20] rs1[19:15] funct3[14:12] imm[11:8|7] opcode=0x63
    protected fun compileBType(funct3: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(3, *args)
        val rs1 = checkReg(args[0])
        val rs2 = checkReg(args[1])
        val imm = checkImm(args[2], 13)
        out.addDword(
            ((imm shr 12 and 1) shl 31) or
                    ((imm shr 5 and 0x3f) shl 25) or
                    (rs2 shl 20) or
                    (rs1 shl 15) or
                    (funct3 shl 12) or
                    ((imm shr 1 and 0xf) shl 8) or
                    ((imm shr 11 and 1) shl 7) or
                    0x63
        )
    }

    // J-type: imm[31|30:21|20|19:12] rd[11:7] opcode=0x6f
    protected fun compileJType(out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        val rd = checkReg(args[0])
        val imm = checkImm(args[1], 21)
        out.addDword(
            ((imm shr 20 and 1) shl 31) or
                    ((imm shr 1 and 0x3ff) shl 21) or
                    ((imm shr 11 and 1) shl 20) or
                    ((imm shr 12 and 0xff) shl 12) or
                    (rd shl 7) or
                    0x6f
        )
    }

    protected fun compileSimpleCmd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(0, *args)
        out.addDword(code)
    }

    protected fun checkReg(arg: AsmArg): Int {
        if (arg !is ArgReg) {
            throw AsmCompileException("Register expected but $arg found")
        }
        return arg.ordinal
    }

    protected fun checkImm(arg: AsmArg, bits: Int): Int {
        val half = 1 shl (bits - 1)
        val value = when (arg) {
            is ArgNumber -> arg.value
            is DeferredNumberArg -> {
                arg.resolved ?: throw AsmCompileException("Argument unresolved: $arg")
            }
            is ArgLabel -> {
                arg.resolved ?: throw AsmCompileException("Label unresolved: $arg")
            }
            else -> throw AsmCompileException("Number expected")
        }
        if (value !in -half until half) {
            throw AsmCompileException("Immediate out of range (${-half} <= imm < $half): $value")
        }
        return value
    }

    companion object {
        private val map: Map<String, RiscvCmd> = buildMap()

        private fun buildMap(): Map<String, RiscvCmd> {
            val map = mutableMapOf<String, RiscvCmd>()
            for (v in RiscvCmd.entries) {
                map[v.name.lowercase().replace("_", ".")] = v
            }
            return map.toMap()
        }

        fun getByName(name: String): RiscvCmd? {
            return map[name.lowercase().replace("_", ".")]
        }
    }
}