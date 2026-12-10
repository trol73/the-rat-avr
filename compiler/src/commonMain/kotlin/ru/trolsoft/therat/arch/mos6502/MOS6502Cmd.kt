package ru.trolsoft.therat.arch.mos6502

import ru.trolsoft.therat.arch.*

/**
 * Immediate operand (`#value`), encoded as a single byte in the -128..255 range.
 */
class ArgImm(val value: Int) : AsmArg {
    override fun toString(): String = "#$value"
}

/**
 * Address indexed by X (`value,x`): zero page for values 0..255
 */
class ArgIndexedX(val value: Int) : AsmArg {
    override fun toString(): String = "$value,x"
}

/** Address indexed by Y (`value,y`), width follows the value like [ArgIndexedX] does. */
class ArgIndexedY(val value: Int) : AsmArg {
    override fun toString(): String = "$value,y"
}

/**
 * Indirect through X (`(value,x)`): a zero-page pointer for most instructions,
 * the absolute form is only available for JMP.
 */
class ArgIndirectX(val value: Int) : AsmArg {
    override fun toString(): String = "($value,x)"
}

class ArgIndirectY(val value: Int) : AsmArg {
    override fun toString(): String = "($value),y"
}

class ArgIndirect(val value: Int) : AsmArg {
    override fun toString(): String = "($value)"
}

enum class AddrMode(val bytes: Int) {
    NONE(1),
    IMM(2),
    ADDR8(2),
    ADDR16(3),
    IDX8X(2),
    IDX8Y(2),
    IDX16X(3),
    IDX16Y(3),
    INDIRECT16(3),
    XIND8(2),
    INDIRECT8Y(2),
    INDIRECT8(2),
    XIND16(3),
    REL(2),
    ADDR8REL(3)
}

