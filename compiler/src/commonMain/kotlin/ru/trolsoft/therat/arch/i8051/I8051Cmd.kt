package ru.trolsoft.therat.arch.i8051

import ru.trolsoft.therat.arch.*

enum class ArgType {
    CONST,
    REG,
    LABEL_ABS,
    LABEL_REL,
}

enum class ArgReg : AsmArg {
    R0, R1, R2, R3, R4, R5, R6, R7;

    companion object {
        fun fromStr(s: String): ArgReg? =
            try {
                valueOf(s.uppercase())
            } catch (_: Exception) {
                null
            }
    }
}

/**
 * Special 8051 operands: pseudo registers (A, C, AB, DPTR) and indirect forms
 * (@R0, @R1, @DPTR, @A+DPTR, @A+PC).
 */
enum class ArgSpecial(private val syntax: String) : AsmArg {
    A("a"),
    C("c"),
    AB("ab"),
    DPTR("dptr"),
    AT_R0("@r0"),
    AT_R1("@r1"),
    AT_DPTR("@dptr"),
    AT_A_PLUS_DPTR("@a+dptr"),
    AT_A_PLUS_PC("@a+pc");

    override fun toString(): String = syntax

    companion object {
        fun fromStr(s: String): ArgSpecial? =
            entries.firstOrNull { it.syntax == s.lowercase() }
    }
}

/**
 * Immediate operand (`#data`). Direct operands are passed as regular
 * [ArgNumber] / [ArgLabel] / [DeferredNumberArg] values, so the two forms
 * never mix in one instruction.
 */
class ArgImm(val value: Int) : AsmArg {
    override fun toString(): String = "#$value"
}

/**
 * Negated bit operand (`/bit`), used by ORL C, /bit and ANL C, /bit.
 */
class ArgSlashBit(val value: Int) : AsmArg {
    override fun toString(): String = "/$value"
}

/**
 * 8051 (MCS-51) instruction set, encoded the same way naken_asm does
 * (see table/8051.cpp). Polymorphic mnemonics (MOV, ADD, ORL, ...) dispatch
 * on the runtime argument types.
 *
 * Jump targets are absolute addresses resolved by the compiler through an
 * [ArgLabel] resolver; relative operands (SJMP, JB, CJNE, DJNZ, ...) must be
 * resolved to signed offsets in -128..127 (target - address of the next instruction).
 */
