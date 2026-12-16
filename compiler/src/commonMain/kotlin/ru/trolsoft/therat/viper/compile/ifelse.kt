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
        node.elseBlock != null -> {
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
    thenBlock: Node,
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


private fun ViperRatCompiler.containsPinRef(node: Node): Boolean = when (node) {
    is IdentifierNode -> isPinRef(node.name)
    is PrefixOperNode -> containsPinRef(node.expression)
    is BinaryOperNode -> containsPinRef(node.left) || containsPinRef(node.right)
    else -> false
}

/**
 * Resolves an if-condition. Pin references are kept as identifiers
 * (instead of being folded into numbers) so that the leaf condition
 * compiler can emit jps/jpc for them. Conditions without pins are
 * resolved as usual.
 */
internal fun ViperRatCompiler.resolveCondArg(node: Node): Node {
    if (!containsPinRef(node)) return resolveArg(node)
    return when (node) {
        is IdentifierNode -> if (isPinRef(node.name)) node else resolveArg(node)
        is PrefixOperNode -> PrefixOperNode(node.getLocation(), node.operator, resolveCondArg(node.expression))
        is BinaryOperNode -> BinaryOperNode(node.getLocation(), node.operator, resolveCondArg(node.left), resolveCondArg(node.right))
        else -> resolveArg(node)
    }
}

fun ViperRatCompiler.resolveConditionAndBreakAndContinue(ifNode: IfNode): IfNode {
    val thenBlock = tryUnpackCompoundStmt(ifNode.thenBlock)
    val elseBlock = if (ifNode.elseBlock != null ) tryUnpackCompoundStmt(ifNode.elseBlock) else ifNode.elseBlock
    val cond = resolveCondArg(ifNode.cond)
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
    val label = (node.thenBlock as GotoNode).label

    when (val raw = node.cond) {
        is IdentifierNode -> if (isPinRef(raw.name)) {
            compilePinJump("jps", pinNumber(raw.name), label, node.getLocation())
            return
        }
        is PrefixOperNode -> {
            val expr = raw.expression as? IdentifierNode
            if (raw.operator == Operator.LOGICAL_NOT && expr != null && isPinRef(expr.name)) {
                compilePinJump("jpc", pinNumber(expr.name), label, node.getLocation())
                return
            }
        }
        else -> {}
    }

    val cond = resolveArg(node.cond)

    val signed = cond is SignedCastNode
    var condition = if (cond is SignedCastNode) {
        cond.expr
    } else {
        cond
    }

    // Handle NOT-wrapped conditions: track negation for AND_ASSIGN, invert comparison operators
    var wasNegated = false
    if (condition is PrefixOperNode && condition.operator == Operator.LOGICAL_NOT) {
        wasNegated = true
        val inner = condition.expression
        if (inner is BinaryOperNode) {
            condition = BinaryOperNode(
                inner.getLocation(),
                inner.operator.invertOperator(),
                inner.left,
                inner.right
            )
        }
    }

    when {
        condition is BinaryOperNode -> {
            when (condition.operator) {
                Operator.EQ, Operator.NOT_EQ, Operator.GREAT, Operator.GREAT_EQ, Operator.LESS, Operator.LESS_EQ -> {
                    val left = resolveArg(condition.left)
                    val right = resolveArg(condition.right)
                    when {
                        left is RegisterNode && right is NumberNode -> {
                            compileIfRegValue(condition.operator, left, right, label, signed, node.getLocation())
                        }
                        left is RegisterNode && right is RegisterNode -> {
                            compileIfRegReg(condition.operator, left, right, label, signed, node.getLocation())
                        }
                        else -> errorUnexpectedExpression(condition)
                    }
                }
                Operator.AND_ASSIGN, Operator.OR_ASSIGN, Operator.XOR_ASSIGN -> {
                    compileAssignOpJump(condition, label, wasNegated)
                }
                else -> errorUnexpectedExpression(condition)
            }
        }
        else -> errorUnexpectedExpression(condition)
    }
}

private fun Operator.invertOperator(): Operator =
    when (this) {
        Operator.EQ -> Operator.NOT_EQ
        Operator.NOT_EQ -> Operator.EQ
        Operator.GREAT -> Operator.LESS_EQ
        Operator.GREAT_EQ -> Operator.LESS
        Operator.LESS -> Operator.GREAT_EQ
        Operator.LESS_EQ -> Operator.GREAT
        else -> this
    }

private fun ViperRatCompiler.compileAssignOpJump(binop: BinaryOperNode, label: String, negated: Boolean) {
    // Delegate expression compilation (andi/ori/xori) to compileBinaryOp, then jump based on negation.
    compileBinaryOp(binop)
    // jz if positive (bit NOT set), jnz if negated (bit IS set)
    compileAsmLabel(if (negated) "jnz" else "jz", label, binop.getLocation())
}

private fun ViperRatCompiler.compileFallbackIf(cond: Node, endLabel: String, loc: SourceLocation) {
    // Wrap in NOT and delegate to existing compileIf logic (cmpi + jump).
    val ifGotoNode = IfNode(
        loc,
        PrefixOperNode(cond.getLocation(), Operator.LOGICAL_NOT, cond),
        GotoNode(loc, endLabel),
        null
    )
    compileIf(ifGotoNode)
}


private fun ViperRatCompiler.compileIfRegValue(operator: Operator, left: RegisterNode, right: NumberNode, label: String,
                                               signed: Boolean, location: SourceLocation) {
    if (left.isR0()) {
        when (operator) {
            Operator.EQ -> {
                if (right.value == 0) {
                    compileAsmRegReg("and", left, left, location)
                } else {
                    compileAsmRegNum("cmpi", left, right, location)
                }
                compileAsmLabel("jz", label, location)
            }
            Operator.NOT_EQ -> {
                if (right.value == 0) {
                    compileAsmRegReg("and", left, left, location)
                } else {
                    compileAsmRegNum("cmpi", left, right, location)
                }
                compileAsmLabel("jnz", label, location)
            }
            Operator.GREAT_EQ -> {
                // unsigned: r0 >= right  ->  cmpi r0, right; jnc label
                compileAsmRegNum("cmpi", left, right, location)
                compileAsmLabel("jnc", label, location)
            }
            Operator.LESS -> {
                // unsigned: r0 < right  ->  cmpi r0, right; jc label
                compileAsmRegNum("cmpi", left, right, location)
                compileAsmLabel("jc", label, location)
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

private fun ViperRatCompiler.compileIfRegReg(operator: Operator, left: RegisterNode, right: RegisterNode, label: String,
                                               signed: Boolean, location: SourceLocation) {

    if (!left.isLowerReg() && !right.isLowerReg()) {
        errorUnexpectedExpression(left)
    }
    if (!left.isR0() && !right.isR0()) {
        errorUnexpectedExpression(left)
    }
    when (operator) {
        Operator.EQ -> {
            if (right.isR0()) {
                compileAsmRegReg("cmp", left, right, location)
            } else {
                compileAsmRegReg("cmp", right, left, location)
            }
            compileAsmLabel("jz", label, location)
        }
        Operator.NOT_EQ -> {
            if (right.isR0()) {
                compileAsmRegReg("cmp", left, right, location)
            } else {
                compileAsmRegReg("cmp", right, left, location)
            }
            compileAsmLabel("jnz", label, location)
        }
        Operator.GREAT_EQ -> {
            // unsigned: r0 >= right  ->  cmpi r0, right; jnc label
            if (right.isR0()) {
                compileAsmRegReg("cmp", left, right, location)
            } else {
                errorUnexpectedExpression(left)
            }
            compileAsmLabel("jnc", label, location)
        }
        Operator.LESS -> {
            // unsigned: r0 < right  ->  cmpi r0, right; jc label
            if (right.isR0()) {
                compileAsmRegReg("cmp", left, right, location)
            } else {
                errorUnexpectedExpression(left)
            }
            compileAsmLabel("jc", label, location)
        }

        else -> errorUnexpectedExpression(left)
    }

}

private fun ViperRatCompiler.compileIfWithoutElse(cond: Node, thenBlock: Node, loc: SourceLocation) {
    val endLabel = resolveProcLabel("if_end", loc, true)

    // Handle AND/OR/XOR_ASSIGN by delegating to a single helper method.
    val resolved = resolveArg(cond)
    when (resolved) {
        is PrefixOperNode -> {
            // Handle !(r0 op= bitmask(N)) — negated assign
            if (resolved.operator == Operator.LOGICAL_NOT && resolved.expression is BinaryOperNode) {
                val inner = resolved.expression
                if (inner.operator == Operator.AND_ASSIGN || inner.operator == Operator.OR_ASSIGN || inner.operator == Operator.XOR_ASSIGN) {
                    compileAssignOpJump(inner, endLabel, negated = true)
                } else {
                    compileFallbackIf(cond, endLabel, loc)
                }
            } else {
                compileFallbackIf(cond, endLabel, loc)
            }
        }

        is BinaryOperNode -> {
            when (resolved.operator) {
                Operator.AND_ASSIGN, Operator.OR_ASSIGN, Operator.XOR_ASSIGN -> {
                    compileAssignOpJump(resolved, endLabel, negated = false)
                }

                else -> {
                    compileFallbackIf(cond, endLabel, loc)
                }
            }
        }

        else -> {
            compileFallbackIf(cond, endLabel, loc)
        }
    }

    compileNode(thenBlock)
    addLabel(endLabel, loc)
    // if (expr) {
    //    b1
    // }
    // if (!expr) goto end
    //   b1
    // end:
}
