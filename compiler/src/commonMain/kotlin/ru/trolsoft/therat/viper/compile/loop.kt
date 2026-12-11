package ru.trolsoft.therat.viper.compile

import ru.trolsoft.compiler.compiler.errorUnsupportedOperation
import ru.trolsoft.compiler.general.CycleBlock
import ru.trolsoft.compiler.parser.BinaryOperNode
import ru.trolsoft.compiler.parser.BreakNode
import ru.trolsoft.compiler.parser.CompoundStmt
import ru.trolsoft.compiler.parser.GotoNode
import ru.trolsoft.compiler.parser.IfNode
import ru.trolsoft.compiler.parser.LoopNode
import ru.trolsoft.compiler.parser.Node
import ru.trolsoft.compiler.parser.Operator
import ru.trolsoft.compiler.parser.PrefixOperNode
import ru.trolsoft.compiler.parser.RegisterNode
import ru.trolsoft.compiler.parser.SuffixOperNode
import ru.trolsoft.compiler.parser.tryUnpackCompoundStmt
import ru.trolsoft.therat.viper.ViperRatCompiler

internal fun ViperRatCompiler.compileLoop(loop: LoopNode) {
    if (loop.cond == null) {
        val (cycle, until) = compileLoopBody(loop)
        when (until) {
            null -> {
                // No break optimization — emit unconditional jmp back to start
                compileAsmLabel("jmp", cycle.startLabel, loop.getLocation())
            }
            is BinaryOperNode -> {
                // Handle: loop { if (condition) break; body }
                // Emit: body; if (!condition) jmp start; end:
                val revertedCondition = PrefixOperNode(
                    loop.getLocation(),
                    Operator.LOGICAL_NOT,
                    until
                )
                compileIf(IfNode(
                    loop.getLocation(),
                    revertedCondition,
                    GotoNode(loop.getLocation(), cycle.startLabel), null
                ))
                // Add end label after the if-break optimization
                addLabel(cycle.endLabel, loop.getLocation())
            }
        }
        return
    }
    when (val condition = resolveArg(loop.cond)) {
        is RegisterNode -> compileLoopReg(loop, condition)
        is BinaryOperNode if condition.operator == Operator.ASSIGN -> {
            val counter = resolveArg(condition.left)
            if (counter is RegisterNode) {
                compileBinaryOp(condition)
                compileLoopReg(loop, counter)
            } else {
                errorUnsupportedOperation(counter)
            }
        }

        else -> errorUnsupportedOperation(loop.cond)
    }
}

/**
 * Возвращает пару тело цикла + опциональная оптимизация break. 
 * Если последняя null — обычный бесконечный цикл с jmp.
 */
private fun ViperRatCompiler.compileLoopBody(loop: LoopNode): Pair<CycleBlock, Any?> {
    val startLabel = addProcLabel("loop", loop.getLocation(), true)
    val endLabel = resolveProcLabel("loopEnd", loop.getLocation(), true)
    val cycleRec = CycleBlock(startLabel, endLabel)
    cycles.push(cycleRec)

    val (body, until) = optimizeVoidConditionBody(loop.body)
    compileNode(body)
    cycles.pop()

    return cycleRec to until
}

private fun ViperRatCompiler.optimizeVoidConditionBody(body: Node): Pair<Node, Any?> {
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


private fun ViperRatCompiler.compileLoopReg(loop: LoopNode, reg: RegisterNode) {
    val (cycle, _) = compileLoopBody(loop)
    compileSuffixOp(SuffixOperNode(Operator.DEC, reg))
    compileAsmLabel("jnz", cycle.startLabel, loop.getLocation())
    addLabel(cycle.endLabel, loop.getLocation())
}