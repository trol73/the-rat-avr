package ru.trolsoft.therat.riscv.compile

import ru.trolsoft.compiler.compiler.decomposeIf
import ru.trolsoft.compiler.compiler.errorParentCycleNotFound
import ru.trolsoft.compiler.compiler.errorWrongExpression
import ru.trolsoft.compiler.compiler.internalError
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.therat.arch.riscv.RiscvCmd
import ru.trolsoft.therat.riscv.RiscvRatCompiler

/**
 * Condition compilation strategy:
 *  - evaluate the condition expression into a temp register holding 0/1
 *    (or 0/non-zero for plain values);
 *  - branch against ZERO (`beq`/`bne`) to the target label.
 *
 * `&&` / `||` in goto-form are decomposed by the shared [decomposeIf]
 * into chains of simple if-goto nodes; each leaf becomes one branch.
 */

internal fun RiscvRatCompiler.compileIf(ifNode: IfNode) {
    val node = resolveCondition(ifNode)
    when {
        node.thenBlock is GotoNode -> compileIfGoto(node)
        node.hasEmptyElseBlock() -> compileIfWithoutElse(node)
        node.hasEmptyThenBlock() && node.hasNotEmptyElseBlock() -> compileIfWithEmptyThen(node)
        node.elseBlock != null -> compileFullIfElse(node)
        else -> errorWrongExpression(node)
    }
}

/** Resolve break/continue in the blocks and the condition itself. */
private fun RiscvRatCompiler.resolveCondition(ifNode: IfNode): IfNode {
    val thenBlock = tryUnpackCompoundStmt(ifNode.thenBlock)
    val elseBlock = ifNode.elseBlock?.let { tryUnpackCompoundStmt(it) }
    val cond = resolveArg(ifNode.cond)
    return IfNode(
        ifNode.getLocation(),
        cond,
        resolveBlockJump(thenBlock),
        elseBlock?.let { resolveBlockJump(it) }
    )
}

private fun RiscvRatCompiler.resolveBlockJump(block: Node): Node =
    when (block) {
        is BreakNode -> GotoNode(block.getLocation(), getCycleEndLabel() ?: errorParentCycleNotFound(block))
        is ContinueNode -> GotoNode(block.getLocation(), getCycleStartLabel() ?: errorParentCycleNotFound(block))
        else -> block
    }

private fun RiscvRatCompiler.compileIfWithoutElse(node: IfNode) {
    val endLabel = resolveProcLabel("if_end", node.getLocation(), true)
    val condReg = evalExpr(node.cond, node.getLocation())
    // Skip the body when the condition is false.
    compileBranch(RiscvCmd.BEQ, condReg, endLabel, node.getLocation())
    freeTemp(condReg)
    compileNode(node.thenBlock)
    addLabel(endLabel, node.getLocation())
    // if (cond) { b1 }  ->  bnez cond, @body; @end: ...
    //                    b<cond==0> end
    //                      b1
    //                 end:
}

private fun RiscvRatCompiler.compileIfWithEmptyThen(node: IfNode) {
    val endLabel = resolveProcLabel("if_end", node.getLocation(), true)
    val ifGotoNode = IfNode(
        node.getLocation(),
        node.cond,
        GotoNode(node.getLocation(), endLabel),
        null
    )
    compileIf(ifGotoNode)
    compileNode(node.elseBlock!!)
    addLabel(endLabel, node.getLocation())
    // if () { } else { b2 }  ->  if (cond) goto end; b2; end:
}

private fun RiscvRatCompiler.compileFullIfElse(node: IfNode) {
    val elseLabel = resolveProcLabel("if_else", node.getLocation(), true)
    val endLabel = resolveProcLabel("if_end", node.getLocation(), true)
    val ifGotoNode = IfNode(
        node.getLocation(),
        PrefixOperNode(node.cond.getLocation(), Operator.LOGICAL_NOT, node.cond),
        GotoNode(node.getLocation(), elseLabel),
        null
    )
    compileIf(ifGotoNode)
    compileNode(node.thenBlock)
    compileJump(endLabel, node.getLocation())
    addLabel(elseLabel, node.getLocation())
    compileNode(node.elseBlock!!)
    addLabel(endLabel, node.getLocation())
    // if (!cond) goto else; then; goto end; else: else-block; end:
}

private fun RiscvRatCompiler.compileIfGoto(node: IfNode) {
    val baseLabel = resolveProcLabel("if", node.getLocation(), true)
    val decomposed = mutableListOf<Node>()
    decomposeIf(node, baseLabel, decomposed)
    for (n in decomposed) {
        when (n) {
            is LabelNode -> addLabel(n.name, n.getLocation())
            is IfNode -> compileSimpleIfGoto(n)
            else -> internalError()
        }
    }
}

private fun RiscvRatCompiler.compileSimpleIfGoto(node: IfNode) {
    val label = (node.thenBlock as GotoNode).label
    var cond = node.cond
    var negated = false
    if (cond is PrefixOperNode && cond.operator == Operator.LOGICAL_NOT) {
        negated = true
        cond = cond.expression
    }
    val condReg = evalExpr(cond, node.getLocation())
    // negated: jump when cond == 0; plain: jump when cond != 0
    compileBranch(if (negated) RiscvCmd.BEQ else RiscvCmd.BNE, condReg, label, node.getLocation())
    freeTemp(condReg)
}