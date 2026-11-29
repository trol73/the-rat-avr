package ru.trolsoft.therat.viper.compile

import ru.trolsoft.compiler.compiler.*
import ru.trolsoft.compiler.compiler.errorParentCycleNotFound
import ru.trolsoft.compiler.compiler.errorUnexpectedExpression
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.therat.viper.ViperRatCompiler


internal fun ViperRatCompiler.compileIf(ifNode: IfNode) {
    val node = resolveConditionAndBreakAndContinue(ifNode)

    when {
        node.thenBlock is GotoNode -> {
            compileIfGoto(node)
        }
        node.hasEmptyElseBlock() -> {
            compileIfWithoutElse(node.cond, tryUnpackCompoundStmt(node.thenBlock), node.getLocation())
        }
        node.hasEmptyThenBlock() && node.hasNotEmptyElseBlock() -> {
            compileIfWithEmptyThenBlock(node)
        }
        node.thenBlock is CompoundStmt && node.elseBlock != null -> {
            compileFullIfElse(node, node.thenBlock, node.elseBlock)
        }
        else -> {
            errorWrongExpression(node)
        }
    }
    // if (expr) goto
    // if (expr) single_op
    // if (expr) {
    // }
    // if (expr) {
    //    b1
    // } else {
    //    b2
    // }
}

private fun ViperRatCompiler.compileFullIfElse(
    node: IfNode,
    thenBlock: CompoundStmt,
    elseBlock: Node
) {
    val elseLabel = resolveProcLabel("if_else", node.getLocation(), true)
    val endLabel = resolveProcLabel("if_end", node.getLocation(), true)
    val ifGotoNode = IfNode(
        node.getLocation(),
        PrefixOperNode(node.cond.getLocation(), Operator.LOGICAL_NOT, node.cond),
        GotoNode(node.getLocation(), elseLabel),
        null
    )
    compileIf(ifGotoNode)
    compileNode(thenBlock)
    compileAsmLabel("jmp", endLabel, thenBlock.getLocation())
    addLabel(elseLabel, node.getLocation())
    compileNode(elseBlock)
    addLabel(endLabel, node.getLocation())
    // if (expr) {
    //    b1
    // } else {
    //    b2
    // }
    // if (!expr) goto l2
    //   b1
    //   goto end
    // l2:
    //   b2
    // end:
    //} else if (node.cond is RegisterBitNode && node.thenBlock is AssemblerInstrNode && node.thenBlock.getInstructionSize() == 2 && node.elseBlock == null) {
}

private fun ViperRatCompiler.compileIfGoto(node: IfNode) {
    val baseLabel = resolveProcLabel("if", node.getLocation(), true)
    val decomposed = mutableListOf<Node>()
    decomposeIf(node, baseLabel, decomposed)
    for (n in decomposed) {
        when (n) {
            is LabelNode ->
                addLabel(n.name, n.getLocation())

            is IfNode ->
                compileSimpleIfGoto(n)

            else ->
                internalError()
        }
    }
}

private fun ViperRatCompiler.compileIfWithEmptyThenBlock(node: IfNode) {
    val endLabel = resolveProcLabel("if_end", node.getLocation(), true)
    val ifGotoNode = IfNode(
        node.getLocation(),
        node.cond,
        GotoNode(node.getLocation(), endLabel),
        null
    )
    compileIf(ifGotoNode)
    compileNode(tryUnpackCompoundStmt(node.elseBlock!!))
    addLabel(endLabel, node.getLocation())
    // if (expr) {
    // } else {
    //   b2
    // }
    // if (expr) goto end
    //   b2
    // end:
}


