package ru.trolsoft.therat.arch.riscv

private val instructions = setOf(
    "lui", "auipc", "jal", "jalr",
    "beq", "bne", "blt", "bge", "bltu", "bgeu",
    "lb", "lh", "lw", "lbu", "lhu", "sb", "sh", "sw",
    "addi", "slti", "sltiu", "xori", "ori", "andi",
    "slli", "srli", "srai",
    "add", "sub", "sll", "slt", "sltu", "xor", "srl", "sra", "or", "and",
    "mul", "mulh", "mulhsu", "mulhu", "div", "divu", "rem", "remu",
    "fence", "fence.i", "ecall", "ebreak",
    "csrrw", "csrrs", "csrrc", "csrrwi", "csrrsi", "csrrci",
    "csrr", "csrw", "csrs", "csrc", "csrwi", "csrsi", "csrci",
    "nop", "mv", "not", "neg", "seqz", "snez", "sltz", "sgtz",
    "beqz", "bnez", "blez", "bgez", "bltz", "bgtz", "bgt", "ble", "bgtu", "bleu",
    "ret", "j", "jr"
)

private val registers = setOf(
    "ZERO", "RA", "SP", "GP", "TP",
    "T0", "T1", "T2", "S0", "S1",
    "A0", "A1", "A2", "A3", "A4", "A5", "A6", "A7",
    "S2", "S3", "S4", "S5", "S6", "S7", "S8", "S9", "S10", "S11",
    "T3", "T4", "T5", "T6"
)

fun isRiscvInstruction(s: String) = instructions.contains(s.lowercase())

fun isRiscvRegister(s: String) = registers.contains(s.uppercase())