enum class MOS6502Cmd(private val forms: Map<AddrMode, Int>) : AsmCmd {
    ADC(mapOf(
        AddrMode.XIND8 to 0x61, AddrMode.ADDR8 to 0x65, AddrMode.IMM to 0x69,
        AddrMode.ADDR16 to 0x6d, AddrMode.INDIRECT8Y to 0x71, AddrMode.INDIRECT8 to 0x72,
        AddrMode.IDX8X to 0x75, AddrMode.IDX16Y to 0x79, AddrMode.IDX16X to 0x7d
    )),
    AND(mapOf(
        AddrMode.XIND8 to 0x21, AddrMode.ADDR8 to 0x25, AddrMode.IMM to 0x29,
        AddrMode.ADDR16 to 0x2d, AddrMode.INDIRECT8Y to 0x31, AddrMode.INDIRECT8 to 0x32,
        AddrMode.IDX8X to 0x35, AddrMode.IDX16Y to 0x39, AddrMode.IDX16X to 0x3d
    )),
    ASL(mapOf(
        AddrMode.NONE to 0x0a, AddrMode.ADDR8 to 0x06, AddrMode.ADDR16 to 0x0e,
        AddrMode.IDX8X to 0x16, AddrMode.IDX16X to 0x1e
    )),
    BBR0(mapOf(AddrMode.ADDR8REL to 0x0f)),
    BBR1(mapOf(AddrMode.ADDR8REL to 0x1f)),
    BBR2(mapOf(AddrMode.ADDR8REL to 0x2f)),
    BBR3(mapOf(AddrMode.ADDR8REL to 0x3f)),
    BBR4(mapOf(AddrMode.ADDR8REL to 0x4f)),
    BBR5(mapOf(AddrMode.ADDR8REL to 0x5f)),
    BBR6(mapOf(AddrMode.ADDR8REL to 0x6f)),
    BBR7(mapOf(AddrMode.ADDR8REL to 0x7f)),
    BBS0(mapOf(AddrMode.ADDR8REL to 0x8f)),
    BBS1(mapOf(AddrMode.ADDR8REL to 0x9f)),
    BBS2(mapOf(AddrMode.ADDR8REL to 0xaf)),
    BBS3(mapOf(AddrMode.ADDR8REL to 0xbf)),
    BBS4(mapOf(AddrMode.ADDR8REL to 0xcf)),
    BBS5(mapOf(AddrMode.ADDR8REL to 0xdf)),
    BBS6(mapOf(AddrMode.ADDR8REL to 0xef)),
    BBS7(mapOf(AddrMode.ADDR8REL to 0xff)),
    BCC(mapOf(AddrMode.REL to 0x90)),
    BCS(mapOf(AddrMode.REL to 0xb0)),
    BEQ(mapOf(AddrMode.REL to 0xf0)),
    BIT(mapOf(
        AddrMode.ADDR8 to 0x24, AddrMode.ADDR16 to 0x2c, AddrMode.IMM to 0x89,
        AddrMode.IDX8X to 0x34, AddrMode.IDX16X to 0x3c
    )),
    BMI(mapOf(AddrMode.REL to 0x30)),
    BNE(mapOf(AddrMode.REL to 0xd0)),
    BPL(mapOf(AddrMode.REL to 0x10)),
    BRA(mapOf(AddrMode.REL to 0x80)),
    BRK(mapOf(AddrMode.NONE to 0x00)),
    BVC(mapOf(AddrMode.REL to 0x50)),
    BVS(mapOf(AddrMode.REL to 0x70)),
    CLC(mapOf(AddrMode.NONE to 0x18)),
    CLD(mapOf(AddrMode.NONE to 0xd8)),
    CLI(mapOf(AddrMode.NONE to 0x58)),
    CLV(mapOf(AddrMode.NONE to 0xb8)),
    CMP(mapOf(
        AddrMode.XIND8 to 0xc1, AddrMode.ADDR8 to 0xc5, AddrMode.IMM to 0xc9,
        AddrMode.ADDR16 to 0xcd, AddrMode.INDIRECT8Y to 0xd1, AddrMode.INDIRECT8 to 0xd2,
        AddrMode.IDX8X to 0xd5, AddrMode.IDX16Y to 0xd9, AddrMode.IDX16X to 0xdd
    )),
    CPX(mapOf(AddrMode.IMM to 0xe0, AddrMode.ADDR8 to 0xe4, AddrMode.ADDR16 to 0xec)),
    CPY(mapOf(AddrMode.IMM to 0xc0, AddrMode.ADDR8 to 0xc4, AddrMode.ADDR16 to 0xcc)),
    DEC(mapOf(
        AddrMode.NONE to 0x3a, AddrMode.ADDR8 to 0xc6, AddrMode.ADDR16 to 0xce,
        AddrMode.IDX8X to 0xd6, AddrMode.IDX16X to 0xde
    )),
    DEX(mapOf(AddrMode.NONE to 0xca)),
    DEY(mapOf(AddrMode.NONE to 0x88)),
    EOR(mapOf(
        AddrMode.XIND8 to 0x41, AddrMode.ADDR8 to 0x45, AddrMode.IMM to 0x49,
        AddrMode.ADDR16 to 0x4d, AddrMode.INDIRECT8Y to 0x51, AddrMode.INDIRECT8 to 0x52,
        AddrMode.IDX8X to 0x55, AddrMode.IDX16Y to 0x59, AddrMode.IDX16X to 0x5d
    )),
    INC(mapOf(
        AddrMode.NONE to 0x1a, AddrMode.ADDR8 to 0xe6, AddrMode.ADDR16 to 0xee,
        AddrMode.IDX8X to 0xf6, AddrMode.IDX16X to 0xfe
    )),
    INX(mapOf(AddrMode.NONE to 0xe8)),
    INY(mapOf(AddrMode.NONE to 0xc8)),
    JMP(mapOf(
        AddrMode.ADDR16 to 0x4c, AddrMode.INDIRECT16 to 0x6c, AddrMode.XIND16 to 0x7c
    )),
    JSR(mapOf(AddrMode.ADDR16 to 0x20)),
    LDA(mapOf(
        AddrMode.XIND8 to 0xa1, AddrMode.ADDR8 to 0xa5, AddrMode.IMM to 0xa9,
        AddrMode.ADDR16 to 0xad, AddrMode.INDIRECT8Y to 0xb1, AddrMode.INDIRECT8 to 0xb2,
        AddrMode.IDX8X to 0xb5, AddrMode.IDX16Y to 0xb9, AddrMode.IDX16X to 0xbd
    )),
    LDX(mapOf(
        AddrMode.IMM to 0xa2, AddrMode.ADDR8 to 0xa6, AddrMode.ADDR16 to 0xae,
        AddrMode.IDX8Y to 0xb6, AddrMode.IDX16Y to 0xbe
    )),
    LDY(mapOf(
        AddrMode.IMM to 0xa0, AddrMode.ADDR8 to 0xa4, AddrMode.ADDR16 to 0xac,
        AddrMode.IDX8X to 0xb4, AddrMode.IDX16X to 0xbc
    )),
    LSR(mapOf(
        AddrMode.NONE to 0x4a, AddrMode.ADDR8 to 0x46, AddrMode.ADDR16 to 0x4e,
        AddrMode.IDX8X to 0x56, AddrMode.IDX16X to 0x5e
    )),
    NOP(mapOf(AddrMode.NONE to 0xea)),
    ORA(mapOf(
        AddrMode.XIND8 to 0x01, AddrMode.ADDR8 to 0x05, AddrMode.IMM to 0x09,
        AddrMode.ADDR16 to 0x0d, AddrMode.INDIRECT8Y to 0x11, AddrMode.INDIRECT8 to 0x12,
        AddrMode.IDX8X to 0x15, AddrMode.IDX16Y to 0x19, AddrMode.IDX16X to 0x1d
    )),
    PHA(mapOf(AddrMode.NONE to 0x48)),
    PHP(mapOf(AddrMode.NONE to 0x08)),
    PHX(mapOf(AddrMode.NONE to 0xda)),
    PHY(mapOf(AddrMode.NONE to 0x5a)),
    PLA(mapOf(AddrMode.NONE to 0x68)),
    PLP(mapOf(AddrMode.NONE to 0x28)),
    PLX(mapOf(AddrMode.NONE to 0xfa)),
    PLY(mapOf(AddrMode.NONE to 0x7a)),
    RMB0(mapOf(AddrMode.ADDR8 to 0x07)),
    RMB1(mapOf(AddrMode.ADDR8 to 0x17)),
    RMB2(mapOf(AddrMode.ADDR8 to 0x27)),
    RMB3(mapOf(AddrMode.ADDR8 to 0x37)),
    RMB4(mapOf(AddrMode.ADDR8 to 0x47)),
    RMB5(mapOf(AddrMode.ADDR8 to 0x57)),
    RMB6(mapOf(AddrMode.ADDR8 to 0x67)),
    RMB7(mapOf(AddrMode.ADDR8 to 0x77)),
    ROL(mapOf(
        AddrMode.NONE to 0x2a, AddrMode.ADDR8 to 0x26, AddrMode.ADDR16 to 0x2e,
        AddrMode.IDX8X to 0x36, AddrMode.IDX16X to 0x3e
    )),
    ROR(mapOf(
        AddrMode.NONE to 0x6a, AddrMode.ADDR8 to 0x66, AddrMode.ADDR16 to 0x6e,
        AddrMode.IDX8X to 0x76, AddrMode.IDX16X to 0x7e
    )),
    RTI(mapOf(AddrMode.NONE to 0x40)),
    RTS(mapOf(AddrMode.NONE to 0x60)),
    SBC(mapOf(
        AddrMode.XIND8 to 0xe1, AddrMode.ADDR8 to 0xe5, AddrMode.IMM to 0xe9,
        AddrMode.ADDR16 to 0xed, AddrMode.INDIRECT8Y to 0xf1, AddrMode.INDIRECT8 to 0xf2,
        AddrMode.IDX8X to 0xf5, AddrMode.IDX16Y to 0xf9, AddrMode.IDX16X to 0xfd
    )),
    SEC(mapOf(AddrMode.NONE to 0x38)),
    SED(mapOf(AddrMode.NONE to 0xf8)),
    SEI(mapOf(AddrMode.NONE to 0x78)),
    SMB0(mapOf(AddrMode.ADDR8 to 0x87)),
    SMB1(mapOf(AddrMode.ADDR8 to 0x97)),
    SMB2(mapOf(AddrMode.ADDR8 to 0xa7)),
    SMB3(mapOf(AddrMode.ADDR8 to 0xb7)),
    SMB4(mapOf(AddrMode.ADDR8 to 0xc7)),
    SMB5(mapOf(AddrMode.ADDR8 to 0xd7)),
    SMB6(mapOf(AddrMode.ADDR8 to 0xe7)),
    SMB7(mapOf(AddrMode.ADDR8 to 0xf7)),
    STA(mapOf(
        AddrMode.XIND8 to 0x81, AddrMode.ADDR8 to 0x85, AddrMode.ADDR16 to 0x8d,
        AddrMode.INDIRECT8Y to 0x91, AddrMode.INDIRECT8 to 0x92, AddrMode.IDX8X to 0x95,
        AddrMode.IDX16Y to 0x99, AddrMode.IDX16X to 0x9d
    )),
    STP(mapOf(AddrMode.NONE to 0xdb)),
    STX(mapOf(AddrMode.ADDR8 to 0x86, AddrMode.ADDR16 to 0x8e, AddrMode.IDX8Y to 0x96)),
    STY(mapOf(AddrMode.ADDR8 to 0x84, AddrMode.ADDR16 to 0x8c, AddrMode.IDX8X to 0x94)),
    STZ(mapOf(
        AddrMode.ADDR8 to 0x64, AddrMode.ADDR16 to 0x9c,
        AddrMode.IDX8X to 0x74, AddrMode.IDX16X to 0x9e
    )),
    TAX(mapOf(AddrMode.NONE to 0xaa)),
    TAY(mapOf(AddrMode.NONE to 0xa8)),
    TRB(mapOf(AddrMode.ADDR8 to 0x14, AddrMode.ADDR16 to 0x1c)),
    TSB(mapOf(AddrMode.ADDR8 to 0x04, AddrMode.ADDR16 to 0x0c)),
    TSX(mapOf(AddrMode.NONE to 0xba)),
    TXA(mapOf(AddrMode.NONE to 0x8a)),
    TXS(mapOf(AddrMode.NONE to 0x9a)),
    TYA(mapOf(AddrMode.NONE to 0x98)),
    WAI(mapOf(AddrMode.NONE to 0xcb));

