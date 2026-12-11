package ru.trolsoft.therat.arch.z80

import ru.trolsoft.therat.arch.*

/**
 * 8-bit register. [HL] is the `(HL)` memory operand (register field 6),
 * [IXH], [IXL], [IYH], [IYL] are the halves of the index registers.
 */
enum class ArgReg : AsmArg {
    B, C, D, E, H, L, HL, A, IXH, IXL, IYH, IYL;

    val isIndexHalf: Boolean
        get() = this == IXH || this == IXL || this == IYH || this == IYL

    /**
     * 8-bit register field (0..7). Plain registers use their usual code
     * (B=0 .. L=5, (HL)=6, A=7); index halves use 4 for the high half and 5
     * for the low half, like the `dd/fd` prefixed forms of the 8-bit registers.
     */
    val field: Int
        get() = when (this) {
            B -> 0
            C -> 1
            D -> 2
            E -> 3
            H -> 4
            L -> 5
            HL -> 6
            A -> 7
            IXH, IYH -> 4
            IXL, IYL -> 5
        }

    /** 0x08 for the low halves ([IXL], [IYL]), 0 otherwise; used by INC/DEC. */
    val halfBit: Int
        get() = if (this == IXL || this == IYL) 0x08 else 0x00

    /** 0xdd/0xfd prefix belonging to this index half. */
    val prefix: Int
        get() = if (this == IYH || this == IYL) 0xFD else 0xDD

    companion object {
        fun fromStr(s: String): ArgReg? =
            try {
                ArgReg.valueOf(s.uppercase())
            } catch (_: Exception) {
                null
            }
    }
}

/**
 * 16-bit register pairs. [AF] is only valid for PUSH/POP and `ex af, af'`,
 * [IX] and [IY] are the index registers.
 */
enum class ArgRegPair : AsmArg {
    BC, DE, HL, SP, AF, IX, IY;

    /** Pair code for 16-bit arithmetic (ADD/ADC/SBC/INC/DEC): BC=0 .. SP=3. */
    val arithCode: Int
        get() = when (this) {
            BC -> 0
            DE -> 1
            HL -> 2
            SP -> 3
            else -> errorRegisterPairExpected(this)
        }

    /** Pair code for PUSH/POP: BC=0, DE=1, HL=2, AF=3. */
    val pushCode: Int
        get() = when (this) {
            BC -> 0
            DE -> 1
            HL -> 2
            AF -> 3
            else -> errorRegisterPairExpected(this)
        }

    /** 0xdd/0xfd prefix for [IX]/[IY], 0 for the plain pairs. */
    val prefix: Int
        get() = when (this) {
            IX -> 0xDD
            IY -> 0xFD
            else -> 0x00
        }

    companion object {
        fun fromStr(s: String): ArgRegPair? =
            try {
                ArgRegPair.valueOf(s.uppercase())
            } catch (_: Exception) {
                null
            }
    }
}

/** Condition codes for JP, JR, CALL and RET. */
enum class ArgCond : AsmArg {
    NZ, Z, NC, C, PO, PE, P, M;

    val code: Int
        get() = ordinal

    companion object {
        fun fromStr(s: String): ArgCond? =
            try {
                ArgCond.valueOf(s.uppercase())
            } catch (_: Exception) {
                null
            }
    }
}

/** Special registers I and R, used by `ld i, a` / `ld a, i` and friends. */
enum class ArgIR : AsmArg {
    I, R;

    companion object {
        fun fromStr(s: String): ArgIR? =
            try {
                ArgIR.valueOf(s.uppercase())
            } catch (_: Exception) {
                null
            }
    }
}

/** Indexed memory operand `(ix+offset)`. */
class ArgOffIX(val offset: Int) : AsmArg {
    override fun toString(): String = "(ix+$offset)"
}

