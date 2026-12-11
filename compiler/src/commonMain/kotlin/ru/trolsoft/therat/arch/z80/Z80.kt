package ru.trolsoft.therat.arch.z80

private val instructions = setOf(
    "adc", "add", "and", "bit", "call", "ccf", "cp", "cpd", "cpdr", "cpi", "cpir",
    "cpl", "daa", "dec", "di", "djnz", "ei", "ex", "exx", "halt", "im", "in", "inc",
    "ind", "indr", "ini", "inir", "jp", "jr", "ld", "ldd", "lddr", "ldi", "ldir",
    "neg", "nop", "or", "otdr", "otir", "out", "outd", "outi", "pop", "push", "res",
    "ret", "reti", "retn", "rl", "rla", "rlc", "rlca", "rld", "rr", "rra", "rrc",
    "rrca", "rrd", "rst", "sbc", "scf", "set", "sla", "sll", "sra", "srl", "sub", "xor"
)

private val registers = setOf("A", "B", "C", "D", "E", "H", "L", "HL", "IXH", "IXL", "IYH", "IYL")
private val registerPairs = setOf("BC", "DE", "HL", "SP", "AF", "IX", "IY")
private val conditions = setOf("NZ", "Z", "NC", "C", "PO", "PE", "P", "M")

fun isZ80Instruction(s: String) = instructions.contains(s.lowercase())

fun isZ80Register(s: String) = registers.contains(s.uppercase())

fun isZ80Pair(s: String) = registerPairs.contains(s.uppercase())

fun isZ80Condition(s: String) = conditions.contains(s.uppercase())