    override fun compile(out: CompilerOutput, vararg args: AsmArg) {
        val resolved = resolve(args)
        out.addByte(resolved.opcode)
        when (resolved.mode) {
            AddrMode.NONE -> {}
            AddrMode.ADDR8REL -> {
                out.addByte(resolved.value and 0xff)
                out.addByte(resolved.rel and 0xff)
            }

            AddrMode.ADDR16, AddrMode.IDX16X, AddrMode.IDX16Y,
            AddrMode.INDIRECT16, AddrMode.XIND16 -> out.addWord(resolved.value)
            else -> out.addByte(resolved.value and 0xff)
        }
    }

    override fun size(vararg args: AsmArg): Int = resolve(args).mode.bytes

    override fun str(vararg args: AsmArg): String {
        val name = this.toString().lowercase()
        if (args.isEmpty()) {
            return name
        }
        return name + "\t" + args.joinToString(", ")
    }

    private data class Resolved(val mode: AddrMode, val opcode: Int, val value: Int, val rel: Int = 0)

    private fun resolve(args: Array<out AsmArg>): Resolved {
        if (AddrMode.ADDR8REL in forms) {
            // BBR/BBS: zero page address + relative offset
            checkArgsSize(2, *args)
            val addr = checkNumber(args[0], 0xff)
            val rel = checkNumber(args[1], 127, -128)
            return Resolved(AddrMode.ADDR8REL, forms.getValue(AddrMode.ADDR8REL), addr, rel)
        }

        if (args.isEmpty()) {
            val opcode = forms[AddrMode.NONE] ?: throw AsmCompileException("Argument expected")
            return Resolved(AddrMode.NONE, opcode, 0)
        }
        checkArgsSize(1, *args)

        val (mode, value) = when (val arg = args[0]) {
            is ArgImm -> AddrMode.IMM to arg.value

            is ArgIndexedX -> {
                val mode = if (arg.value <= 0xff) AddrMode.IDX8X else AddrMode.IDX16X
                mode to arg.value
            }

            is ArgIndexedY -> {
                val mode = if (arg.value <= 0xff) AddrMode.IDX8Y else AddrMode.IDX16Y
                mode to arg.value
            }

            is ArgIndirectX -> AddrMode.XIND8 to arg.value
            is ArgIndirectY -> AddrMode.INDIRECT8Y to arg.value
            is ArgIndirect -> AddrMode.INDIRECT16 to arg.value

            is ArgNumber, is ArgLabel, is DeferredNumberArg ->
                if (AddrMode.REL in forms) {
                    AddrMode.REL to checkNumber(arg, 127, -128)
                } else {
                    val addr = checkNumber(arg, 0xffff)
                    val mode = if (addr <= 0xff) AddrMode.ADDR8 else AddrMode.ADDR16
                    mode to addr
                }

            else -> throw AsmCompileException("Wrong operand: $arg")
        }

        val (finalMode, opcode) = findOpcode(mode)
        checkModeRange(finalMode, value)
        return Resolved(finalMode, opcode, value)
    }