/** Indexed memory operand `(iy+offset)`. */
class ArgOffIY(val offset: Int) : AsmArg {
    override fun toString(): String = "(iy+$offset)"
}

object ArgPortC : AsmArg {
    override fun toString(): String = "(c)"
}

object ArgAfPrime : AsmArg {
    override fun toString(): String = "af'"
}

class ArgIndirect(val value: Int) : AsmArg {
    override fun toString(): String = "($value)"
}

enum class Z80Cmd : AsmCmd {
    NOP {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x00, out, *args)
    },
    HALT {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x76, out, *args)
    },
    CCF {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x3F, out, *args)
    },
    SCF {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x37, out, *args)
    },
    DAA {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x27, out, *args)
    },
    CPL {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x2F, out, *args)
    },
    DI {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0xF3, out, *args)
    },
    EI {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0xFB, out, *args)
    },
    EXX {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0xD9, out, *args)
    },
    RLCA {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x07, out, *args)
    },
    RRCA {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x0F, out, *args)
    },
    RLA {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x17, out, *args)
    },
    RRA {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimple(0x1F, out, *args)
    },

    NEG {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xED44, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    RLD {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xED6F, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    RRD {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xED67, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    RETI {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xED4D, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    RETN {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xED45, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },

    // Block transfer and search instructions
    LDI {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDA0, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    LDIR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDB0, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    LDD {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDA8, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    LDDR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDB8, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    CPI {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDA1, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    CPIR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDB1, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    CPD {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDA9, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    CPDR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDB9, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    INI {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDA2, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    INIR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDB2, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    IND {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDAA, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    INDR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDBA, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    OUTI {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDA3, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    OTIR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDB3, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    OUTD {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDAB, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    OTDR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileEd(0xEDBB, out, *args)
        override fun size(vararg args: AsmArg): Int = 2
    },
    IM {
        // im 0/1/2: ed 46 / ed 56 / ed 5e
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            val mode = checkNumber(args[0], 2)
            out.addByte(0xED)
            out.addByte(when (mode) {
                0 -> 0x46
                1 -> 0x56
                else -> 0x5E
            })
        }
        override fun size(vararg args: AsmArg): Int = 2
    },
    RST {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            val addr = checkNumber(args[0], 0x38)
            if (addr % 8 != 0) {
                throw AsmCompileException("Illegal restart address: $addr")
            }
            out.addByte(0xC7 + addr)
        }
    },
    DJNZ {
        // djnz rel: 10 e
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            val rel = checkNumber(args[0], 127, -128)
            out.addByte(0x10)
            out.addByte(rel and 0xff)
        }
        override fun size(vararg args: AsmArg): Int = 2
    },
    JR {
        // jr rel / jr cc, rel: 18 e / 20+cc*8 e (cc is NZ, Z, NC or C only)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            val (code, rel) = relBranch(args)
            out.addByte(code)
            out.addByte(rel and 0xff)
        }
        override fun size(vararg args: AsmArg): Int = 2
    },
    JP {
        // jp nn / jp cc, nn / jp (hl) / jp (ix) / jp (iy)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            when (val arg = args.getOrNull(0)) {
                null -> throw AsmCompileException("Argument expected")
                is ArgRegPair -> {
                    checkArgsSize(1, *args)
                    when (arg) {
                        ArgRegPair.HL -> out.addByte(0xE9)
                        ArgRegPair.IX -> emitPrefix16(arg.prefix, 0xE9, out)
                        ArgRegPair.IY -> emitPrefix16(arg.prefix, 0xE9, out)
                        else -> errorWrongOperand(arg)
                    }
                }
                is ArgCond -> {
                    checkArgsSize(2, *args)
                    out.addByte(0xC2 + arg.code * 8)
                    out.addWord(checkWord(args[1]))
                }
                else -> {
                    checkArgsSize(1, *args)
                    out.addByte(0xC3)
                    out.addWord(checkWord(arg))
                }
            }
        }
        override fun size(vararg args: AsmArg): Int =
            when (args.getOrNull(0)) {
                ArgRegPair.HL -> 1
                ArgRegPair.IX, ArgRegPair.IY -> 2
                else -> 3
            }
    },
    CALL {
        // call nn / call cc, nn
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            val cond = args.getOrNull(0) as? ArgCond
            if (cond != null) {
                checkArgsSize(2, *args)
                out.addByte(0xC4 + cond.code * 8)
                out.addWord(checkWord(args[1]))
            } else {
                checkArgsSize(1, *args)
                out.addByte(0xCD)
                out.addWord(checkWord(args[0]))
            }
        }
        override fun size(vararg args: AsmArg): Int = 3
    },
    RET {
        // ret / ret cc
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            if (args.isEmpty()) {
                out.addByte(0xC9)
            } else {
                checkArgsSize(1, *args)
                val cond = args[0] as? ArgCond
                    ?: throw AsmCompileException("Condition expected: ${args[0]}")
                out.addByte(0xC0 + cond.code * 8)
            }
        }
    },
    ADD {
        // add a, r / add a, n / add a, (ix+d) / add hl, rr / add ix, rr / add iy, rr
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0x80, 0x09, false, true, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0x80, 0x09, false, true, *args).size
    },
    ADC {
        // adc a, r / adc a, n / adc a, (ix+d) / adc hl, rr
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0x88, 0x4A, true, true, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0x88, 0x4A, true, true, *args).size
    },
    SUB {
        // sub r / sub n / sub (ix+d)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0x90, 0, false, false, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0x90, 0, false, false, *args).size
    },
    SBC {
        // sbc a, r / sbc a, n / sbc a, (ix+d) / sbc hl, rr
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0x98, 0x42, true, true, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0x98, 0x42, true, true, *args).size
    },
    AND {
        // and r / and n / and (ix+d)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0xA0, 0, false, false, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0xA0, 0, false, false, *args).size
    },
    XOR {
        // xor r / xor n / xor (ix+d)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0xA8, 0, false, false, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0xA8, 0, false, false, *args).size
    },
    OR {
        // or r / or n / or (ix+d)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0xB0, 0, false, false, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0xB0, 0, false, false, *args).size
    },
    CP {
        // cp r / cp n / cp (ix+d)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(aluBytes(0xB8, 0, false, false, *args), out)
        override fun size(vararg args: AsmArg): Int =
            aluBytes(0xB8, 0, false, false, *args).size
    },
    INC {
        // inc r / inc (hl) / inc ixh / inc (ix+d) / inc ix / inc rr
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(incDecBytes(0x04, 0x03, *args), out)
        override fun size(vararg args: AsmArg): Int =
            incDecBytes(0x04, 0x03, *args).size
    },
    DEC {
        // dec r / dec (hl) / dec ixh / dec (ix+d) / dec ix / dec rr
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(incDecBytes(0x05, 0x0B, *args), out)
        override fun size(vararg args: AsmArg): Int =
            incDecBytes(0x05, 0x0B, *args).size
    },

    RLC {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(cbBytes(0x00, *args), out)
        override fun size(vararg args: AsmArg): Int =
            cbBytes(0x00, *args).size
    },
    RRC {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(cbBytes(0x08, *args), out)
        override fun size(vararg args: AsmArg): Int =
            cbBytes(0x08, *args).size
    },
    RL {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(cbBytes(0x10, *args), out)
        override fun size(vararg args: AsmArg): Int =
            cbBytes(0x10, *args).size
    },
    RR {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(cbBytes(0x18, *args), out)
        override fun size(vararg args: AsmArg): Int =
            cbBytes(0x18, *args).size
    },
    SLA {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(cbBytes(0x20, *args), out)
        override fun size(vararg args: AsmArg): Int = cbBytes(0x20, *args).size
    },
    SRA {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) = emit(
            cbBytes(0x28, *args), out)
        override fun size(vararg args: AsmArg): Int = cbBytes(0x28, *args).size
    },
    SLL {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) = emit(
            cbBytes(0x30, *args), out)
        override fun size(vararg args: AsmArg): Int = cbBytes(0x30, *args).size
    },
    SRL {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) = emit(
            cbBytes(0x38, *args), out)
        override fun size(vararg args: AsmArg): Int = cbBytes(0x38, *args).size
    },

    BIT {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(bitResSetBytes(0x40, *args), out)
        override fun size(vararg args: AsmArg): Int = bitResSetBytes(0x40, *args).size
    },
    RES {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(bitResSetBytes(0x80, *args), out)
        override fun size(vararg args: AsmArg): Int = bitResSetBytes(0x80, *args).size
    },
    SET {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(bitResSetBytes(0xC0, *args), out)
        override fun size(vararg args: AsmArg): Int = bitResSetBytes(0xC0, *args).size
    },
    LD {
        // The most variable instruction: see ldBytes() for all the forms.
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(ldBytes(*args), out)
        override fun size(vararg args: AsmArg): Int = ldBytes(*args).size
    },
    EX {
        // ex de, hl / ex af, af' / ex (sp), hl / ex (sp), ix / ex (sp), iy
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            when (args.size) {
                1 -> {
                    // A single pair means the `ex (sp), pair` form.
                    val pair = expectPair(args[0])
                    when (pair) {
                        ArgRegPair.HL -> out.addByte(0xE3)
                        ArgRegPair.IX -> emitPrefix16(pair.prefix, 0xE3, out)
                        ArgRegPair.IY -> emitPrefix16(pair.prefix, 0xE3, out)
                        else -> errorWrongOperand(pair)
                    }
                }
                2 -> when {
                    args[0] == ArgRegPair.DE && args[1] == ArgRegPair.HL -> out.addByte(0xEB)
                    args[0] == ArgRegPair.AF && args[1] == ArgAfPrime -> out.addByte(0x08)
                    else -> errorWrongOperands(*args)
                }
                else -> checkArgsSize(2, *args)
            }
        }
        override fun size(vararg args: AsmArg): Int =
            // Only `ex (sp), ix` / `ex (sp), iy` need the dd/fd prefix.
            if (args.size == 1 && (args[0] == ArgRegPair.IX || args[0] == ArgRegPair.IY)) 2 else 1
    },
    PUSH {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(pushPopBytes(0xC5, *args), out)
        override fun size(vararg args: AsmArg): Int = pushPopBytes(0xC5, *args).size
    },
    POP {
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            emit(pushPopBytes(0xC1, *args), out)
        override fun size(vararg args: AsmArg): Int = pushPopBytes(0xC1, *args).size
    },
    IN {
        // in r, (c) / in a, (n)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            val dst = expectReg(args[0])
            when (val src = args[1]) {
                ArgPortC -> {
                    if (dst.field == 6) errorWrongOperand(dst)
                    out.addByte(0xED)
                    out.addByte(0x40 + dst.field * 8)
                }
                is ArgNumber -> {
                    if (dst != ArgReg.A) errorRegisterExpected(ArgReg.A)
                    out.addByte(0xDB)
                    out.addByte(checkByte(src))
                }
                else -> errorWrongOperand(src)
            }
        }
        override fun size(vararg args: AsmArg): Int = 2
    },
    OUT {
        // out (c), r / out (c), 0 / out (n), a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            when (val dst = args[0]) {
                ArgPortC -> when (val src = args[1]) {
                    is ArgReg -> {
                        if (src.isIndexHalf || src.field == 6) {
                            errorWrongOperand(src)
                        }
                        out.addByte(0xED)
                        out.addByte(0x41 + src.field * 8)
                    }
                    is ArgNumber -> {
                        if (checkByte(src) != 0) {
                            errorWrongOperand(src)
                        }
                        out.addByte(0xED)
                        out.addByte(0x71)
                    }
                    else -> errorWrongOperand(src)
                }
                is ArgNumber -> {
                    if (args[1] != ArgReg.A) {
                        errorRegisterExpected(ArgReg.A)
                    }
                    out.addByte(0xD3)
                    out.addByte(checkByte(dst))
                }
                else -> errorWrongOperand(dst)
            }
        }
        override fun size(vararg args: AsmArg): Int = 2
    };
    override fun size(vararg args: AsmArg): Int = 1

    override fun str(vararg args: AsmArg): String {
        val name = this.toString().lowercase()
        if (args.isEmpty()) {
            return name
        }
        return "$name\t${args.joinToString(", ")}"
    }

    protected fun compileSimple(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(0, *args)
        out.addByte(code)
    }

    protected fun compileEd(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(0, *args)
        out.addByte(code shr 8)
        out.addByte(code and 0xff)
    }

    protected fun emit(bytes: List<Int>, out: CompilerOutput) {
        for (b in bytes) {
            out.addByte(b)
        }
    }

    protected fun emitPrefix16(prefix: Int, code: Int, out: CompilerOutput) {
        out.addByte(prefix)
        out.addByte(code)
    }

    protected fun expectReg(arg: AsmArg): ArgReg =
        arg as? ArgReg ?: errorRegisterExpected(arg)

    protected fun expectPair(arg: AsmArg): ArgRegPair =
        arg as? ArgRegPair ?: errorRegisterPairExpected(arg)

    /** Validates a (ix+d)/(iy+d) displacement (-128..127) and returns it as a byte. */
    protected fun checkOffset(arg: AsmArg): Int {
        val offset = when (arg) {
            is ArgOffIX -> arg.offset
            is ArgOffIY -> arg.offset
            else -> throw AsmCompileException("Offset expected: $arg")
        }
        checkRange(offset, -128, 127)
        return offset and 0xff
    }

    private fun checkAddress(value: Int): Int {
        checkRange(value, 0, 0xffff)
        return value
    }

    /** A 16-bit value as two bytes, least significant first (like addWord). */
    private fun wordBytes(value: Int): List<Int> =
        listOf(value and 0xff, (value shr 8) and 0xff)

    /** `jr rel` / `jr cc, rel`: opcode and the relative offset byte. */
    protected fun relBranch(args: Array<out AsmArg>): Pair<Int, Int> {
        val cond = args.getOrNull(0) as? ArgCond
        return if (cond != null) {
            checkArgsSize(2, *args)
            val code = when (cond) {
                ArgCond.NZ, ArgCond.Z, ArgCond.NC, ArgCond.C -> 0x20 + cond.code * 8
                else -> throw AsmCompileException("Condition expected: NZ, Z, NC or C")
            }
            code to checkNumber(args[1], 127, -128)
        } else {
            checkArgsSize(1, *args)
            0x18 to checkNumber(args[0], 127, -128)
        }
    }

    protected fun aluBytes(base: Int, hl16: Int, ed: Boolean, explicitA: Boolean, vararg args: AsmArg): List<Int> {
        if (explicitA) {
            checkArgsSize(2, *args)
            val dst = args[0]
            if (dst is ArgRegPair) {
                return alu16Bytes(dst, args[1], hl16, ed)
            }
            if (dst != ArgReg.A) errorRegisterExpected(ArgReg.A)
            return aluSrc8Bytes(base, args[1])
        }
        checkArgsSize(1, *args)
        return aluSrc8Bytes(base, args[0])
    }

    /** `add hl, rr` / `adc hl, rr` / `sbc hl, rr` / `add ix, rr` / `add iy, rr`. */
    private fun alu16Bytes(dst: ArgRegPair, src: AsmArg, hl16: Int, ed: Boolean): List<Int> {
        val code = when (src) {
            is ArgRegPair -> when (src) {
                ArgRegPair.BC, ArgRegPair.DE, ArgRegPair.HL, ArgRegPair.SP -> src.arithCode
                // add ix, ix / add iy, iy assemble as add ix, hl
                ArgRegPair.IX, ArgRegPair.IY ->
                    if (src == dst) ArgRegPair.HL.arithCode
                    else errorWrongOperand(src)
                ArgRegPair.AF -> errorWrongOperand(src)
            }
            else -> errorRegisterPairExpected(src)
        }
        return when (dst) {
            ArgRegPair.IX, ArgRegPair.IY -> {
                // Only ADD has the index register forms.
                if (ed) errorWrongOperands(dst, src)
                listOf(dst.prefix, 0x09 + code * 0x10)
            }
            ArgRegPair.HL -> {
                if (ed) listOf(0xED, hl16 + code * 0x10) else listOf(hl16 + code * 0x10)
            }
            else -> errorWrongOperands(dst, src)
        }
    }

    /** The 8-bit source form of an ALU instruction. */
    private fun aluSrc8Bytes(base: Int, src: AsmArg): List<Int> = when (src) {
        is ArgReg ->
            if (src.isIndexHalf) listOf(src.prefix, base + src.field)
            else listOf(base + src.field)
        is ArgNumber -> listOf(base + 0x46, checkByte(src))
        is ArgOffIX -> listOf(0xDD, base + 6, checkOffset(src))
        is ArgOffIY -> listOf(0xFD, base + 6, checkOffset(src))
        else -> errorWrongOperand(src)
    }

    /** INC/DEC: [base] is the 8-bit register form, [base16] the `rr` form. */
    protected fun incDecBytes(base: Int, base16: Int, vararg args: AsmArg): List<Int> {
        checkArgsSize(1, *args)
        return when (val arg = args[0]) {
            is ArgReg ->
                if (arg.isIndexHalf) listOf(arg.prefix, base + 0x20 + arg.halfBit)
                else listOf(base + (arg.field shl 3))
            is ArgOffIX -> listOf(0xDD, base + 0x30, checkOffset(arg))
            is ArgOffIY -> listOf(0xFD, base + 0x30, checkOffset(arg))
            is ArgRegPair -> when (arg) {
                ArgRegPair.IX, ArgRegPair.IY -> listOf(arg.prefix, base16 + 0x20)
                ArgRegPair.BC, ArgRegPair.DE, ArgRegPair.HL, ArgRegPair.SP -> listOf(base16 + arg.arithCode * 0x10)
                ArgRegPair.AF -> errorWrongOperand(arg)
            }
            else -> errorWrongOperand(arg)
        }
    }

    /** RLC/RRC/RL/RR/SLA/SRA/SLL/SRL on a register or (ix+d)/(iy+d). */
    protected fun cbBytes(base: Int, vararg args: AsmArg): List<Int> {
        checkArgsSize(1, *args)
        return when (val arg = args[0]) {
            is ArgReg -> {
                if (arg.isIndexHalf) errorWrongOperand(arg)
                listOf(0xCB, base + arg.field)
            }
            is ArgOffIX -> listOf(0xDD, 0xCB, checkOffset(arg), base + 6)
            is ArgOffIY -> listOf(0xFD, 0xCB, checkOffset(arg), base + 6)
            else -> errorWrongOperand(arg)
        }
    }

    /** BIT/RES/SET: bit number plus a register or (ix+d)/(iy+d) operand. */
    protected fun bitResSetBytes(base: Int, vararg args: AsmArg): List<Int> {
        checkArgsSize(2, *args)
        val bit = checkNumber(args[0], 7)
        return when (val src = args[1]) {
            is ArgReg -> {
                if (src.isIndexHalf) errorWrongOperand(src)
                listOf(0xCB, base + bit * 8 + src.field)
            }
            is ArgOffIX -> listOf(0xDD, 0xCB, checkOffset(src), base + bit * 8 + 6)
            is ArgOffIY -> listOf(0xFD, 0xCB, checkOffset(src), base + bit * 8 + 6)
            else -> errorWrongOperand(src)
        }
    }

    /** PUSH/POP on a register pair; IX/IY get the dd/fd prefix. */
    protected fun pushPopBytes(base: Int, vararg args: AsmArg): List<Int> {
        checkArgsSize(1, *args)
        return when (val pair = expectPair(args[0])) {
            ArgRegPair.BC, ArgRegPair.DE, ArgRegPair.HL, ArgRegPair.AF -> listOf(base + pair.pushCode * 0x10)
            ArgRegPair.IX, ArgRegPair.IY -> listOf(pair.prefix, base + 0x20)
            ArgRegPair.SP -> errorUnexpectedPair(pair)
        }
    }

    protected fun ldBytes(vararg args: AsmArg): List<Int> {
        checkArgsSize(2, *args)
        val dst = args[0]
        val src = args[1]

        if (dst is ArgReg && src is ArgReg) {
            if (src.isIndexHalf) return ldRegIndexHalfBytes(dst, src)
            if (dst.isIndexHalf) errorWrongOperand(dst)
            if (dst == ArgReg.HL && src == ArgReg.HL) {
                throw AsmCompileException("Invalid operands: ld (hl), (hl)")
            }
            return listOf(0x40 + (dst.field shl 3) + src.field)
        }
        if (dst is ArgIR) {
            if (src != ArgReg.A) errorRegisterExpected(ArgReg.A)
            return listOf(0xED, 0x47 + dst.ordinal * 8)
        }
        if (dst == ArgReg.A && src is ArgIR) {
            return listOf(0xED, 0x57 + src.ordinal * 8)
        }
        if (dst is ArgReg && src is ArgNumber) {
            if (dst.isIndexHalf) errorWrongOperand(dst)
            return if (dst == ArgReg.HL) {
                listOf(0x36, checkByte(src))
            } else {
                listOf(0x06 + (dst.field shl 3), checkByte(src))
            }
        }
        if (dst is ArgReg && (src is ArgOffIX || src is ArgOffIY)) {
            if (dst.isIndexHalf) errorWrongOperand(dst)
            val prefix = if (src is ArgOffIX) 0xDD else 0xFD
            return listOf(prefix, 0x40 + (dst.field shl 3) + 6, checkOffset(src))
        }
        if ((dst is ArgOffIX || dst is ArgOffIY) && src is ArgReg) {
            if (src.isIndexHalf || src == ArgReg.HL) {
                errorWrongOperand(src)
            }
            val prefix = if (dst is ArgOffIX) 0xDD else 0xFD
            return listOf(prefix, 0x70 + src.field, checkOffset(dst))
        }
        if ((dst is ArgOffIX || dst is ArgOffIY) && src is ArgNumber) {
            val prefix = if (dst is ArgOffIX) 0xDD else 0xFD
            return listOf(prefix, 0x36, checkOffset(dst), checkByte(src))
        }
        if (dst == ArgReg.A && src is ArgRegPair) {
            return when (src) {
                ArgRegPair.BC -> listOf(0x0A)
                ArgRegPair.DE -> listOf(0x1A)
                else -> errorWrongOperand(src)
            }
        }
        if (dst is ArgRegPair && src == ArgReg.A) {
            return when (dst) {
                ArgRegPair.BC -> listOf(0x02)
                ArgRegPair.DE -> listOf(0x12)
                else -> errorWrongOperand(dst)
            }
        }
        if (dst == ArgRegPair.SP && src is ArgRegPair) {
            return when (src) {
                ArgRegPair.HL -> listOf(0xF9)
                ArgRegPair.IX -> listOf(0xDD, 0xF9)
                ArgRegPair.IY -> listOf(0xFD, 0xF9)
                else -> errorWrongOperand(src)
            }
        }
        if (dst is ArgRegPair && src is ArgNumber) {
            val nn = wordBytes(checkWord(src))
            return when (dst) {
                ArgRegPair.BC -> listOf(0x01) + nn
                ArgRegPair.DE -> listOf(0x11) + nn
                ArgRegPair.HL -> listOf(0x21) + nn
                ArgRegPair.SP -> listOf(0x31) + nn
                ArgRegPair.IX -> listOf(0xDD, 0x21) + nn
                ArgRegPair.IY -> listOf(0xFD, 0x21) + nn
                ArgRegPair.AF -> errorUnexpectedPair(dst)
            }
        }
        if (dst is ArgIndirect) {
            val nn = wordBytes(checkAddress(dst.value))
            if (src == ArgReg.A) return listOf(0x32) + nn
            if (src is ArgRegPair) {
                return when (src) {
                    ArgRegPair.BC -> listOf(0xED, 0x43) + nn
                    ArgRegPair.DE -> listOf(0xED, 0x53) + nn
                    ArgRegPair.HL -> listOf(0x22) + nn
                    ArgRegPair.SP -> listOf(0xED, 0x73) + nn
                    ArgRegPair.IX -> listOf(0xDD, 0x22) + nn
                    ArgRegPair.IY -> listOf(0xFD, 0x22) + nn
                    ArgRegPair.AF -> errorUnexpectedPair(src)
                }
            }
            errorWrongOperand(src)
        }
        if (dst == ArgReg.A && src is ArgIndirect) {
            return listOf(0x3A) + wordBytes(checkAddress(src.value))
        }
        if (dst is ArgRegPair && src is ArgIndirect) {
            val nn = wordBytes(checkAddress(src.value))
            return when (dst) {
                ArgRegPair.BC -> listOf(0xED, 0x4B) + nn
                ArgRegPair.DE -> listOf(0xED, 0x5B) + nn
                ArgRegPair.HL -> listOf(0x2A) + nn
                ArgRegPair.SP -> listOf(0xED, 0x7B) + nn
                ArgRegPair.IX -> listOf(0xDD, 0x2A) + nn
                ArgRegPair.IY -> listOf(0xFD, 0x2A) + nn
                ArgRegPair.AF -> errorUnexpectedPair(dst)
            }
        }
        errorWrongOperands(dst, src)
    }

    /** `ld r, ixh` / `ld r, iyl` and friends. */
    private fun ldRegIndexHalfBytes(dst: ArgReg, src: ArgReg): List<Int> {
        if (dst.isIndexHalf || dst == ArgReg.HL) errorWrongOperand(dst)
        return listOf(src.prefix, 0x40 + (dst.field shl 3) + src.field)
    }

    companion object {
        private val map: Map<String, Z80Cmd> = buildMap()

        private fun buildMap(): Map<String, Z80Cmd> {
            val map = mutableMapOf<String, Z80Cmd>()
            for (v in Z80Cmd.entries) {
                map[v.name.lowercase()] = v
            }
            return map.toMap()
        }

        fun getByName(name: String): Z80Cmd? {
            return map[name.lowercase()]
        }
    }
}

private fun errorWrongOperand(arg: Any?): Nothing =
    throw AsmCompileException("Wrong operand: $arg")

private fun errorWrongOperands(vararg args: Any?): Nothing =
    throw AsmCompileException("Wrong operands: ${args.joinToString()}")

private fun errorRegisterExpected(arg: Any?): Nothing =
    throw AsmCompileException("Register expected: $arg")

private fun errorRegisterPairExpected(arg: Any?): Nothing =
    throw AsmCompileException("Register pair expected: $arg")

private fun errorUnexpectedPair(pair: ArgRegPair): Nothing =
    throw AsmCompileException("Unexpected pair: $pair")