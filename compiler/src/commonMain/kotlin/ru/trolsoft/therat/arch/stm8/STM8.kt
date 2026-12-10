package ru.trolsoft.therat.arch.stm8

private val instructions = setOf(
    "adc", "add", "addw", "and", "bccm", "bcp", "bcpl", "break", "bres", "bset",
    "btjf", "btjt", "call", "callf", "callr", "ccf", "clr", "clrw", "cp", "cpw",
    "cpl", "cplw", "dec", "decw", "div", "divw", "exg", "exgw", "halt", "inc",
    "incw", "int", "iret", "jp", "jpf", "jra", "jrc", "jreq", "jrf", "jrh", "jrih",
    "jril", "jrm", "jrmi", "jrnc", "jrne", "jrnh", "jrnm", "jrnv", "jrpl", "jrsge",
    "jrsgt", "jrsle", "jrslt", "jrt", "jruge", "jrugt", "jrule", "jrult", "jrv",
    "ld", "ldf", "ldw", "mov", "mul", "neg", "negw", "nop", "or", "pop", "popw",
    "push", "pushw", "rcf", "ret", "retf", "rim", "rlc", "rlcw", "rlwa", "rrc",
    "rrcw", "rrwa", "rvf", "sbc", "scf", "sim", "sll", "sllw", "sla", "slaw", "sra", "sraw",
    "srl", "srlw", "sub", "subw", "swap", "swapw", "tnz", "tnzw", "trap", "wfe",
    "wfi", "xor"
)

private val registers = setOf("A", "X", "Y", "XL", "YL", "XH", "YH", "CC", "SP")

fun isStm8Instruction(s: String) = instructions.contains(s.lowercase())

fun isStm8Register(s: String) = registers.contains(s.uppercase())