    private fun findOpcode(mode: AddrMode): Pair<AddrMode, Int> {
        forms[mode]?.let { return mode to it }
        val fallback = when (mode) {
            AddrMode.INDIRECT16 -> AddrMode.INDIRECT8
            AddrMode.XIND8 -> AddrMode.XIND16
            AddrMode.ADDR8 -> AddrMode.ADDR16
            AddrMode.IDX8Y -> AddrMode.IDX16Y
            else -> null
        }
        if (fallback != null) {
            forms[fallback]?.let { return fallback to it }
        }
        throw AsmCompileException("No instruction found for addressing mode: $mode")
    }

    private fun checkModeRange(mode: AddrMode, value: Int) {
        when (mode) {
            AddrMode.IMM -> checkRange(value, -128, 255)
            AddrMode.REL -> checkRange(value, -128, 127)
            AddrMode.ADDR8, AddrMode.IDX8X, AddrMode.IDX8Y, AddrMode.XIND8,
            AddrMode.INDIRECT8Y, AddrMode.INDIRECT8 -> checkRange(value, 0, 0xff)
            AddrMode.ADDR16, AddrMode.IDX16X, AddrMode.IDX16Y,
            AddrMode.INDIRECT16, AddrMode.XIND16 -> checkRange(value, 0, 0xffff)
            AddrMode.NONE, AddrMode.ADDR8REL -> {}
        }
    }

    companion object {
        private val map: Map<String, MOS6502Cmd> = buildMap()

        private fun buildMap(): Map<String, MOS6502Cmd> {
            val map = mutableMapOf<String, MOS6502Cmd>()
            for (v in MOS6502Cmd.entries) {
                map[v.name.lowercase()] = v
            }
            return map.toMap()
        }

        fun getByName(name: String): MOS6502Cmd? {
            return map[name.lowercase()]
        }
    }
}