package ru.trolsoft.therat.arch.stm8

import ru.trolsoft.therat.arch.*

/**
 * STM8 CPU registers. A, X, Y are the core registers; X/Y can be used as halves
 * (XH/XL, YH/YL) by EXG/LD; CC is the condition code register, SP the stack pointer.
 */
enum class ArgReg : AsmArg {
    A, X, Y, XL, YL, XH, YH, CC, SP;

    override fun toString(): String = name.lowercase()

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
 * Immediate operand (`#value`). Plain addresses/direct operands are passed as regular
 * [ArgNumber] / [ArgLabel] / [DeferredNumberArg] values; their encoded width (8/16/24 bit)
 * is chosen from the value range the same way naken_asm's `get_num` does.
 */
class ArgImm(val value: Int) : AsmArg {
    override fun toString(): String = "#$value"
}

/** `(X)` and `(Y)` — indirect through an index register, no offset. */
object ArgAtX : AsmArg {
    override fun toString(): String = "(x)"
}

object ArgAtY : AsmArg {
    override fun toString(): String = "(y)"
}

/** `(offset,X)` / `(offset,Y)` — indexed addressing. Width follows the offset range. */
class ArgOffX(val offset: Int) : AsmArg {
    override fun toString(): String = "($offset,x)"
}

class ArgOffY(val offset: Int) : AsmArg {
    override fun toString(): String = "($offset,y)"
}

/** `(offset,SP)` — stack indexed, 8-bit offset only. */
class ArgOffSp(val offset: Int) : AsmArg {
    override fun toString(): String = "($offset,sp)"
}

/** `[address]` / `[address.w]` — indirect memory operand. Width follows the address range. */
class ArgIndirect(val address: Int) : AsmArg {
    override fun toString(): String = "[$address]"
}

/** `[address.e]` — far indirect memory operand, 16-bit address. */
class ArgIndirectFar(val address: Int) : AsmArg {
    override fun toString(): String = "[$address.e]"
}

/** `([address],X)` / `([address.e],X)` — indirect through a pointer loaded for X. */
class ArgIndirectX(val address: Int, val far: Boolean = false) : AsmArg {
    override fun toString(): String = if (far) "([$address.e],x)" else "([$address],x)"
}

/** `([address],Y)` / `([address.e],Y)` — indirect through a pointer loaded for Y. */
class ArgIndirectY(val address: Int, val far: Boolean = false) : AsmArg {
    override fun toString(): String = if (far) "([$address.e],y)" else "([$address],y)"
}

/**
 * STM8 (STM8/ST7) instruction set, encoded the same way naken_asm does
 * (see table/stm8.cpp). Polymorphic mnemonics (ADC, LD, LDW, MOV, ...) dispatch on the
 * runtime argument types; plain numeric operands get an 8/16/24-bit encoding chosen by
 * their value range.
 *
 * Jump/call targets are absolute addresses resolved by the compiler through an
 * [ArgLabel] resolver; relative operands (JRA, JRxx, CALLR, BTJT, BTJF) must be resolved
 * to signed offsets in -128..127 (target - address of the next instruction).
 */
enum class STM8Cmd : AsmCmd {
    ADC {  // op A, src — base 0xa9
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xa9, 0x19, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
        }
    },
    ADD {  // op A, src — base 0xab
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xab, 0x1b, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
        }
    },
    ADDW {  // addw X/Y/SP, src
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            compileAddSubW(0x1c, 0xbb, 0xfb, 0xa9, 0xb9, 0xf9, 0x5b, out, *args)
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return addSubWSize(*args)
        }
    },
    AND {  // op A, src — base 0xa4
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xa4, 0x14, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
        }
    },
    BCCM {  // bccm $addr16, #bit — 0x90 prefix, base opcode 0x11
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitOp(0x90, 0x11, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return 4
        }
    },
    BCP {  // op A, src — base 0xa5
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xa5, 0x15, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
        }
    },
    BCPL {  // bcpl $addr16, #bit — 0x90 prefix, base opcode 0x10
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitOp(0x90, 0x10, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return 4
        }
    },
    BREAK {  // 0x8b
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x8b, out, *args)
    },
    BRES {  // bres $addr16, #bit — 0x72 prefix, base opcode 0x11
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitOp(0x72, 0x11, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return 4
        }
    },
    BSET {  // bset $addr16, #bit — 0x72 prefix, base opcode 0x10
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitOp(0x72, 0x10, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return 4
        }
    },
    BTJF {  // btjf $addr16, #bit, rel — 0x72 prefix, base opcode 0x01
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitTest(0x01, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(3, *args)
            return 5
        }
    },
    BTJT {  // btjt $addr16, #bit, rel — 0x72 prefix, base opcode 0x00
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileBitTest(0x00, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(3, *args)
            return 5
        }
    },
    CALL {  // call addr16 / (X) / (n,X) / ... — base 0xcd
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileJumpCallSrc(0xcd, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return jumpCallSrcSize(args[0])
        }
    },
    CALLF {  // callf $addr24 / [$addr.e]
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            when (val arg = args[0]) {
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val addr = checkNumber(arg, 0xffffff, -8388608)
                    out.addByte(0x8d)
                    emitNum24(out, addr)
                }

                is ArgIndirectFar -> {
                    val addr = checkFarAddress(arg.address)
                    out.addByte(0x92)
                    out.addByte(0x8d)
                    emitNum16(out, addr)
                }

                else -> throw AsmCompileException("24-bit address or [addr.e] expected: $arg")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 4
        }
    },
    CALLR {  // callr rel — 0xad
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0xad, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    CCF {  // 0x8c
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x8c, out, *args)
    },
    CLR {  // op dst — base (A) 0x4f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x4f, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    CLRW {  // clrw X/Y — 0x5f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x5f, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    CP {  // op A, src — base 0xa1
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xa1, 0x11, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
        }
    },
    CPW {  // cpw X/Y, src
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            compileCpw(out, *args)
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return cpwSize(args[0], args[1])
        }
    },
    CPL {  // op dst — base (A) 0x43
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x43, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    CPLW {  // cplw X/Y — 0x53
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x53, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    DEC {  // op dst — base (A) 0x4a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x4a, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    DECW {  // decw X/Y — 0x5a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x5a, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    DIV {  // div X/Y, A
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRegA(0x62, out, *args)

        override fun size(vararg args: AsmArg): Int = regASize(*args)
    },
    DIVW {  // divw X, Y — 0x65
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileXY(0x65, out, *args)
    },
    EXG {  // exg A, XL/YL/$addr16
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            when (val src = args[1]) {
                ArgReg.XL -> out.addByte(0x41)
                ArgReg.YL -> out.addByte(0x61)
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val addr = checkNumber(src, 0xffff, -32768)
                    out.addByte(0x31)
                    emitNum16(out, addr)
                }

                else -> throw AsmCompileException("XL, YL or address expected: $src")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return if (isPlainNumber(args[1])) 3 else 1
        }
    },
    EXGW {  // exgw X, Y — 0x51
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileXY(0x51, out, *args)
    },
    HALT {  // 0x8e
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x8e, out, *args)
    },
    INC {  // op dst — base (A) 0x4c
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x4c, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    INCW {  // incw X/Y — 0x5c
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x5c, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    INT {  // int $addr24 — 0x82
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            val addr = checkNumber(args[0], 0xffffff, -8388608)
            out.addByte(0x82)
            emitNum24(out, addr)
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 4
        }
    },
    IRET {  // 0x80
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x80, out, *args)
    },
    JP {  // jp addr16 / (X) / (n,X) / ... — base 0xcc
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileJumpCallSrc(0xcc, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return jumpCallSrcSize(args[0])
        }
    },
    JPF {  // jpf $addr24 / [$addr.e]
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            when (val arg = args[0]) {
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val addr = checkNumber(arg, 0xffffff, -8388608)
                    out.addByte(0xac)
                    emitNum24(out, addr)
                }

                is ArgIndirectFar -> {
                    val addr = checkFarAddress(arg.address)
                    out.addByte(0x92)
                    out.addByte(0xac)
                    emitNum16(out, addr)
                }

                else -> throw AsmCompileException("24-bit address or [addr.e] expected: $arg")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 4
        }
    },
    JRA {  // jra rel — 0x20
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x20, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRC {  // 0x25
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x25, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JREQ {  // 0x27
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x27, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRF {  // 0x21
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x21, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRH {  // 0x90 0x29
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0x90, 0x29, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 3
        }
    },
    JRIH {  // 0x90 0x2f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0x90, 0x2f, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 3
        }
    },
    JRIL {  // 0x90 0x2e
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0x90, 0x2e, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 3
        }
    },
    JRM {  // 0x90 0x2d
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0x90, 0x2d, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 3
        }
    },
    JRMI {  // 0x2b
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x2b, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRNC {  // 0x24
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x24, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRNE {  // 0x26
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x26, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRNH {  // 0x90 0x28
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0x90, 0x28, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 3
        }
    },
    JRNM {  // 0x90 0x2c
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0x90, 0x2c, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 3
        }
    },
    JRNV {  // 0x28
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x28, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRPL {  // 0x2a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x2a, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRSGE {  // 0x2e
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x2e, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRSGT {  // 0x2c
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x2c, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRSLE {  // 0x2d
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x2d, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRSLT {  // 0x2f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x2f, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRT {  // 0x20 (same encoding as jra)
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x20, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRUGE {  // 0x24
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x24, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRUGT {  // 0x22
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x22, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRULE {  // 0x23
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x23, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRULT {  // 0x25
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x25, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    JRV {  // 0x29
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRelJump(0, 0x29, out, *args)

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return 2
        }
    },
    LD {  // ld — polymorphic, see compile()
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            if (dst == ArgReg.A) {
                when (src) {
                    ArgReg.XL -> out.addByte(0x9f)
                    ArgReg.YL -> {
                        out.addByte(0x90)
                        out.addByte(0x9f)
                    }

                    ArgReg.XH -> out.addByte(0x9e)
                    ArgReg.YH -> {
                        out.addByte(0x90)
                        out.addByte(0x9e)
                    }

                    else -> compileAluForm(0xa6, 0x7b, true, out, src)
                }
            } else if (src == ArgReg.A) {
                when (dst) {
                    ArgReg.XL -> out.addByte(0x97)
                    ArgReg.YL -> {
                        out.addByte(0x90)
                        out.addByte(0x97)
                    }

                    ArgReg.XH -> out.addByte(0x95)
                    ArgReg.YH -> {
                        out.addByte(0x90)
                        out.addByte(0x95)
                    }

                    else -> compileAluForm(0xa7, 0x6b, false, out, dst)
                }
            } else {
                throw AsmCompileException("A expected: $dst")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            return when {
                dst == ArgReg.A && src.isHalfReg() -> if (src == ArgReg.YL || src == ArgReg.YH) 2 else 1
                src == ArgReg.A && dst.isHalfReg() -> if (dst == ArgReg.YL || dst == ArgReg.YH) 2 else 1
                dst == ArgReg.A -> aluFormSize(src)
                src == ArgReg.A -> aluFormSize(dst)
                else -> throw AsmCompileException("A expected: $dst")
            }
        }
    },
    LDF {  // ldf — far load/store, see compile()
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            if (dst == ArgReg.A) {
                compileLdfLoad(0xbc, 0xaf, out, src)
            } else if (src == ArgReg.A) {
                compileLdfLoad(0xbd, 0xa7, out, dst)
            } else {
                throw AsmCompileException("A expected: $dst")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            return when {
                dst == ArgReg.A -> ldfSize(src)
                src == ArgReg.A -> ldfSize(dst)
                else -> throw AsmCompileException("A expected: $dst")
            }
        }
    },
    LDW {  // ldw — word load/store, see compile()
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            if (dst is ArgReg && src is ArgReg) {
                compileLdwRegReg(out, dst, src)
                return
            }
            when {
                dst == ArgReg.X -> ldwLoadX(out, src)
                dst == ArgReg.Y -> ldwLoadY(out, src)
                src == ArgReg.X -> ldwStoreX(out, dst)
                src == ArgReg.Y -> ldwStoreY(out, dst)
                else -> throw AsmCompileException("Wrong LDW operands: $dst, $src")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            if (dst is ArgReg && src is ArgReg) {
                return if (dst == ArgReg.Y || (dst == ArgReg.SP && src == ArgReg.Y)) 2 else 1
            }
            return when {
                dst == ArgReg.X -> ldwLoadXSize(src)
                dst == ArgReg.Y -> ldwLoadYSize(src)
                src == ArgReg.X -> ldwStoreXSize(dst)
                src == ArgReg.Y -> ldwStoreYSize(dst)
                else -> throw AsmCompileException("Wrong LDW operands: $dst, $src")
            }
        }
    },
    MOV {  // mov $addr16,#n8 / $addr8,$addr8 / $addr16,$addr16
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            if (!isPlainNumber(dst)) {
                throw AsmCompileException("Address expected: $dst")
            }
            val dstVal = checkNumber(dst, 0xffff, -32768)
            when (src) {
                is ArgImm -> {
                    val imm = immValue(src, 255, -128)
                    out.addByte(0x35)
                    out.addByte(imm and 0xff)
                    emitNum16(out, dstVal)
                }

                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val srcVal = checkNumber(src, 0xffff, -32768)
                    if (numSize(dstVal) == 0 && numSize(srcVal) == 0) {
                        // mov $addr8,$addr8 emits the source byte before the destination byte
                        out.addByte(0x45)
                        out.addByte(srcVal and 0xff)
                        out.addByte(dstVal and 0xff)
                    } else {
                        // mov $addr16,$addr16 emits the source address before the destination one
                        out.addByte(0x55)
                        emitNum16(out, srcVal)
                        emitNum16(out, dstVal)
                    }
                }

                else -> throw AsmCompileException("Immediate or address expected: $src")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            val dst = args[0]
            val src = args[1]
            if (!isPlainNumber(dst)) {
                throw AsmCompileException("Address expected: $dst")
            }
            val dstVal = checkNumber(dst, 0xffff, -32768)
            return when (src) {
                is ArgImm -> 4
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val srcVal = checkNumber(src, 0xffff, -32768)
                    if (numSize(dstVal) == 0 && numSize(srcVal) == 0) 3 else 5
                }

                else -> throw AsmCompileException("Immediate or address expected: $src")
            }
        }
    },
    MUL {  // mul X/Y, A
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRegA(0x42, out, *args)

        override fun size(vararg args: AsmArg): Int = regASize(*args)
    },
    NEG {  // op dst — base (A) 0x40
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x40, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    NEGW {  // negw X/Y — 0x50
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x50, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    NOP {  // 0x9d
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x9d, out, *args)
    },
    OR {  // op A, src — base 0xaa
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xaa, 0x1a, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
        }
    },
    POP {  // pop A / CC / $addr16
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            when (val arg = args[0]) {
                ArgReg.A -> out.addByte(0x84)
                ArgReg.CC -> out.addByte(0x86)
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val addr = checkNumber(arg, 0xffff, -32768)
                    out.addByte(0x32)
                    emitNum16(out, addr)
                }

                else -> throw AsmCompileException("A, CC or address expected: $arg")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return if (isPlainNumber(args[0])) 3 else 1
        }
    },
    POPW {  // popw X/Y — 0x85
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x85, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    PUSH {  // push A / CC / #n8 / $addr16
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            when (val arg = args[0]) {
                ArgReg.A -> out.addByte(0x88)
                ArgReg.CC -> out.addByte(0x8a)
                is ArgImm -> {
                    val imm = immValue(arg, 255, -128)
                    out.addByte(0x4b)
                    emitNum8(out, imm)
                }

                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val addr = checkNumber(arg, 0xffff, -32768)
                    out.addByte(0x3b)
                    emitNum16(out, addr)
                }

                else -> throw AsmCompileException("A, CC, immediate or address expected: $arg")
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return when (args[0]) {
                is ArgImm -> 2
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> 3
                else -> 1
            }
        }
    },
    PUSHW {  // pushw X/Y — 0x89
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x89, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    RCF {  // 0x98
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x98, out, *args)
    },
    RET {  // 0x81
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x81, out, *args)
    },
    RETF {  // 0x87
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x87, out, *args)
    },
    RIM {  // 0x9a
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x9a, out, *args)
    },
    RLC {  // op dst — base (A) 0x49
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x49, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    RLCW {  // rlcw X/Y — 0x59
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x59, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    RLWA {  // rlwa X/Y, A
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRegA(0x02, out, *args)

        override fun size(vararg args: AsmArg): Int = regASize(*args)
    },
    RRC {  // op dst — base (A) 0x46
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x46, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    RRCW {  // rrcw X/Y — 0x56
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x56, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    RRWA {  // rrwa X/Y, A
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileRegA(0x01, out, *args)

        override fun size(vararg args: AsmArg): Int = regASize(*args)
    },
    RVF {  // 0x9c
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x9c, out, *args)
    },
    SBC {  // op A, src — base 0xa2
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xa2, 0x12, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
        }
    },
    SCF {  // 0x99
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x99, out, *args)
    },
    SIM {  // 0x9b
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x9b, out, *args)
    },
    SLL {  // op dst — base (A) 0x48
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x48, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    SLLW {  // sllw X/Y — 0x58
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x58, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    SLA {  // alias of sll — base (A) 0x48
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x48, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    SLAW {  // alias of sllw — 0x58
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x58, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    SRA {  // op dst — base (A) 0x47
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x47, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    SRAW {  // sraw X/Y — 0x57
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x57, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    SRL {  // op dst — base (A) 0x44
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x44, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    SRLW {  // srlw X/Y — 0x54
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x54, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    SUB {  // sub A, src — base 0xa0 / sub SP, #n8 — 0x52
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            if (args[0] == ArgReg.SP) {
                val imm = immValue(args[1], 255, -128)
                out.addByte(0x52)
                emitNum8(out, imm)
            } else {
                checkA(args[0])
                compileAluForm(0xa0, 0x10, true, out, args[1])
            }
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return if (args[0] == ArgReg.SP) 2 else aluFormSize(args[1])
        }
    },
    SUBW {  // subw X/Y/SP, src
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            compileAddSubW(0x1d, 0xb0, 0xf0, 0xa2, 0xb2, 0xf2, 0x52, out, *args)
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return addSubWSize(*args)
        }
    },
    SWAP {  // op dst — base (A) 0x4e
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x4e, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    SWAPW {  // swapw X/Y — 0x5e
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x5e, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    TNZ {  // op dst — base (A) 0x4d
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(1, *args)
            compileArithForm(0x4d, out, args[0])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(1, *args)
            return arithFormSize(args[0])
        }
    },
    TNZW {  // tnzw X/Y — 0x5d
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileWordReg(0x5d, out, *args)

        override fun size(vararg args: AsmArg): Int = wordRegSize(*args)
    },
    TRAP {  // 0x83
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x83, out, *args)
    },
    WFE {  // 0x72 0x8f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(0, *args)
            out.addByte(0x72)
            out.addByte(0x8f)
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(0, *args)
            return 2
        }
    },
    WFI {  // 0x8f
        override fun compile(out: CompilerOutput, vararg args: AsmArg) =
            compileSimpleCmd(0x8f, out, *args)
    },
    XOR {  // op A, src — base 0xa8
        override fun compile(out: CompilerOutput, vararg args: AsmArg) {
            checkArgsSize(2, *args)
            checkA(args[0])
            compileAluForm(0xa8, 0x18, true, out, args[1])
        }

        override fun size(vararg args: AsmArg): Int {
            checkArgsSize(2, *args)
            return aluFormSize(args[1])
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

    protected fun compileWordReg(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        when (args[0]) {
            ArgReg.X -> out.addByte(code)
            ArgReg.Y -> {
                out.addByte(0x90)
                out.addByte(code)
            }

            else -> throw AsmCompileException("X or Y expected: ${args[0]}")
        }
    }

    protected fun compileRegA(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        checkA(args[1])
        when (args[0]) {
            ArgReg.X -> out.addByte(code)
            ArgReg.Y -> {
                out.addByte(0x90)
                out.addByte(code)
            }

            else -> throw AsmCompileException("X or Y expected: ${args[0]}")
        }
    }

    /** Size of a word register instruction: 1 byte for X, 2 (0x90 prefix) for Y. */
    protected fun wordRegSize(vararg args: AsmArg): Int {
        checkArgsSize(1, *args)
        return if (args[0] == ArgReg.Y) 2 else 1
    }

    /** Size of a reg, A instruction: 1 byte for X, 2 (0x90 prefix) for Y. */
    protected fun regASize(vararg args: AsmArg): Int {
        checkArgsSize(2, *args)
        return if (args[0] == ArgReg.Y) 2 else 1
    }

    protected fun compileXY(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        if (args[0] != ArgReg.X) {
            throw AsmCompileException("X expected: ${args[0]}")
        }
        if (args[1] != ArgReg.Y) {
            throw AsmCompileException("Y expected: ${args[1]}")
        }
        out.addByte(code)
    }

    protected fun compileRelJump(prefix: Int, code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(1, *args)
        val rel = checkNumber(args[0], 127, -128)
        if (prefix != 0) {
            out.addByte(prefix)
        }
        out.addByte(code)
        out.addByte(rel and 0xff)
    }

    /**
     * BRES/BSET/BCPL/BCCM: prefix + (opcode | bit<<1) + addr16 (big endian).
     */
    protected fun compileBitOp(prefix: Int, code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(2, *args)
        val addr = checkWord(args[0])
        val bit = immValue(args[1], 7)
        out.addByte(prefix)
        out.addByte(code or (bit shl 1))
        emitNum16(out, addr)
    }

    /**
     * BTJT/BTJF: 0x72 + (opcode | bit<<1) + addr16 + rel8. The relative operand must be
     * resolved to a signed offset by the compiler.
     */
    protected fun compileBitTest(code: Int, out: CompilerOutput, vararg args: AsmArg) {
        checkArgsSize(3, *args)
        val addr = checkWord(args[0])
        val bit = immValue(args[1], 7)
        val rel = checkNumber(args[2], 127, -128)
        out.addByte(0x72)
        out.addByte(code or (bit shl 1))
        emitNum16(out, addr)
        out.addByte(rel and 0xff)
    }

    /**
     * JP/CALL source forms. base is 0xcc (jp) or 0xcd (call); the plain address is always
     * emitted as 16-bit. (X) = base+0x30, (n8,X) = base+0x20, (n16,X) = base+0x10.
     */
    protected fun compileJumpCallSrc(base: Int, out: CompilerOutput, src: AsmArg) {
        when (src) {
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val addr = checkNumber(src, 0xffff, -32768)
                out.addByte(base)
                emitNum16(out, addr)
            }

            ArgAtX -> out.addByte(base + 0x30)
            ArgAtY -> {
                out.addByte(0x90)
                out.addByte(base + 0x30)
            }

            is ArgOffX -> {
                val off = src.offset
                checkRange(off, -32768, 65535)
                if (numSize(off) == 0) {
                    out.addByte(base + 0x20)
                    emitNum8(out, off)
                } else {
                    out.addByte(base + 0x10)
                    emitNum16(out, off)
                }
            }

            is ArgOffY -> {
                val off = src.offset
                checkRange(off, -32768, 65535)
                out.addByte(0x90)
                if (numSize(off) == 0) {
                    out.addByte(base + 0x20)
                    emitNum8(out, off)
                } else {
                    out.addByte(base + 0x10)
                    emitNum16(out, off)
                }
            }

            is ArgIndirect -> {
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(base)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(base)
                    emitNum16(out, addr)
                }
            }

            is ArgIndirectX -> {
                if (src.far) {
                    throw AsmCompileException("([addr],x) expected, not far: $src")
                }
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(base + 0x10)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(base + 0x10)
                    emitNum16(out, addr)
                }
            }

            is ArgIndirectY -> {
                if (src.far) {
                    throw AsmCompileException("([addr],y) expected, not far: $src")
                }
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) != 0) {
                    throw AsmCompileException("8-bit address expected: $src")
                }
                out.addByte(0x91)
                out.addByte(base + 0x10)
                emitNum8(out, addr)
            }

            else -> throw AsmCompileException("Wrong source operand: $src")
        }
    }

    protected fun jumpCallSrcSize(src: AsmArg): Int = when (src) {
        is ArgNumber, is ArgLabel, is DeferredNumberArg -> 3
        ArgAtX -> 1
        ArgAtY -> 2
        is ArgOffX -> if (numSize(offsetOf(src)) == 0) 2 else 3
        is ArgOffY -> if (numSize(offsetOf(src)) == 0) 3 else 4
        is ArgIndirect -> if (numSize(src.address) == 0) 3 else 4
        is ArgIndirectX -> if (numSize(src.address) == 0) 3 else 4
        is ArgIndirectY -> 3
        else -> throw AsmCompileException("Wrong source operand: $src")
    }

    /**
     * ALU family "op A, src" (and the LD load/store directions). base is the opcode of the
     * `#imm` form, spOp the opcode of the `(n,SP)` form. The plain address width follows the
     * value range; (n,X)/(n,Y) and the indirect forms work the same way.
     */
    protected fun compileAluForm(base: Int, spOp: Int, allowImm: Boolean, out: CompilerOutput, src: AsmArg) {
        when (src) {
            is ArgImm -> {
                if (!allowImm) {
                    throw AsmCompileException("Immediate not allowed: $src")
                }
                val imm = immValue(src, 255, -128)
                out.addByte(base)
                emitNum8(out, imm)
            }

            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val addr = checkNumber(src, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(base + 0x10)
                    emitNum8(out, addr)
                } else {
                    out.addByte(base + 0x20)
                    emitNum16(out, addr)
                }
            }

            ArgAtX -> out.addByte(base + 0x50)
            ArgAtY -> {
                out.addByte(0x90)
                out.addByte(base + 0x50)
            }

            is ArgOffX -> {
                val off = checkOffset(src.offset)
                if (numSize(off) == 0) {
                    out.addByte(base + 0x40)
                    emitNum8(out, off)
                } else {
                    out.addByte(base + 0x30)
                    emitNum16(out, off)
                }
            }

            is ArgOffY -> {
                val off = checkOffset(src.offset)
                out.addByte(0x90)
                if (numSize(off) == 0) {
                    out.addByte(base + 0x40)
                    emitNum8(out, off)
                } else {
                    out.addByte(base + 0x30)
                    emitNum16(out, off)
                }
            }

            is ArgOffSp -> {
                val off = checkSpOffset(src.offset)
                out.addByte(spOp)
                emitNum8(out, off)
            }

            is ArgIndirect -> {
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(base + 0x20)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(base + 0x20)
                    emitNum16(out, addr)
                }
            }

            is ArgIndirectX -> {
                if (src.far) {
                    throw AsmCompileException("([addr],x) expected, not far: $src")
                }
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(base + 0x30)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(base + 0x30)
                    emitNum16(out, addr)
                }
            }

            is ArgIndirectY -> {
                if (src.far) {
                    throw AsmCompileException("([addr],y) expected, not far: $src")
                }
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) != 0) {
                    throw AsmCompileException("8-bit address expected: $src")
                }
                out.addByte(0x91)
                out.addByte(base + 0x30)
                emitNum8(out, addr)
            }

            else -> throw AsmCompileException("Wrong source operand: $src")
        }
    }

    protected fun aluFormSize(src: AsmArg): Int = when (src) {
        is ArgImm -> 2
        is ArgNumber, is ArgLabel, is DeferredNumberArg ->
            if (numSize(checkNumber(src, 0xffff, -32768)) == 0) 2 else 3

        ArgAtX -> 1
        ArgAtY -> 2
        is ArgOffX -> if (numSize(offsetOf(src)) == 0) 2 else 3
        is ArgOffY -> if (numSize(offsetOf(src)) == 0) 3 else 4
        is ArgOffSp -> 2
        is ArgIndirect -> if (numSize(src.address) == 0) 3 else 4
        is ArgIndirectX -> if (numSize(src.address) == 0) 3 else 4
        is ArgIndirectY -> 3
        else -> throw AsmCompileException("Wrong source operand: $src")
    }

    /**
     * Arithmetic family "op dst" (CLR/CPL/DEC/INC/NEG/RLC/RRC/SLL/SRA/SRL/SWAP/TNZ).
     * baseA is the opcode of the `op A` form; every other form is derived from it.
     */
    protected fun compileArithForm(baseA: Int, out: CompilerOutput, arg: AsmArg) {
        when (arg) {
            ArgReg.A -> out.addByte(baseA)

            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val addr = checkNumber(arg, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(baseA - 0x10)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(baseA + 0x10)
                    emitNum16(out, addr)
                }
            }

            ArgAtX -> out.addByte(baseA + 0x30)
            ArgAtY -> {
                out.addByte(0x90)
                out.addByte(baseA + 0x30)
            }

            is ArgOffX -> {
                val off = checkOffset(arg.offset)
                if (numSize(off) == 0) {
                    out.addByte(baseA + 0x20)
                    emitNum8(out, off)
                } else {
                    out.addByte(0x72)
                    out.addByte(baseA)
                    emitNum16(out, off)
                }
            }

            is ArgOffY -> {
                val off = checkOffset(arg.offset)
                out.addByte(0x90)
                if (numSize(off) == 0) {
                    out.addByte(baseA + 0x20)
                    emitNum8(out, off)
                } else {
                    out.addByte(baseA)
                    emitNum16(out, off)
                }
            }

            is ArgOffSp -> {
                val off = checkSpOffset(arg.offset)
                out.addByte(baseA - 0x40)
                emitNum8(out, off)
            }

            is ArgIndirect -> {
                val addr = checkValue(arg.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(baseA - 0x10)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(baseA - 0x10)
                    emitNum16(out, addr)
                }
            }

            is ArgIndirectX -> {
                if (arg.far) {
                    throw AsmCompileException("([addr],x) expected, not far: $arg")
                }
                val addr = checkValue(arg.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(baseA + 0x20)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(baseA + 0x20)
                    emitNum16(out, addr)
                }
            }

            is ArgIndirectY -> {
                if (arg.far) {
                    throw AsmCompileException("([addr],y) expected, not far: $arg")
                }
                val addr = checkValue(arg.address, 0xffff, -32768)
                if (numSize(addr) != 0) {
                    throw AsmCompileException("8-bit address expected: $arg")
                }
                out.addByte(0x91)
                out.addByte(baseA + 0x20)
                emitNum8(out, addr)
            }

            else -> throw AsmCompileException("Wrong argument: $arg")
        }
    }

    protected fun arithFormSize(arg: AsmArg): Int = when (arg) {
        ArgReg.A -> 1
        is ArgNumber, is ArgLabel, is DeferredNumberArg ->
            if (numSize(checkNumber(arg, 0xffff, -32768)) == 0) 2 else 4

        ArgAtX -> 1
        ArgAtY -> 2
        is ArgOffX -> if (numSize(offsetOf(arg)) == 0) 2 else 4
        is ArgOffY -> if (numSize(offsetOf(arg)) == 0) 3 else 4

        is ArgOffSp -> 2
        is ArgIndirect -> if (numSize(arg.address) == 0) 3 else 4
        is ArgIndirectX -> if (numSize(arg.address) == 0) 3 else 4
        is ArgIndirectY -> 3
        else -> throw AsmCompileException("Wrong argument: $arg")
    }

    /**
     * ADDW/SUBW: the opcodes for the X/Y/SP destination forms. xImm/xAddr/xSp are the opcodes
     * for `addw X, #n16 / $addr16 / (n,SP)`, the y* ones for Y, spImm for `addw SP, #n8`.
     */
    protected fun compileAddSubW(
        xImm: Int, xAddr: Int, xSp: Int,
        yImm: Int, yAddr: Int, ySp: Int,
        spImm: Int,
        out: CompilerOutput, vararg args: AsmArg
    ) {
        val dst = args[0]
        val src = args[1]
        when (dst) {
            ArgReg.X -> when (src) {
                is ArgImm -> {
                    val v = immValue(src, 65535, -32768)
                    out.addByte(xImm)
                    emitNum16(out, v)
                }

                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val v = checkNumber(src, 0xffff, -32768)
                    out.addByte(0x72)
                    out.addByte(xAddr)
                    emitNum16(out, v)
                }

                is ArgOffSp -> {
                    val v = checkSpOffset(src.offset)
                    out.addByte(0x72)
                    out.addByte(xSp)
                    emitNum8(out, v)
                }

                else -> throw AsmCompileException("Wrong ADDW/SUBW source operand: $src")
            }

            ArgReg.Y -> when (src) {
                is ArgImm -> {
                    val v = immValue(src, 65535, -32768)
                    out.addByte(0x72)
                    out.addByte(yImm)
                    emitNum16(out, v)
                }

                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val v = checkNumber(src, 0xffff, -32768)
                    out.addByte(0x72)
                    out.addByte(yAddr)
                    emitNum16(out, v)
                }

                is ArgOffSp -> {
                    val v = checkSpOffset(src.offset)
                    out.addByte(0x72)
                    out.addByte(ySp)
                    emitNum8(out, v)
                }

                else -> throw AsmCompileException("Wrong ADDW/SUBW source operand: $src")
            }

            ArgReg.SP -> {
                val v = immValue(src, 255, -128)
                out.addByte(spImm)
                emitNum8(out, v)
            }

            else -> throw AsmCompileException("X, Y or SP expected: $dst")
        }
    }

    protected fun addSubWSize(vararg args: AsmArg): Int {
        val dst = args[0]
        val src = args[1]
        return when (dst) {
            ArgReg.X -> when (src) {
                is ArgImm -> 3
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> 4
                is ArgOffSp -> 3
                else -> throw AsmCompileException("Wrong ADDW/SUBW source operand: $src")
            }

            ArgReg.Y -> when (src) {
                is ArgImm -> 4
                is ArgNumber, is ArgLabel, is DeferredNumberArg -> 4
                is ArgOffSp -> 3
                else -> throw AsmCompileException("Wrong ADDW/SUBW source operand: $src")
            }

            ArgReg.SP -> 2
            else -> throw AsmCompileException("X, Y or SP expected: $dst")
        }
    }

    /**
     * CPW: the most irregular word instruction — the destination register flips which index
     * register the source is indexed by.
     */
    protected fun compileCpw(out: CompilerOutput, vararg args: AsmArg) {
        val dst = args[0]
        val src = args[1]
        when (dst) {
            ArgReg.X -> when (src) {
                is ArgImm -> {
                    val v = immValue(src, 65535, -32768)
                    out.addByte(0xa3)
                    emitNum16(out, v)
                }

                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val v = checkNumber(src, 0xffff, -32768)
                    if (numSize(v) == 0) {
                        out.addByte(0xb3)
                        emitNum8(out, v)
                    } else {
                        out.addByte(0xc3)
                        emitNum16(out, v)
                    }
                }

                ArgAtY -> {
                    out.addByte(0x90)
                    out.addByte(0xf3)
                }

                is ArgOffY -> {
                    val off = checkOffset(src.offset)
                    out.addByte(0x90)
                    if (numSize(off) == 0) {
                        out.addByte(0xe3)
                        emitNum8(out, off)
                    } else {
                        out.addByte(0xd3)
                        emitNum16(out, off)
                    }
                }

                is ArgOffSp -> {
                    val off = checkSpOffset(src.offset)
                    out.addByte(0x13)
                    emitNum8(out, off)
                }

                is ArgIndirect -> {
                    val addr = checkValue(src.address, 0xffff, -32768)
                    if (numSize(addr) == 0) {
                        out.addByte(0x92)
                        out.addByte(0xc3)
                        emitNum8(out, addr)
                    } else {
                        out.addByte(0x72)
                        out.addByte(0xc3)
                        emitNum16(out, addr)
                    }
                }

                is ArgIndirectY -> {
                        if (src.far || numSize(src.address) != 0) {
                        throw AsmCompileException("8-bit [addr] expected: $src")
                    }
                    out.addByte(0x91)
                    out.addByte(0xd3)
                    emitNum8(out, src.address)
                }

                else -> throw AsmCompileException("Wrong CPW source operand: $src")
            }

            ArgReg.Y -> when (src) {
                is ArgImm -> {
                    val v = immValue(src, 65535, -32768)
                    out.addByte(0x90)
                    out.addByte(0xa3)
                    emitNum16(out, v)
                }

                is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                    val v = checkNumber(src, 0xffff, -32768)
                    out.addByte(0x90)
                    if (numSize(v) == 0) {
                        out.addByte(0xb3)
                        emitNum8(out, v)
                    } else {
                        out.addByte(0xc3)
                        emitNum16(out, v)
                    }
                }

                ArgAtX -> out.addByte(0xf3)
                is ArgOffX -> {
                    val off = checkOffset(src.offset)
                    if (numSize(off) == 0) {
                        out.addByte(0xe3)
                        emitNum8(out, off)
                    } else {
                        out.addByte(0xd3)
                        emitNum16(out, off)
                    }
                }

                is ArgIndirect -> {
                    val addr = checkValue(src.address, 0xffff, -32768)
                    if (numSize(addr) != 0) {
                        throw AsmCompileException("8-bit [addr] expected: $src")
                    }
                    out.addByte(0x91)
                    out.addByte(0xc3)
                    emitNum8(out, addr)
                }

                is ArgIndirectX -> {
                        if (src.far) {
                        throw AsmCompileException("([addr],x) expected, not far: $src")
                    }
                    val addr = checkValue(src.address, 0xffff, -32768)
                    if (numSize(addr) == 0) {
                        out.addByte(0x92)
                        out.addByte(0xd3)
                        emitNum8(out, addr)
                    } else {
                        out.addByte(0x72)
                        out.addByte(0xd3)
                        emitNum16(out, addr)
                    }
                }

                else -> throw AsmCompileException("Wrong CPW source operand: $src")
            }

            else -> throw AsmCompileException("X or Y expected: $dst")
        }
    }

    protected fun cpwSize(dst: AsmArg, src: AsmArg): Int {
        fun immOrAddr(): Int = when (src) {
            is ArgImm -> 3
            is ArgNumber, is ArgLabel, is DeferredNumberArg ->
                if (numSize(checkNumber(src, 0xffff, -32768)) == 0) 2 else 3

            else -> throw AsmCompileException("Wrong CPW source operand: $src")
        }
        return when (dst) {
            ArgReg.X -> when (src) {
                is ArgImm, is ArgNumber, is ArgLabel, is DeferredNumberArg -> immOrAddr()
                ArgAtY -> 2
                is ArgOffY -> if (numSize(offsetOf(src)) == 0) 3 else 4
                is ArgOffSp -> 2
                is ArgIndirect -> if (numSize(src.address) == 0) 3 else 4
                is ArgIndirectY -> 3
                else -> throw AsmCompileException("Wrong CPW source operand: $src")
            }

            ArgReg.Y -> when (src) {
                is ArgImm -> 4
                is ArgNumber, is ArgLabel, is DeferredNumberArg ->
                    if (numSize(checkNumber(src, 0xffff, -32768)) == 0) 3 else 4

                ArgAtX -> 1
                is ArgOffX -> if (numSize(offsetOf(src)) == 0) 2 else 3
                is ArgIndirect -> 3
                is ArgIndirectX -> if (numSize(src.address) == 0) 3 else 4
                else -> throw AsmCompileException("Wrong CPW source operand: $src")
            }

            else -> throw AsmCompileException("X or Y expected: $dst")
        }
    }

    /**
     * LDF load (ldf A, src) and store (ldf dst, A). loadCode/storeCode are the direct
     * opcodes, idxCode the (n,X) one. Far indirect forms use a 16-bit address.
     */
    protected fun compileLdfLoad(loadCode: Int, idxCode: Int, out: CompilerOutput, src: AsmArg) {
        when (src) {
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val addr = checkNumber(src, 0xffffff, -8388608)
                out.addByte(loadCode)
                emitNum24(out, addr)
            }

            is ArgOffX -> {
                val off = checkValue(src.offset, 0xffffff, -8388608)
                out.addByte(idxCode)
                emitNum24(out, off)
            }

            is ArgOffY -> {
                val off = checkValue(src.offset, 0xffffff, -8388608)
                out.addByte(0x90)
                out.addByte(idxCode)
                emitNum24(out, off)
            }

            is ArgIndirectFar -> {
                val addr = checkFarAddress(src.address)
                out.addByte(0x92)
                out.addByte(loadCode)
                emitNum16(out, addr)
            }

            is ArgIndirectX -> {
                if (!src.far) {
                    throw AsmCompileException("[addr.e] expected: $src")
                }
                val addr = checkFarAddress(src.address)
                out.addByte(0x92)
                out.addByte(idxCode)
                emitNum16(out, addr)
            }

            is ArgIndirectY -> {
                if (!src.far) {
                    throw AsmCompileException("[addr.e] expected: $src")
                }
                val addr = checkFarAddress(src.address)
                out.addByte(0x91)
                out.addByte(idxCode)
                emitNum16(out, addr)
            }

            else -> throw AsmCompileException("Wrong LDF operand: $src")
        }
    }

    protected fun ldfSize(src: AsmArg): Int = when (src) {
        is ArgNumber, is ArgLabel, is DeferredNumberArg -> 4
        is ArgOffX -> 4
        is ArgOffY -> 5
        is ArgIndirectFar -> 4
        is ArgIndirectX, is ArgIndirectY -> 4
        else -> throw AsmCompileException("Wrong LDF operand: $src")
    }

    protected fun compileLdwRegReg(out: CompilerOutput, dst: ArgReg, src: ArgReg) {
        when {
            dst == ArgReg.X && src == ArgReg.Y -> out.addByte(0x93)
            dst == ArgReg.Y && src == ArgReg.X -> {
                out.addByte(0x90)
                out.addByte(0x93)
            }

            dst == ArgReg.X && src == ArgReg.SP -> out.addByte(0x96)
            dst == ArgReg.SP && src == ArgReg.X -> out.addByte(0x94)
            dst == ArgReg.Y && src == ArgReg.SP -> {
                out.addByte(0x90)
                out.addByte(0x96)
            }

            dst == ArgReg.SP && src == ArgReg.Y -> {
                out.addByte(0x90)
                out.addByte(0x94)
            }

            else -> throw AsmCompileException("Wrong LDW register operands: $dst, $src")
        }
    }

    protected fun ldwLoadX(out: CompilerOutput, src: AsmArg) {
        when (src) {
            is ArgImm -> {
                val v = immValue(src, 65535, -32768)
                out.addByte(0xae)
                emitNum16(out, v)
            }

            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val v = checkNumber(src, 0xffff, -32768)
                if (numSize(v) == 0) {
                    out.addByte(0xbe)
                    emitNum8(out, v)
                } else {
                    out.addByte(0xce)
                    emitNum16(out, v)
                }
            }

            ArgAtX -> out.addByte(0xfe)
            is ArgOffX -> {
                val off = checkOffset(src.offset)
                if (numSize(off) == 0) {
                    out.addByte(0xee)
                    emitNum8(out, off)
                } else {
                    out.addByte(0xde)
                    emitNum16(out, off)
                }
            }

            is ArgOffSp -> {
                val off = checkSpOffset(src.offset)
                out.addByte(0x1e)
                emitNum8(out, off)
            }

            is ArgIndirect -> {
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(0xce)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(0xce)
                    emitNum16(out, addr)
                }
            }

            is ArgIndirectX -> {
                if (src.far) {
                    throw AsmCompileException("([addr],x) expected, not far: $src")
                }
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(0xde)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(0xde)
                    emitNum16(out, addr)
                }
            }

            else -> throw AsmCompileException("Wrong LDW source operand: $src")
        }
    }

    protected fun ldwLoadY(out: CompilerOutput, src: AsmArg) {
        when (src) {
            is ArgImm -> {
                val v = immValue(src, 65535, -32768)
                out.addByte(0x90)
                out.addByte(0xae)
                emitNum16(out, v)
            }

            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val v = checkNumber(src, 0xffff, -32768)
                out.addByte(0x90)
                if (numSize(v) == 0) {
                    out.addByte(0xbe)
                    emitNum8(out, v)
                } else {
                    out.addByte(0xce)
                    emitNum16(out, v)
                }
            }

            ArgAtY -> {
                out.addByte(0x90)
                out.addByte(0xfe)
            }

            is ArgOffY -> {
                val off = checkOffset(src.offset)
                out.addByte(0x90)
                if (numSize(off) == 0) {
                    out.addByte(0xee)
                    emitNum8(out, off)
                } else {
                    out.addByte(0xde)
                    emitNum16(out, off)
                }
            }

            is ArgOffSp -> {
                val off = checkSpOffset(src.offset)
                out.addByte(0x16)
                emitNum8(out, off)
            }

            is ArgIndirect -> {
                val addr = checkValue(src.address, 0xffff, -32768)
                if (numSize(addr) != 0) {
                    throw AsmCompileException("8-bit [addr] expected: $src")
                }
                out.addByte(0x91)
                out.addByte(0xce)
                emitNum8(out, addr)
            }

            is ArgIndirectY -> {
                if (src.far || numSize(src.address) != 0) {
                    throw AsmCompileException("8-bit [addr] expected: $src")
                }
                out.addByte(0x91)
                out.addByte(0xde)
                emitNum8(out, src.address)
            }

            else -> throw AsmCompileException("Wrong LDW source operand: $src")
        }
    }

    protected fun ldwStoreX(out: CompilerOutput, dst: AsmArg) {
        when (dst) {
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val v = checkNumber(dst, 0xffff, -32768)
                if (numSize(v) == 0) {
                    out.addByte(0xbf)
                    emitNum8(out, v)
                } else {
                    out.addByte(0xcf)
                    emitNum16(out, v)
                }
            }

            is ArgOffSp -> {
                val off = checkSpOffset(dst.offset)
                out.addByte(0x1f)
                emitNum8(out, off)
            }

            is ArgIndirect -> {
                val addr = checkValue(dst.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(0xcf)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(0xcf)
                    emitNum16(out, addr)
                }
            }

            ArgAtY -> {
                out.addByte(0x90)
                out.addByte(0xff)
            }

            is ArgOffY -> {
                val off = checkOffset(dst.offset)
                out.addByte(0x90)
                if (numSize(off) == 0) {
                    out.addByte(0xef)
                    emitNum8(out, off)
                } else {
                    out.addByte(0xdf)
                    emitNum16(out, off)
                }
            }

            is ArgIndirectY -> {
                if (dst.far || numSize(dst.address) != 0) {
                    throw AsmCompileException("8-bit [addr] expected: $dst")
                }
                out.addByte(0x91)
                out.addByte(0xdf)
                emitNum8(out, dst.address)
            }

            else -> throw AsmCompileException("Wrong LDW destination operand: $dst")
        }
    }

    protected fun ldwStoreY(out: CompilerOutput, dst: AsmArg) {
        when (dst) {
            is ArgNumber, is ArgLabel, is DeferredNumberArg -> {
                val v = checkNumber(dst, 0xffff, -32768)
                out.addByte(0x90)
                if (numSize(v) == 0) {
                    out.addByte(0xbf)
                    emitNum8(out, v)
                } else {
                    out.addByte(0xcf)
                    emitNum16(out, v)
                }
            }

            is ArgOffSp -> {
                val off = checkSpOffset(dst.offset)
                out.addByte(0x17)
                emitNum8(out, off)
            }

            is ArgIndirect -> {
                val addr = checkValue(dst.address, 0xffff, -32768)
                if (numSize(addr) != 0) {
                    throw AsmCompileException("8-bit [addr] expected: $dst")
                }
                out.addByte(0x91)
                out.addByte(0xcf)
                emitNum8(out, addr)
            }

            ArgAtX -> out.addByte(0xff)
            is ArgOffX -> {
                val off = checkOffset(dst.offset)
                if (numSize(off) == 0) {
                    out.addByte(0xef)
                    emitNum8(out, off)
                } else {
                    out.addByte(0xdf)
                    emitNum16(out, off)
                }
            }

            is ArgIndirectX -> {
                if (dst.far) {
                    throw AsmCompileException("([addr],x) expected, not far: $dst")
                }
                val addr = checkValue(dst.address, 0xffff, -32768)
                if (numSize(addr) == 0) {
                    out.addByte(0x92)
                    out.addByte(0xdf)
                    emitNum8(out, addr)
                } else {
                    out.addByte(0x72)
                    out.addByte(0xdf)
                    emitNum16(out, addr)
                }
            }

            else -> throw AsmCompileException("Wrong LDW destination operand: $dst")
        }
    }

    protected fun ldwLoadXSize(src: AsmArg): Int = when (src) {
        is ArgImm -> 3
        is ArgNumber, is ArgLabel, is DeferredNumberArg ->
            if (numSize(checkNumber(src, 0xffff, -32768)) == 0) 2 else 3

        ArgAtX -> 1
        is ArgOffX -> if (numSize(offsetOf(src)) == 0) 2 else 3
        is ArgOffSp -> 2
        is ArgIndirect -> if (numSize(src.address) == 0) 3 else 4
        is ArgIndirectX -> if (numSize(src.address) == 0) 3 else 4
        else -> throw AsmCompileException("Wrong LDW source operand: $src")
    }

    protected fun ldwLoadYSize(src: AsmArg): Int = when (src) {
        is ArgImm -> 4
        is ArgNumber, is ArgLabel, is DeferredNumberArg ->
            if (numSize(checkNumber(src, 0xffff, -32768)) == 0) 3 else 4

        ArgAtY -> 2
        is ArgOffY -> if (numSize(offsetOf(src)) == 0) 3 else 4
        is ArgOffSp -> 2
        is ArgIndirect -> 3
        is ArgIndirectY -> 3
        else -> throw AsmCompileException("Wrong LDW source operand: $src")
    }

    protected fun ldwStoreXSize(dst: AsmArg): Int = when (dst) {
        is ArgNumber, is ArgLabel, is DeferredNumberArg ->
            if (numSize(checkNumber(dst, 0xffff, -32768)) == 0) 2 else 3

        is ArgOffSp -> 2
        is ArgIndirect -> if (numSize(dst.address) == 0) 3 else 4
        ArgAtY -> 2
        is ArgOffY -> if (numSize(offsetOf(dst)) == 0) 3 else 4
        is ArgIndirectY -> 3
        else -> throw AsmCompileException("Wrong LDW destination operand: $dst")
    }

    protected fun ldwStoreYSize(dst: AsmArg): Int = when (dst) {
        is ArgNumber, is ArgLabel, is DeferredNumberArg ->
            if (numSize(checkNumber(dst, 0xffff, -32768)) == 0) 3 else 4

        is ArgOffSp -> 2
        is ArgIndirect -> 3
        ArgAtX -> 1
        is ArgOffX -> if (numSize(offsetOf(dst)) == 0) 2 else 3
        is ArgIndirectX -> if (numSize(dst.address) == 0) 3 else 4
        else -> throw AsmCompileException("Wrong LDW destination operand: $dst")
    }

    // --- shared helpers ---------------------------------------------------

    protected fun emitNum8(out: CompilerOutput, v: Int) {
        out.addByte(v and 0xff)
    }

    protected fun emitNum16(out: CompilerOutput, v: Int) {
        out.addByte((v shr 8) and 0xff)
        out.addByte(v and 0xff)
    }

    protected fun emitNum24(out: CompilerOutput, v: Int) {
        out.addByte((v shr 16) and 0xff)
        out.addByte((v shr 8) and 0xff)
        out.addByte(v and 0xff)
    }

    /**
     * Operand width selection mirroring naken_asm's `get_num`: -128..255 -> 8 bit,
     * -32768..65535 -> 16 bit, -8388608..16777215 -> 24 bit.
     */
    protected fun numSize(v: Int): Int = when {
        v >= -128 && v <= 0xff -> 0
        v >= -32768 && v <= 0xffff -> 1
        v >= -8388608 && v <= 0xffffff -> 2
        else -> throw AsmCompileException("Operand out of range (-8388608 <= s <= 16777215): $v")
    }

    protected fun checkOffset(v: Int): Int {
        checkRange(v, -32768, 65535)
        return v
    }

    /** Same range check as [checkNumber] but for an already extracted raw value. */
    protected fun checkValue(v: Int, max: Int, min: Int = 0): Int {
        checkRange(v, min, max)
        return v
    }

    protected fun checkSpOffset(v: Int): Int {
        checkRange(v, -128, 255)
        return v
    }

    protected fun checkFarAddress(v: Int): Int {
        checkRange(v, 0, 65535)
        return v
    }

    protected fun offsetOf(arg: AsmArg): Int = when (arg) {
        is ArgOffX -> arg.offset
        is ArgOffY -> arg.offset
        else -> throw AsmCompileException("Offset expected: $arg")
    }

    protected fun isPlainNumber(arg: AsmArg): Boolean =
        arg is ArgNumber || arg is ArgLabel || arg is DeferredNumberArg

    protected fun immValue(arg: AsmArg, max: Int, min: Int = 0): Int {
        val value = when (arg) {
            is ArgImm -> arg.value
            else -> throw AsmCompileException("Immediate expected: $arg")
        }
        checkRange(value, min, max)
        return value
    }

    protected fun checkA(arg: AsmArg) {
        if (arg != ArgReg.A) {
            throw AsmCompileException("A expected: $arg")
        }
    }

    protected fun AsmArg.isHalfReg(): Boolean =
        this == ArgReg.XL || this == ArgReg.YL || this == ArgReg.XH || this == ArgReg.YH

    companion object {
        private val map: Map<String, STM8Cmd> = buildMap()

        private fun buildMap(): Map<String, STM8Cmd> {
            val map = mutableMapOf<String, STM8Cmd>()
            for (v in STM8Cmd.entries) {
                map[v.name.lowercase()] = v
            }
            return map.toMap()
        }

        fun getByName(name: String): STM8Cmd? {
            return map[name.lowercase()]
        }
    }
}