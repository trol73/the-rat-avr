package ru.trolsoft.therat.riscv

import ru.trolsoft.therat.arch.riscv.isRiscvInstruction
import ru.trolsoft.therat.arch.riscv.isRiscvRegister
import ru.trolsoft.therat.lang.Scanner

private val keywords = setOf(
    "proc", "var", "extern", "if", "else", "goto", "loop", "break", "continue", "as", "do", "while",
    "return", "use", "reuse", "inline", "saveregs", "struct", "union", "typedef", "absolute", "const", "template"
)

private val dataTypes = setOf(
    "byte", "word", "dword", "qword", "ptr",
    "uint8_t", "uint16_t", "uint32_t", "uint64_t", "int8_t", "int16_t", "int32_t", "int64_t", "char"
)

class RiscvScanner : Scanner() {
    override fun isAssemblerInstruction(s: String): Boolean = isRiscvInstruction(s)

    override fun isDataType(s: String): Boolean = dataTypes.contains(s)

    override fun isKeyword(s: String): Boolean = keywords.contains(s)

    override fun isRegister(s: String): Boolean = isRiscvRegister(s)

    override fun checkKeyword(name: String, firstLineToken: Boolean, assemblerLine: Boolean): Boolean {
        return !assemblerLine
    }
}