fun ViperRatCompiler.resolveConditionAndBreakAndContinue(ifNode: IfNode): IfNode {
    val thenBlock = tryUnpackCompoundStmt(ifNode.thenBlock)
    val elseBlock = if (ifNode.elseBlock != null ) tryUnpackCompoundStmt(ifNode.elseBlock) else ifNode.elseBlock
    val cond = resolveArg(ifNode.cond).let { resolved ->
        // Handle NOT-wrapped conditions (from inverted if-else)
        if (resolved is PrefixOperNode && resolved.operator == Operator.LOGICAL_NOT) {
            resolveArg(resolved.expression)
        } else {
            resolved
        }
    }
    val resolvedThen = when (thenBlock) {
        is BreakNode -> {
            val endLabel = getCycleEndLabel() ?: errorParentCycleNotFound(thenBlock)
            GotoNode(thenBlock.getLocation(), endLabel)
        }
        is ContinueNode -> {
            val startLabel = getCycleStartLabel() ?: errorParentCycleNotFound(thenBlock)
            GotoNode(thenBlock.getLocation(), startLabel)
        }
        is BinaryOperNode -> {
            BinaryOperNode(thenBlock.getLocation(), thenBlock.operator, resolveArg(thenBlock.left), resolveArg(thenBlock.right))
        }
        else -> thenBlock
    }
    val resolvedElse = when (elseBlock) {
        is BreakNode -> {
            val endLabel = getCycleEndLabel() ?: errorParentCycleNotFound(elseBlock)
            GotoNode(elseBlock.getLocation(), endLabel)
        }
        is ContinueNode -> {
            val startLabel = getCycleStartLabel() ?: errorParentCycleNotFound(elseBlock)
            GotoNode(elseBlock.getLocation(), startLabel)
        }
        is BinaryOperNode -> {
            BinaryOperNode(elseBlock.getLocation(), elseBlock.operator, resolveArg(elseBlock.left), resolveArg(elseBlock.right))
        }
        else -> elseBlock
    }
    return IfNode(
        ifNode.getLocation(),
        cond,
        resolvedThen,
        resolvedElse
    )
}

private fun ViperRatCompiler.compileSimpleIfGoto(node: IfNode) {
    val cond = resolveArg(node.cond)
    val label = (node.thenBlock as GotoNode).label
    val thenLoc = node.thenBlock.getLocation()

    val signed = cond is SignedCastNode
    val condition = if (cond is SignedCastNode) {
        cond.expr
    } else {
        cond
    }
    when {
        condition is BinaryOperNode -> {
            val left = resolveArg(condition.left)
            val right = resolveArg(condition.right)
            when {
                left is RegisterNode && right is NumberNode -> {
                    compileIfRegValue(condition.operator, left, right, label, signed, node.getLocation())
                }
                else -> errorUnexpectedExpression(condition)
            }
        }
    }
}

private fun ViperRatCompiler.compileIfRegValue(operator: Operator, left: RegisterNode, right: NumberNode, label: String,
                                               signed: Boolean, location: SourceLocation) {
    if (left.isR0()) {
        when (operator) {
            Operator.EQ -> {
                compileAsmRegNum("cmpi", left, right, location)
                compileAsmLabel("jz", label, location)
            }
            Operator.NOT_EQ -> {
                compileAsmRegNum("cmpi", left, right, location)
                compileAsmLabel("jnz", label, location)
            }
            Operator.GREAT_EQ -> {
                // unsigned: r0 >= right  ->  cmpi r0, right; jc label
                compileAsmRegNum("cmpi", left, right, location)
                compileAsmLabel("jc", label, location)
            }
            Operator.LESS -> {
                // unsigned: r0 < right  ->  cmpi r0, right; jnc label
                compileAsmRegNum("cmpi", left, right, location)
                compileAsmLabel("jnc", label, location)
            }
            Operator.GREAT -> {
                // r0 > right  <=>  r0 >= right + 1
                compileIfRegValue(Operator.GREAT_EQ, left, NumberNode(right.getLocation(), right.value + 1), label, signed, location)
            }
            Operator.LESS_EQ -> {
                // r0 <= right  <=>  r0 < right + 1
                compileIfRegValue(Operator.LESS, left, NumberNode(right.getLocation(), right.value + 1), label, signed, location)
            }
            else -> errorUnexpectedExpression(left)
        }
    } else {
        errorUnexpectedExpression(left)
    }

}

private fun ViperRatCompiler.compileIfWithoutElse(cond: Node, thenBlock: Node, loc: SourceLocation) {
    when {
        (thenBlock is CompoundStmt || thenBlock is BinaryOperNode) -> {
            val endLabel = resolveProcLabel("if_end", loc, true)
            val ifGotoNode = IfNode(
                loc,
                PrefixOperNode(cond.getLocation(), Operator.LOGICAL_NOT, cond),
                GotoNode(loc, endLabel),
                null
            )
            compileIf(ifGotoNode)
            compileNode(thenBlock)
            addLabel(endLabel, loc)
            // if (expr) {
            //    b1
            // }
            // if (!expr) goto end
            //   b1
            // end:
        }

//        cond is RegisterBitNode && isSingleInstructionNode(thenBlock) -> {
//            compileIfRegisterBitExpression(cond, false)
//            compileNode(thenBlock)
//        }
        else -> errorUnexpectedExpression(thenBlock)
    }
}