enum class I8051Cmd(val arg1: ArgType? = null, val arg2: ArgType? = null) : AsmCmd {
    NOP {  // 0x00
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x00, out, *args)
    },
    AJMP(ArgType.LABEL_ABS) {  // 0x01 | page, low address byte
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compilePageCmd(0x01, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    LJMP(ArgType.LABEL_ABS) {  // 0x02, address high byte first
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileAbsoluteCmd(0x02, out, *args)

        override fun size(vararg args: AsmArg): Int = 3
    },
    RR {  // 0x03, rr a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithA(0x03, out, *args)
    },
    INC {  // 0x04 a / 0x05 dir / 0x06-0x07 @R0-@R1 / 0x08-0x0f Rn
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIncDecCmd(0x04, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return if (isDirectArg(args[0])) 2 else 1
        }
    },
    DEC {  // 0x14 a / 0x15 dir / 0x16-0x17 @R0-@R1 / 0x18-0x1f Rn
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileIncDecCmd(0x14, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return if (isDirectArg(args[0])) 2 else 1
        }
    },
    JBC(ArgType.CONST, ArgType.LABEL_REL) {  // 0x10 | bit, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitRelCmd(0x10, out, *args)

        override fun size(vararg args: AsmArg): Int = 3
    },
    ACALL(ArgType.LABEL_ABS) {  // 0x11 | page, low address byte
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compilePageCmd(0x11, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    LCALL(ArgType.LABEL_ABS) {  // 0x12, address high byte first
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileAbsoluteCmd(0x12, out, *args)

        override fun size(vararg args: AsmArg): Int = 3
    },
    RRC {  // 0x13, rrc a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithA(0x13, out, *args)
    },
    JB(ArgType.CONST, ArgType.LABEL_REL) {  // 0x20 | bit, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitRelCmd(0x20, out, *args)

        override fun size(vararg args: AsmArg): Int = 3
    },
    RET {  // 0x22
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x22, out, *args)
    },
    RL {  // 0x23, rl a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithA(0x23, out, *args)
    },
    ADD {  // 0x24-0x2f: A, #data / A, dir / A, @R0-@R1 / A, Rn
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileASrc(0x24, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val src = args[1]
            return if (src is ArgReg || src == ArgSpecial.AT_R0 || src == ArgSpecial.AT_R1) 1 else 2
        }
    },
    ADDC {  // 0x34-0x3f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileASrc(0x34, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val src = args[1]
            return if (src is ArgReg || src == ArgSpecial.AT_R0 || src == ArgSpecial.AT_R1) 1 else 2
        }
    },
    JNB(ArgType.CONST, ArgType.LABEL_REL) {  // 0x30 | bit, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitRelCmd(0x30, out, *args)

        override fun size(vararg args: AsmArg): Int = 3
    },
    RETI {  // 0x32
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x32, out, *args)
    },
    RLC {  // 0x33, rlc a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithA(0x33, out, *args)
    },
    JC(ArgType.LABEL_REL) {  // 0x40, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelCmd(0x40, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    ORL {  // 0x42-0x4f, 0x72, 0xa0
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            if (args[0] == ArgSpecial.C) {
                compileBitOrNegBit(0x72, 0xA0, out, *args)
            } else {
                compileLogicCmd(0x42, out, *args)
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            return when {
                isDirectArg(dst) -> 2
                dst == ArgSpecial.A && (src == ArgSpecial.AT_R0 || src == ArgSpecial.AT_R1 || src is ArgReg) -> 1
                else -> 2
            }
        }
    },
    JNC(ArgType.LABEL_REL) {  // 0x50, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelCmd(0x50, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    ANL {  // 0x52-0x5f, 0x82, 0xb0
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            if (args[0] == ArgSpecial.C) {
                compileBitOrNegBit(0x82, 0xB0, out, *args)
            } else {
                compileLogicCmd(0x52, out, *args)
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            return when {
                isDirectArg(dst) -> 2
                dst == ArgSpecial.A && (src == ArgSpecial.AT_R0 || src == ArgSpecial.AT_R1 || src is ArgReg) -> 1
                else -> 2
            }
        }
    },
    JZ(ArgType.LABEL_REL) {  // 0x60, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelCmd(0x60, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    XRL {  // 0x62-0x6f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            compileLogicCmd(0x62, out, *args)
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            return when {
                isDirectArg(dst) -> 2
                dst == ArgSpecial.A && (src == ArgSpecial.AT_R0 || src == ArgSpecial.AT_R1 || src is ArgReg) -> 1
                else -> 2
            }
        }
    },
    JNZ(ArgType.LABEL_REL) {  // 0x70, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelCmd(0x70, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    JMP {  // 0x73, jmp @a+dptr
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            if (args[0] != ArgSpecial.AT_A_PLUS_DPTR) {
                throw AsmCompileException("@A+DPTR expected: ${args[0]}")
            }
            out.addByte(0x73)
        }
    },
    MOV {  // polymorphic, see compile()
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            when {
                dst == ArgSpecial.A -> when (src) {
                    is ArgImm -> emitImm(0x74, src, out)
                    is ArgNumber, is ArgLabel, is DeferredNumberArg -> emitDirect(0xE5, src, out)
                    ArgSpecial.AT_R0 -> out.addByte(0xE6)
                    ArgSpecial.AT_R1 -> out.addByte(0xE7)
                    is ArgReg -> out.addByte(0xE8 + src.ordinal)
                    else -> throw AsmCompileException("Wrong source operand: $src")
                }
                dst == ArgSpecial.DPTR -> {
                    val value = checkImm(src, 0xffff, -32768)
                    out.addByte(0x90)
                    out.addByte(value shr 8)
                    out.addByte(value and 0xff)
                }
                dst == ArgSpecial.C -> {
                    val bit = checkByte(src)
                    out.addByte(0xA2)
                    out.addByte(bit)
                }
                dst == ArgSpecial.AT_R0 || dst == ArgSpecial.AT_R1 -> {
                    val index = if (dst == ArgSpecial.AT_R0) 0 else 1
                    when (src) {
                        is ArgImm -> emitImm(0x76 + index, src, out)
                        is ArgNumber, is ArgLabel, is DeferredNumberArg -> emitDirect(0xA6 + index, src, out)
                        ArgSpecial.A -> out.addByte(0xF6 + index)
                        else -> throw AsmCompileException("Wrong source operand: $src")
                    }
                }
                dst is ArgReg -> when (src) {
                    is ArgImm -> emitImm(0x78 + dst.ordinal, src, out)
                    is ArgNumber, is ArgLabel, is DeferredNumberArg -> emitDirect(0xA8 + dst.ordinal, src, out)
                    ArgSpecial.A -> out.addByte(0xF8 + dst.ordinal)
                    else -> throw AsmCompileException("Wrong source operand: $src")
                }
                isDirectArg(dst) -> when (src) {
                    is ArgImm -> emitImm(0x75, src, out)
                    is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                        // MOV direct, direct emits the source byte first
                        val s = checkByte(src)
                        val d = checkByte(dst)
                        out.addByte(0x85)
                        out.addByte(s)
                        out.addByte(d)
                    }
                    ArgSpecial.A -> {
                        val direct = checkByte(dst)
                        out.addByte(0xF5)
                        out.addByte(direct)
                    }
                    ArgSpecial.C -> {
                        val bit = checkByte(dst)
                        out.addByte(0x92)
                        out.addByte(bit)
                    }
                    ArgSpecial.AT_R0 -> {
                        val direct = checkByte(dst)
                        out.addByte(0x86)
                        out.addByte(direct)
                    }
                    ArgSpecial.AT_R1 -> {
                        val direct = checkByte(dst)
                        out.addByte(0x87)
                        out.addByte(direct)
                    }
                    is ArgReg -> {
                        val direct = checkByte(dst)
                        out.addByte(0x88 + src.ordinal)
                        out.addByte(direct)
                    }
                    else -> throw AsmCompileException("Wrong source operand: $src")
                }
                else -> throw AsmCompileException("Wrong destination operand: $dst")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            return when {
                dst == ArgSpecial.DPTR -> 3
                isDirectArg(dst) && isDirectArg(src) -> 3
                dst == ArgSpecial.A && (src == ArgSpecial.AT_R0 || src == ArgSpecial.AT_R1 || src is ArgReg) -> 1
                (dst == ArgSpecial.AT_R0 || dst == ArgSpecial.AT_R1 || dst is ArgReg) && src == ArgSpecial.A -> 1
                else -> 2
            }
        }
    },
    SJMP(ArgType.LABEL_REL) {  // 0x80, rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelCmd(0x80, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    MOVC {  // 0x83 movc a, @a+pc / 0x93 movc a, @a+dptr
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            when (args[1]) {
                ArgSpecial.AT_A_PLUS_PC -> out.addByte(0x83)
                ArgSpecial.AT_A_PLUS_DPTR -> out.addByte(0x93)
                else -> throw AsmCompileException("@A+PC or @A+DPTR expected: ${args[1]}")
            }
        }
    },
    DIV {  // 0x84, div ab
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithAB(0x84, out, *args)
    },
    SUBB {  // 0x94-0x9f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileASrc(0x94, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val src = args[1]
            return if (src is ArgReg || src == ArgSpecial.AT_R0 || src == ArgSpecial.AT_R1) 1 else 2
        }
    },
    MUL {  // 0xa4, mul ab
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithAB(0xA4, out, *args)
    },
    CPL {  // 0xb2 bit / 0xb3 c / 0xf4 a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            when (val arg = args[0]) {
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val bit = checkByte(arg)
                    out.addByte(0xB2)
                    out.addByte(bit)
                }
                ArgSpecial.C -> out.addByte(0xB3)
                ArgSpecial.A -> out.addByte(0xF4)
                else -> throw AsmCompileException("Bit, C or A expected: $arg")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return if (isDirectArg(args[0])) 2 else 1
        }
    },
    CJNE {  // 0xb4-0xbf: a,# / a,dir / @Rn,# / Rn,# with rel
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(3, *args)
            val rel = checkNumber(args[2], 127, -128)
            val dst = args[0]
            val src = args[1]
            when {
                dst == ArgSpecial.A -> when (src) {
                    is ArgImm -> {
                        val value = checkImm(src, 255, -128)
                        out.addByte(0xB4)
                        out.addByte(value and 0xff)
                        out.addByte(rel and 0xff)
                    }
                    is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                        val direct = checkByte(src)
                        out.addByte(0xB5)
                        out.addByte(direct)
                        out.addByte(rel and 0xff)
                    }
                    else -> throw AsmCompileException("Immediate or direct expected: $src")
                }
                dst == ArgSpecial.AT_R0 || dst == ArgSpecial.AT_R1 -> {
                    val index = if (dst == ArgSpecial.AT_R0) 0 else 1
                    if (src !is ArgImm) {
                        throw AsmCompileException("Immediate expected: $src")
                    }
                    val value = checkImm(src, 255, -128)
                    out.addByte(0xB6 + index)
                    out.addByte(value and 0xff)
                    out.addByte(rel and 0xff)
                }
                dst is ArgReg -> {
                    if (src !is ArgImm) {
                        throw AsmCompileException("Immediate expected: $src")
                    }
                    val value = checkImm(src, 255, -128)
                    out.addByte(0xB8 + dst.ordinal)
                    out.addByte(value and 0xff)
                    out.addByte(rel and 0xff)
                }
                else -> throw AsmCompileException("Wrong first operand: $dst")
            }
        }

        override fun size(vararg args: AsmArg): Int = 3
    },
    PUSH(ArgType.CONST) {  // 0xc0, direct
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileDirectCmd(0xC0, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    CLR {  // 0xc2 bit / 0xc3 c / 0xe4 a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            when (val arg = args[0]) {
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val bit = checkByte(arg)
                    out.addByte(0xC2)
                    out.addByte(bit)
                }
                ArgSpecial.C -> out.addByte(0xC3)
                ArgSpecial.A -> out.addByte(0xE4)
                else -> throw AsmCompileException("Bit, C or A expected: $arg")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return if (isDirectArg(args[0])) 2 else 1
        }
    },
    SWAP {  // 0xc4, swap a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithA(0xC4, out, *args)
    },
    XCH {  // 0xc5 a,dir / 0xc6-0xc7 a,@Rn / 0xc8-0xcf a,Rn
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            when (val src = args[1]) {
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> emitDirect(0xC5, src, out)
                ArgSpecial.AT_R0 -> out.addByte(0xC6)
                ArgSpecial.AT_R1 -> out.addByte(0xC7)
                is ArgReg -> out.addByte(0xC8 + src.ordinal)
                else -> throw AsmCompileException("Wrong source operand: $src")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return if (isDirectArg(args[1])) 2 else 1
        }
    },
    POP(ArgType.CONST) {  // 0xd0, direct
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileDirectCmd(0xD0, out, *args)

        override fun size(vararg args: AsmArg): Int = 2
    },
    SETB {  // 0xd2 bit / 0xd3 c
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            when (val arg = args[0]) {
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val bit = checkByte(arg)
                    out.addByte(0xD2)
                    out.addByte(bit)
                }
                ArgSpecial.C -> out.addByte(0xD3)
                else -> throw AsmCompileException("Bit or C expected: $arg")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return if (isDirectArg(args[0])) 2 else 1
        }
    },
    DA {  // 0xd4, da a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileCmdWithA(0xD4, out, *args)
    },
    DJNZ {  // 0xd5 dir, rel (3 bytes) / 0xd8-0xdf Rn, rel (2 bytes)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            val rel = checkNumber(args[1], 127, -128)
            when (val dst = args[0]) {
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val direct = checkByte(dst)
                    out.addByte(0xD5)
                    out.addByte(direct)
                    out.addByte(rel and 0xff)
                }
                is ArgReg -> {
                    out.addByte(0xD8 + dst.ordinal)
                    out.addByte(rel and 0xff)
                }
                else -> throw AsmCompileException("Direct or register expected: $dst")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return if (isDirectArg(args[0])) 3 else 2
        }
    },
    XCHD {  // 0xd6 a,@r0 / 0xd7 a,@r1
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            when (args[1]) {
                ArgSpecial.AT_R0 -> out.addByte(0xD6)
                ArgSpecial.AT_R1 -> out.addByte(0xD7)
                else -> throw AsmCompileException("@R0 or @R1 expected: ${args[1]}")
            }
        }
    },
    MOVX {  // 0xe0/0xe2/0xe3 a,@dptr/@r0/@r1 - 0xf0/0xf2/0xf3 @dptr/@r0/@r1,a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            when (val dst = args[0]) {
                ArgSpecial.A -> when (args[1]) {
                    ArgSpecial.AT_DPTR -> out.addByte(0xE0)
                    ArgSpecial.AT_R0 -> out.addByte(0xE2)
                    ArgSpecial.AT_R1 -> out.addByte(0xE3)
                    else -> throw AsmCompileException("@DPTR, @R0 or @R1 expected: ${args[1]}")
                }
                ArgSpecial.AT_DPTR -> {
                    checkA(args[1])
                    out.addByte(0xF0)
                }
                ArgSpecial.AT_R0 -> {
                    checkA(args[1])
                    out.addByte(0xF2)
                }
                ArgSpecial.AT_R1 -> {
                    checkA(args[1])
                    out.addByte(0xF3)
                }
                else -> throw AsmCompileException("Wrong destination operand: $dst")
            }
        }
    };

    override fun size(vararg args: AsmArg): Int = 1

    override fun str(vararg args: AsmArg): String {
        val name = this.toString().lowercase()
        if (args.isEmpty()) {
            return name
        }
        return name + "\t" + args.joinToString(", ")
    }

    protected fun compileSimpleCmd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(0, *args)
        out.addByte(code)
    }

    protected fun compileCmdWithA(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        checkA(args[0])
        out.addByte(code)
    }

    protected fun compileCmdWithAB(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        checkAB(args[0])
        out.addByte(code)
    }

    protected fun compileRelCmd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        val rel = checkNumber(args[0], 127, -128)
        out.addByte(code)
        out.addByte(rel and 0xff)
    }

    protected fun compileBitRelCmd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        val bit = checkByte(args[0])
        val rel = checkNumber(args[1], 127, -128)
        out.addByte(code)
        out.addByte(bit)
        out.addByte(rel and 0xff)
    }

    /**
     * LJMP/LCALL: the address is emitted high byte first.
     */
    protected fun compileAbsoluteCmd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        val addr = checkWord(args[0])
        out.addByte(code)
        out.addByte(addr shr 8)
        out.addByte(addr and 0xff)
    }

    /**
     * AJMP/ACALL: bits 10..8 of the address go into bits 7..5 of the opcode.
     * The "destination outside 2k block" check (upper 5 bits of the target must
     * match the upper 5 bits of the instruction address) is the compiler's job,
     * the arch layer does not know the current address.
     */
    protected fun compilePageCmd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        val addr = checkWord(args[0])
        out.addByte(code or ((addr shr 8 and 0x07) shl 5))
        out.addByte(addr and 0xff)
    }

    protected fun compileDirectCmd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        val direct = checkByte(args[0])
        out.addByte(code)
        out.addByte(direct)
    }

    protected fun compileIncDecCmd(base: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        when (val arg = args[0]) {
            ArgSpecial.A -> out.addByte(base)
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val direct = checkByte(arg)
                out.addByte(base + 1)
                out.addByte(direct)
            }
            ArgSpecial.AT_R0 -> out.addByte(base + 2)
            ArgSpecial.AT_R1 -> out.addByte(base + 3)
            is ArgReg -> out.addByte(base + 4 + arg.ordinal)
            else -> throw AsmCompileException("Wrong argument: $arg")
        }
    }

    /**
     * Source operand of A, #data / A, dir / A, @R0 / A, @R1 / A, Rn instructions:
     * the opcode is base, base+1, base+2, base+3, base+4+n respectively.
     */
    protected fun compileASrc(base: Int, out: CompilerOutput, src: AsmArg) {
        when (src) {
            is ArgImm -> emitImm(base, src, out)
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> emitDirect(base + 1, src, out)
            ArgSpecial.AT_R0 -> out.addByte(base + 2)
            ArgSpecial.AT_R1 -> out.addByte(base + 3)
            is ArgReg -> out.addByte(base + 4 + src.ordinal)
            else -> throw AsmCompileException("Wrong source operand: $src")
        }
    }

    /**
     * ORL/ANL: dir, A / dir, #data / A, src (base+2 family) with C, bit / C, /bit.
     */
    protected fun compileLogicCmd(base: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        when (val dst = args[0]) {
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> when (val src = args[1]) {
                ArgSpecial.A -> {
                    val direct = checkByte(dst)
                    out.addByte(base)
                    out.addByte(direct)
                }
                is ArgImm -> emitImm(base + 1, src, out)
                else -> throw AsmCompileException("A or immediate expected: $src")
            }
            ArgSpecial.A -> compileASrc(base + 2, out, args[1])
            else -> throw AsmCompileException("Direct or A expected: $dst")
        }
    }

    protected fun compileBitOrNegBit(bitOp: Int, slashOp: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        if (args[0] != ArgSpecial.C) {
            throw AsmCompileException("C expected: ${args[0]}")
        }
        when (val src = args[1]) {
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val bit = checkByte(src)
                out.addByte(bitOp)
                out.addByte(bit)
            }
            is ArgSlashBit -> {
                checkRange(src.value, 0, 255)
                out.addByte(slashOp)
                out.addByte(src.value)
            }
            else -> throw AsmCompileException("Bit expected: $src")
        }
    }

    protected fun emitImm(op: Int, arg: AsmArg, out: CompilerOutput) {
        val value = checkImm(arg, 255, -128)
        out.addByte(op)
        out.addByte(value and 0xff)
    }

    protected fun emitDirect(op: Int, arg: AsmArg, out: CompilerOutput) {
        val direct = checkByte(arg)
        out.addByte(op)
        out.addByte(direct)
    }

    protected fun checkA(arg: AsmArg) {
        if (arg != ArgSpecial.A) {
            throw AsmCompileException("A expected: $arg")
        }
    }

    protected fun checkAB(arg: AsmArg) {
        if (arg != ArgSpecial.AB) {
            throw AsmCompileException("AB expected: $arg")
        }
    }

    protected fun checkImm(arg: AsmArg, max: Int, min: Int = 0): Int {
        val value = when (arg) {
            is ArgImm -> arg.value
            else -> throw AsmCompileException("Immediate expected: $arg")
        }
        checkRange(value, min, max)
        return value
    }

    protected fun isDirectArg(arg: AsmArg): Boolean =
        arg is ArgNumber || arg is ArgLabel || arg is DeferredNumberArg

    companion object {
        private val map: Map<String, I8051Cmd> = buildMap()

        private fun buildMap(): Map<String, I8051Cmd> {
            val map = mutableMapOf<String, I8051Cmd>()
            for (v in I8051Cmd.entries) {
                map[v.name.lowercase()] = v
            }
            return map.toMap()
        }

        fun getByName(name: String): I8051Cmd? {
            return map[name.lowercase()]
        }
    }
}