package ru.trolsoft.therat.riscv.compile

import ru.trolsoft.compiler.compiler.CompilerException
import ru.trolsoft.compiler.compiler.errorUnsupportedOperation
import ru.trolsoft.compiler.compiler.errorWrongExpression
import ru.trolsoft.compiler.compiler.internalError
import ru.trolsoft.compiler.general.DataType
import ru.trolsoft.compiler.parser.CallArgumentNode
import ru.trolsoft.compiler.parser.FunctionCallNode
import ru.trolsoft.compiler.parser.IdentifierNode
import ru.trolsoft.compiler.parser.Node
import ru.trolsoft.compiler.parser.NumberNode
import ru.trolsoft.compiler.parser.VariableNode
import ru.trolsoft.therat.riscv.RiscvRatCompiler

/**
 * RISC-V builtins. The AVR-specific `high`/`low` helpers have no meaning on a
 * 32-bit unified-address-space target and are deliberately not listed here —
 * they fall through to the regular procedure lookup.
 */

private val builtins = setOf("sizeof", "bitmask")

fun FunctionCallNode.isBuiltin(): Boolean = builtins.contains(name)

fun FunctionCallNode.compileBuiltin(compiler: RiscvRatCompiler): Node {
    when (name) {
        "sizeof" -> return compiler.compileSizeOf(this)
        "bitmask" -> return compiler.compileBitmask(this)
    }
    internalError()
}

fun RiscvRatCompiler.compileSizeOf(func: FunctionCallNode): Node {
    if (func.args.size != 1) {
        throw CompilerException("One argument expected but ${func.args.size} found", func.getLocation())
    }
    when (val arg = resolveArg((func.args.first() as CallArgumentNode).expr)) {
        is VariableNode -> {
            val v = arg.variable
            val size = if (v.dataType == DataType.STRUCTURED) {
                val s = structures[v.structName]
                    ?: throw CompilerException("Unknown struct type: ${v.structName}", arg.getLocation())
                s.getSize()
            } else {
                v.ramSize()
            }
            return NumberNode(func.getLocation(), size)
        }
        is IdentifierNode -> {
            // Procedure sizes are only known after the procedure is compiled;
            // deferred sizeof resolution is not supported in v1.
            errorUnsupportedOperation(arg)
        }
        else -> errorWrongExpression(func)
    }
}

fun RiscvRatCompiler.compileBitmask(func: FunctionCallNode): NumberNode {
    var res = 0
    for (arg in func.args) {
        val expr = (arg as CallArgumentNode).expr
        val value = calculateConst(expr)
        if (value !in 0..31) {
            throw CompilerException("Invalid bit number (0..31 expected): $value", arg.getLocation())
        }
        res = res or (1 shl value)
    }
    return NumberNode(func.getLocation(), res, 2)
}