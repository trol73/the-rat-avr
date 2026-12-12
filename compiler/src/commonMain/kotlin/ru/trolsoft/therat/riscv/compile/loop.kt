package ru.trolsoft.therat.riscv.compile

import ru.trolsoft.compiler.compiler.errorUnsupportedOperation
import ru.trolsoft.compiler.general.CycleBlock
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.therat.arch.ArgNumber
import ru.trolsoft.therat.arch.riscv.RiscvCmd
import ru.trolsoft.therat.riscv.RiscvRatCompiler

/**
 * RAT loops are do-while shaped (the condition, when present, is tested at
 * the bottom of the body — the same semantics as the AVR/Viper backends).
 *
 *  - `loop { body }`            — unconditional jump back to the start;
 *                                 a trailing `if (cond) break` is folded into
 *                                 a single back-branch;
 *  - `loop (reg)`               — `reg--` and branch-if-non-zero;
 *  - `loop ((reg = N))`         — counter idiom: assign once, then
 *                                 body / reg-- / branch-if-non-zero;
 *  - `loop (expr)`              — evaluate the expression at the bottom and
 *                                 branch while it is non-zero.
 */

internal fun RiscvRatCompiler.compileLoop(loop: LoopNode) {
    if (loop.cond == null) {
        val (cycle, until) = compileLoopBody(loop)
        when (until) {
            null -> compileJump(cycle.startLabel, loop.getLocation())
            else -> {
                // loop { if (cond) break; body } → body; if (!cond) goto start
                val revertedCondition = PrefixOperNode(
                    loop.getLocation(),
                    Operator.LOGICAL_NOT,
                    until
                )
                compileIf(IfNode(
                    loop.getLocation(),
                    revertedCondition,
                    GotoNode(loop.getLocation(), cycle.startLabel),
                    null
                ))
            }
        }
        // The end label is always emitted: a `break` in the middle of the body
        // references it even when no trailing if-break was folded.
        addLabel(cycle.endLabel, loop.getLocation())
        return
    }

    when (val condition = resolveArg(loop.cond)) {
        is BinaryOperNode if condition.operator == Operator.ASSIGN -> {
            compileBinaryOp(condition)
            val counter = resolveArg(condition.left)
            if (counter is RegisterNode) {
                val (cycle, _) = compileLoopBody(loop)
                compileDecAndBranch(counter, cycle.startLabel, loop.getLocation())
                addLabel(cycle.endLabel, loop.getLocation())
            } else {
                errorUnsupportedOperation(counter)
            }
        }

        is RegisterNode -> {
            val (cycle, _) = compileLoopBody(loop)
            compileDecAndBranch(condition, cycle.startLabel, loop.getLocation())
            addLabel(cycle.endLabel, loop.getLocation())
        }

        else -> {
            val (cycle, _) = compileLoopBody(loop)
            val condReg = evalExpr(loop.cond, loop.getLocation())
            compileBranch(RiscvCmd.BNE, condReg, cycle.startLabel, loop.getLocation())
            freeTemp(condReg)
            addLabel(cycle.endLabel, loop.getLocation())
        }
    }
}

private fun RiscvRatCompiler.compileDecAndBranch(reg: RegisterNode, startLabel: String, loc: SourceLocation) {
    val r = regArg(reg)
    emitCmd(loc, RiscvCmd.ADDI, null, r, r, ArgNumber(-1))
    compileBranch(RiscvCmd.BNE, r, startLabel, loc)
}

/**
 * Compiles the loop body with the cycle pushed, returning the cycle labels
 * and an optional folded `break` condition (trailing `if (cond) break`).
 */
private fun RiscvRatCompiler.compileLoopBody(loop: LoopNode): Pair<CycleBlock, Node?> {
    val startLabel = addProcLabel("loop", loop.getLocation(), true)
    val endLabel = resolveProcLabel("loopEnd", loop.getLocation(), true)
    val cycleRec = CycleBlock(startLabel, endLabel)
    cycles.push(cycleRec)

    val (body, until) = optimizeVoidConditionBody(loop.body)
    compileNode(body)
    cycles.pop()

    return cycleRec to until
}

private fun RiscvRatCompiler.optimizeVoidConditionBody(body: Node): Pair<Node, Node?> {
    if (body is CompoundStmt && !body.isEmpty()) {
        val lastIf = body.last()
        if (lastIf is IfNode) {
            val unpackedThen = tryUnpackCompoundStmt(lastIf.thenBlock)
            if (unpackedThen is BreakNode && lastIf.hasEmptyElseBlock()) {
                val cond = resolveArg(lastIf.cond)
                return body.removeLast() to cond
            }
        }
    }
    return body to null
}

private fun CompoundStmt.removeLast(): CompoundStmt {
    val newBodyNodes = mutableListOf<Node>()
    for (i in 0 until size() - 1) {
        newBodyNodes.add(this[i])
    }
    return CompoundStmt(newBodyNodes)
}