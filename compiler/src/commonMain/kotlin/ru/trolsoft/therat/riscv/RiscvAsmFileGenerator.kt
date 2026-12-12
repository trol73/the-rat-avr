package ru.trolsoft.therat.riscv

import ru.trolsoft.compiler.generator.AsmFileGenerator
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.therat.arch.AsmArg
import ru.trolsoft.therat.arch.AsmCmd

/**
 * Assembly listing generator for RISC-V.
 *
 * The base [AsmFileGenerator] prints at most two operands (it was written for
 * two-operand architectures); RISC-V instructions have up to three, so this
 * subclass prints every operand.
 */
class RiscvAsmFileGenerator : AsmFileGenerator() {

    override fun buildCommand(loc: SourceLocation, cmd: AsmCmd, vararg args: AsmArg): StringBuilder {
        val sb = StringBuilder()
        sb.append('\t').append(cmd.str())
        if (args.isNotEmpty()) {
            sb.append(' ')
            while (sb.length < 8) {
                sb.append(' ')
            }
            sb.append(resolveArgName(args[0]))
            for (i in 1 until args.size) {
                sb.append(", ")
                sb.append(resolveArgName(args[i]))
            }
        }
        return sb
    }
}