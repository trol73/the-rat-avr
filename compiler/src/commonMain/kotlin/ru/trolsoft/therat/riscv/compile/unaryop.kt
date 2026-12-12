package ru.trolsoft.therat.riscv.compile

import ru.trolsoft.compiler.compiler.errorWrongExpression
import ru.trolsoft.compiler.parser.Operator
import ru.trolsoft.compiler.parser.PrefixOperNode
import ru.trolsoft.compiler.parser.SuffixOperNode
import ru.trolsoft.therat.riscv.RiscvRatCompiler

/**
 * Statement-level INC/DEC. The actual addi/load-modify-store logic lives in
 * [compileIncDec] (shared with expression-level `++x` / `x++`).
 */

internal fun RiscvRatCompiler.compilePrefixOp(node: PrefixOperNode) {
    when (node.operator) {
        Operator.INC, Operator.DEC -> compileIncDec(node.expression, node.operator, node.getLocation())
        else -> errorWrongExpression(node)
    }
}

internal fun RiscvRatCompiler.compileSuffixOp(node: SuffixOperNode) {
    when (node.operator) {
        Operator.INC, Operator.DEC -> compileIncDec(node.expression, node.operator, node.getLocation())
        else -> errorWrongExpression(node)
    }
}