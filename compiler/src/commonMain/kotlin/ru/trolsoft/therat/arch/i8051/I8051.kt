package ru.trolsoft.therat.arch.i8051

import ru.trolsoft.therat.arch.AsmCompileException
import ru.trolsoft.therat.arch.checkRange

private val instructions = setOf(
    "acall", "add", "addc", "ajmp", "anl", "cjne", "clr", "cpl", "da", "dec",
    "djnz", "div", "inc", "jmp", "jbc", "jb", "jnb", "jnz", "jz", "jc", "jnc",
    "lcall", "ljmp", "mov", "movc", "movx", "mul", "nop", "orl", "pop", "push",
    "ret", "reti", "rlc", "rl", "rrc", "rr", "setb", "sjmp", "subb", "swap",
    "xch", "xchd", "xrl"
)

private val registers = setOf("R0", "R1", "R2", "R3", "R4", "R5", "R6", "R7")

private val specialRegisters = setOf("A", "C", "AB", "DPTR")

fun is8051Instruction(s: String) = instructions.contains(s.lowercase())

fun is8051Register(s: String) = registers.contains(s.uppercase())

fun is8051SpecialRegister(s: String) = specialRegisters.contains(s.uppercase())

fun computeBitAddress(address: Int, bit: Int): Int {
    checkRange(bit, 0, 7)
    if (address >= 0x80) {
        if ((address and 0x07) != 0) {
            throw AsmCompileException("Not bit addressable")
        }
        return address + bit
    }
    if (address in 0x20..0x2f) {
        return ((address - 0x20) * 8) + bit
    }
    throw AsmCompileException("Not bit addressable")
}