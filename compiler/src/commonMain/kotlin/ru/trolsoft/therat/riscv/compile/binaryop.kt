package ru.trolsoft.therat.riscv.compile

import ru.trolsoft.compiler.compiler.*
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.therat.arch.ArgNumber
import ru.trolsoft.therat.arch.riscv.ArgReg
import ru.trolsoft.therat.arch.riscv.RiscvCmd
import ru.trolsoft.therat.riscv.RiscvRatCompiler

/**
 * Load/store-architecture assignment and expression evaluation.
 *
 * Every value-producing expression is materialized into a register. The temp
 * pool (T0..T6) backs scratch registers; A registers hold procedure arguments
 * and S registers are callee-saved, so they are never used as scratch.
 */

// ---------------------------------------------------------------------------
// Assignment entry points
// ---------------------------------------------------------------------------

/** Single-argument form used by the core `compileBinaryOp` dispatch. */
internal fun RiscvRatCompiler.compileAssignOp(assign: BinaryOperNode) {
    compileAssignOpRiscv(assign.left, assign.right, assign.getLocation())
}

internal fun RiscvRatCompiler.compileAssignOpRiscv(leftArg: Node, rightArg: Node, loc: SourceLocation) {
    when (val left = resolveArg(leftArg)) {
        is RegisterNode -> compileAssignRegTo(regArg(left), rightArg, loc)
        is VariableNode -> compileAssignVarTo(left, rightArg, loc)
        else -> errorWrongExpression(leftArg)
    }
}

private fun RiscvRatCompiler.compileAssignRegTo(dest: ArgReg, rightArg: Node, loc: SourceLocation) {
    when (val right = resolveArg(rightArg)) {
        is NumberNode -> compileLoadConst(dest, right.value, loc)
        is RegisterNode -> mvReg(dest, regArg(right), loc)
        is BinaryOperNode if right.operator == Operator.ASSIGN -> {
            // Chained assignment: a = b = c  ->  b = c; a = b
            compileAssignOp(right)
            compileAssignRegTo(dest, right.left, loc)
        }
        else -> evalTo(dest, rightArg, loc)
    }
}

private fun RiscvRatCompiler.compileAssignVarTo(dest: VariableNode, rightArg: Node, loc: SourceLocation) {
    val addr = dest.address
    val type = dest.variable.dataType
    when (val right = resolveArg(rightArg)) {
        is RegisterNode -> compileStore(regArg(right), addr, type, loc)
        is NumberNode -> {
            val tmp = allocTemp(loc)
            compileLoadConst(tmp, right.value, loc)
            compileStore(tmp, addr, type, loc)
            freeTemp(tmp)
        }
        is BinaryOperNode if right.operator == Operator.ASSIGN -> {
            compileAssignOp(right)
            compileAssignVarTo(dest, right.left, loc)
        }
        else -> {
            val tmp = allocTemp(loc)
            evalTo(tmp, rightArg, loc)
            compileStore(tmp, addr, type, loc)
            freeTemp(tmp)
        }
    }
}

// ---------------------------------------------------------------------------
// Expression evaluation
// ---------------------------------------------------------------------------

/** Evaluate [node] into a freshly allocated temp register; caller frees it. */
internal fun RiscvRatCompiler.evalExpr(node: Node, loc: SourceLocation): ArgReg {
    val t = allocTemp(loc)
    evalTo(t, node, loc)
    return t
}

private fun RiscvRatCompiler.mvReg(dest: ArgReg, src: ArgReg, loc: SourceLocation) {
    if (dest != src) {
        emitCmd(loc, RiscvCmd.MV, null, dest, src)
    }
}

/** Evaluate [node] into [dest] (which may be a temp or a named register). */
internal fun RiscvRatCompiler.evalTo(dest: ArgReg, node: Node, loc: SourceLocation) {
    when (val r = resolveArg(node)) {
        is NumberNode -> compileLoadConst(dest, r.value, loc)

        is RegisterNode -> mvReg(dest, regArg(r), loc)

        is VariableNode -> compileLoad(dest, r.address, r.variable.dataType, loc)

        is SignedCastNode -> evalTo(dest, r.expr, loc)

        is PrefixOperNode -> when (r.operator) {
            Operator.LOGICAL_NOT -> {
                val t = allocTemp(loc)
                evalTo(t, r.expression, loc)
                // seqz dest, t  ==  sltiu dest, t, 1
                emitCmd(loc, RiscvCmd.SLTIU, null, dest, t, ArgNumber(1))
                freeTemp(t)
            }
            Operator.BINARY_NOT -> {
                evalTo(dest, r.expression, loc)
                // not dest, dest  ==  xori dest, dest, -1
                emitCmd(loc, RiscvCmd.XORI, null, dest, dest, ArgNumber(-1))
            }
            Operator.MINUS -> {
                evalTo(dest, r.expression, loc)
                emitCmd(loc, RiscvCmd.NEG, null, dest, dest)
            }
            Operator.INC, Operator.DEC -> {
                // ++x / --x used as a value: modify first, then read the new value
                compileIncDec(r.expression, r.operator, loc)
                evalTo(dest, r.expression, loc)
            }
            else -> errorWrongExpression(node)
        }

        is SuffixOperNode -> {
            // x++ / x-- used as a value: read the old value, then modify
            evalTo(dest, r.expression, loc)
            compileIncDec(r.expression, r.operator, loc)
        }

        is BinaryOperNode -> compileBinOpTo(dest, r, loc)

        else -> errorWrongExpression(node)
    }
}

// ---------------------------------------------------------------------------
// Binary operations
// ---------------------------------------------------------------------------

internal fun RiscvRatCompiler.compileBinOpTo(dest: ArgReg, binop: BinaryOperNode, loc: SourceLocation) {
    val op = binop.operator
    val right = resolveArg(binop.right)

    // --- 12-bit immediate fast paths --------------------------------------
    if (right is NumberNode) {
        val imm = right.value
        when (op) {
            Operator.PLUS -> if (imm in -2048..2047) {
                evalTo(dest, binop.left, loc)
                emitCmd(loc, RiscvCmd.ADDI, null, dest, dest, ArgNumber(imm))
                return
            }
            Operator.MINUS -> if (imm in -2047..2047) {
                evalTo(dest, binop.left, loc)
                emitCmd(loc, RiscvCmd.ADDI, null, dest, dest, ArgNumber(-imm))
                return
            }
            Operator.AND -> if (imm in -2048..2047) {
                evalTo(dest, binop.left, loc)
                emitCmd(loc, RiscvCmd.ANDI, null, dest, dest, ArgNumber(imm))
                return
            }
            Operator.OR -> if (imm in -2048..2047) {
                evalTo(dest, binop.left, loc)
                emitCmd(loc, RiscvCmd.ORI, null, dest, dest, ArgNumber(imm))
                return
            }
            Operator.XOR -> if (imm in -2048..2047) {
                evalTo(dest, binop.left, loc)
                emitCmd(loc, RiscvCmd.XORI, null, dest, dest, ArgNumber(imm))
                return
            }
            Operator.SHL -> if (imm in 0..31) {
                evalTo(dest, binop.left, loc)
                emitCmd(loc, RiscvCmd.SLLI, null, dest, dest, ArgNumber(imm))
                return
            }
            Operator.SHR -> if (imm in 0..31) {
                evalTo(dest, binop.left, loc)
                emitCmd(loc, RiscvCmd.SRLI, null, dest, dest, ArgNumber(imm))
                return
            }
            Operator.EQ, Operator.NOT_EQ -> if (imm in -2048..2047) {
                evalTo(dest, binop.left, loc)
                if (imm == 0) {
                    // seqz/snez directly against dest
                    if (op == Operator.EQ) {
                        emitCmd(loc, RiscvCmd.SLTIU, null, dest, dest, ArgNumber(1))
                    } else {
                        emitCmd(loc, RiscvCmd.SLTU, null, dest, ArgReg.ZERO, dest)
                    }
                } else {
                    val t = allocTemp(loc)
                    emitCmd(loc, RiscvCmd.XORI, null, t, dest, ArgNumber(imm))
                    if (op == Operator.EQ) {
                        emitCmd(loc, RiscvCmd.SLTIU, null, dest, t, ArgNumber(1))
                    } else {
                        emitCmd(loc, RiscvCmd.SLTU, null, dest, ArgReg.ZERO, t)
                    }
                    freeTemp(t)
                }
                return
            }
            else -> { /* fall through to the general path */ }
        }
    }

    // --- general two-operand path ------------------------------------------
    val l = allocTemp(loc)
    evalTo(l, binop.left, loc)
    val r = allocTemp(loc)
    evalTo(r, binop.right, loc)

    when (op) {
        Operator.PLUS -> emitCmd(loc, RiscvCmd.ADD, null, dest, l, r)
        Operator.MINUS -> emitCmd(loc, RiscvCmd.SUB, null, dest, l, r)
        Operator.AND -> emitCmd(loc, RiscvCmd.AND, null, dest, l, r)
        Operator.OR -> emitCmd(loc, RiscvCmd.OR, null, dest, l, r)
        Operator.XOR -> emitCmd(loc, RiscvCmd.XOR, null, dest, l, r)
        Operator.MUL -> emitCmd(loc, RiscvCmd.MUL, null, dest, l, r)
        Operator.DIV -> emitCmd(loc, RiscvCmd.DIV, null, dest, l, r)
        Operator.MOD -> emitCmd(loc, RiscvCmd.REM, null, dest, l, r)
        Operator.SHL -> emitCmd(loc, RiscvCmd.SLL, null, dest, l, r)
        // RAT data is unsigned by default (loads zero-extend), so SHR is logical.
        Operator.SHR -> emitCmd(loc, RiscvCmd.SRL, null, dest, l, r)

        Operator.EQ -> {
            emitCmd(loc, RiscvCmd.XORI, null, l, l, r)
            emitCmd(loc, RiscvCmd.SLTIU, null, dest, l, ArgNumber(1))
        }
        Operator.NOT_EQ -> {
            emitCmd(loc, RiscvCmd.XORI, null, l, l, r)
            emitCmd(loc, RiscvCmd.SLTU, null, dest, ArgReg.ZERO, l)
        }
        Operator.LESS -> emitCmd(loc, RiscvCmd.SLT, null, dest, l, r)
        Operator.GREAT -> emitCmd(loc, RiscvCmd.SLT, null, dest, r, l)
        Operator.LESS_EQ -> {
            // !(r < l)
            emitCmd(loc, RiscvCmd.SLT, null, l, r, l)
            emitCmd(loc, RiscvCmd.XORI, null, dest, l, ArgNumber(-1))
        }
        Operator.GREAT_EQ -> {
            // !(l < r)
            emitCmd(loc, RiscvCmd.SLT, null, l, l, r)
            emitCmd(loc, RiscvCmd.XORI, null, dest, l, ArgNumber(-1))
        }

        Operator.LOGICAL_AND -> {
            emitCmd(loc, RiscvCmd.SLTU, null, l, ArgReg.ZERO, l) // snez l, l
            emitCmd(loc, RiscvCmd.SLTU, null, r, ArgReg.ZERO, r) // snez r, r
            emitCmd(loc, RiscvCmd.AND, null, dest, l, r)
        }
        Operator.LOGICAL_OR -> {
            emitCmd(loc, RiscvCmd.SLTU, null, l, ArgReg.ZERO, l) // snez l, l
            emitCmd(loc, RiscvCmd.SLTU, null, r, ArgReg.ZERO, r) // snez r, r
            emitCmd(loc, RiscvCmd.OR, null, dest, l, r)
        }

        else -> errorWrongExpression(binop)
    }
    freeTemp(r)
    freeTemp(l)
}

// ---------------------------------------------------------------------------
// Compound assignments (+=, -=, *=, &=, |=, ^=, <<=, >>=)
// ---------------------------------------------------------------------------

fun RiscvRatCompiler.compilePlusAssignOp(binop: BinaryOperNode) {
    val minus = binop.operator == Operator.MINUS_ASSIGN
    val loc = binop.getLocation()
    when (val left = resolveArg(binop.left)) {
        is RegisterNode -> compilePlusAssignReg(regArg(left), binop.right, minus, loc)
        is VariableNode -> {
            val tmp = allocTemp(loc)
            compileLoad(tmp, left.address, left.variable.dataType, loc)
            compilePlusAssignReg(tmp, binop.right, minus, loc)
            compileStore(tmp, left.address, left.variable.dataType, loc)
            freeTemp(tmp)
        }
        else -> errorWrongExpression(binop)
    }
}

private fun RiscvRatCompiler.compilePlusAssignReg(dest: ArgReg, rightArg: Node, minus: Boolean, loc: SourceLocation) {
    val cmd = if (minus) RiscvCmd.SUB else RiscvCmd.ADD
    when (val right = resolveArg(rightArg)) {
        is NumberNode -> {
            val v = right.value
            when {
                v == 0 -> { /* no-op */ }
                !minus && v == 1 -> emitCmd(loc, RiscvCmd.ADDI, null, dest, dest, ArgNumber(1))
                minus && v == 1 -> emitCmd(loc, RiscvCmd.ADDI, null, dest, dest, ArgNumber(-1))
                !minus && v in -2048..2047 -> emitCmd(loc, RiscvCmd.ADDI, null, dest, dest, ArgNumber(v))
                minus && v in -2047..2047 -> emitCmd(loc, RiscvCmd.ADDI, null, dest, dest, ArgNumber(-v))
                else -> {
                    val t = allocTemp(loc)
                    compileLoadConst(t, if (minus) -v else v, loc)
                    emitCmd(loc, cmd, null, dest, dest, t)
                    freeTemp(t)
                }
            }
        }
        is RegisterNode -> emitCmd(loc, cmd, null, dest, dest, regArg(right))
        is VariableNode -> {
            val t = allocTemp(loc)
            compileLoad(t, right.address, right.variable.dataType, loc)
            emitCmd(loc, cmd, null, dest, dest, t)
            freeTemp(t)
        }
        else -> {
            val t = allocTemp(loc)
            evalTo(t, rightArg, loc)
            emitCmd(loc, cmd, null, dest, dest, t)
            freeTemp(t)
        }
    }
}

fun RiscvRatCompiler.compileMulAssignOp(binop: BinaryOperNode) {
    val loc = binop.getLocation()
    when (val left = resolveArg(binop.left)) {
        is RegisterNode -> compileMulAssignReg(regArg(left), binop.right, loc)
        is VariableNode -> {
            val tmp = allocTemp(loc)
            compileLoad(tmp, left.address, left.variable.dataType, loc)
            compileMulAssignReg(tmp, binop.right, loc)
            compileStore(tmp, left.address, left.variable.dataType, loc)
            freeTemp(tmp)
        }
        else -> errorWrongExpression(binop)
    }
}

private fun RiscvRatCompiler.compileMulAssignReg(dest: ArgReg, rightArg: Node, loc: SourceLocation) {
    when (val right = resolveArg(rightArg)) {
        is NumberNode -> {
            val v = right.value
            if (v > 0 && v and (v - 1) == 0) {
                // Power of two: multiply becomes a shift.
                var shift = 0
                var x = v
                while (x > 1) {
                    x = x shr 1
                    shift++
                }
                if (shift in 0..31) {
                    emitCmd(loc, RiscvCmd.SLLI, null, dest, dest, ArgNumber(shift))
                } else {
                    errorValueTooBig(right)
                }
            } else {
                val t = allocTemp(loc)
                compileLoadConst(t, v, loc)
                emitCmd(loc, RiscvCmd.MUL, null, dest, dest, t)
                freeTemp(t)
            }
        }
        is RegisterNode -> emitCmd(loc, RiscvCmd.MUL, null, dest, dest, regArg(right))
        is VariableNode -> {
            val t = allocTemp(loc)
            compileLoad(t, right.address, right.variable.dataType, loc)
            emitCmd(loc, RiscvCmd.MUL, null, dest, dest, t)
            freeTemp(t)
        }
        else -> {
            val t = allocTemp(loc)
            evalTo(t, rightArg, loc)
            emitCmd(loc, RiscvCmd.MUL, null, dest, dest, t)
            freeTemp(t)
        }
    }
}

fun RiscvRatCompiler.compileOrAndXorAssignOp(binop: BinaryOperNode) {
    val loc = binop.getLocation()
    val (rcmd, icode) = when (binop.operator) {
        Operator.OR_ASSIGN -> RiscvCmd.OR to RiscvCmd.ORI
        Operator.AND_ASSIGN -> RiscvCmd.AND to RiscvCmd.ANDI
        Operator.XOR_ASSIGN -> RiscvCmd.XOR to RiscvCmd.XORI
        else -> internalError()
    }
    when (val left = resolveArg(binop.left)) {
        is RegisterNode -> compileBitwiseAssignReg(regArg(left), rcmd, icode, binop.right, loc)
        is VariableNode -> {
            val tmp = allocTemp(loc)
            compileLoad(tmp, left.address, left.variable.dataType, loc)
            compileBitwiseAssignReg(tmp, rcmd, icode, binop.right, loc)
            compileStore(tmp, left.address, left.variable.dataType, loc)
            freeTemp(tmp)
        }
        else -> errorWrongExpression(binop)
    }
}

private fun RiscvRatCompiler.compileBitwiseAssignReg(
    dest: ArgReg,
    rcmd: RiscvCmd,
    icode: RiscvCmd,
    rightArg: Node,
    loc: SourceLocation
) {
    when (val right = resolveArg(rightArg)) {
        is NumberNode -> if (right.value in -2048..2047) {
            emitCmd(loc, icode, null, dest, dest, ArgNumber(right.value))
        } else {
            val t = allocTemp(loc)
            compileLoadConst(t, right.value, loc)
            emitCmd(loc, rcmd, null, dest, dest, t)
            freeTemp(t)
        }
        is RegisterNode -> emitCmd(loc, rcmd, null, dest, dest, regArg(right))
        is VariableNode -> {
            val t = allocTemp(loc)
            compileLoad(t, right.address, right.variable.dataType, loc)
            emitCmd(loc, rcmd, null, dest, dest, t)
            freeTemp(t)
        }
        else -> {
            val t = allocTemp(loc)
            evalTo(t, rightArg, loc)
            emitCmd(loc, rcmd, null, dest, dest, t)
            freeTemp(t)
        }
    }
}

fun RiscvRatCompiler.compileShiftAssignOp(binop: BinaryOperNode) {
    val loc = binop.getLocation()
    val (lcmd, icmd) = when (binop.operator) {
        Operator.SHL_ASSIGN -> RiscvCmd.SLL to RiscvCmd.SLLI
        Operator.SHR_ASSIGN -> RiscvCmd.SRL to RiscvCmd.SRLI
        else -> internalError()
    }
    when (val left = resolveArg(binop.left)) {
        is RegisterNode -> compileShiftAssignReg(regArg(left), lcmd, icmd, binop.right, loc)
        is VariableNode -> {
            val tmp = allocTemp(loc)
            compileLoad(tmp, left.address, left.variable.dataType, loc)
            compileShiftAssignReg(tmp, lcmd, icmd, binop.right, loc)
            compileStore(tmp, left.address, left.variable.dataType, loc)
            freeTemp(tmp)
        }
        else -> errorWrongExpression(binop)
    }
}

private fun RiscvRatCompiler.compileShiftAssignReg(
    dest: ArgReg,
    lcmd: RiscvCmd,
    icmd: RiscvCmd,
    rightArg: Node,
    loc: SourceLocation
) {
    when (val right = resolveArg(rightArg)) {
        is NumberNode -> if (right.value in 0..31) {
            emitCmd(loc, icmd, null, dest, dest, ArgNumber(right.value))
        } else {
            val t = allocTemp(loc)
            compileLoadConst(t, right.value, loc)
            emitCmd(loc, lcmd, null, dest, dest, t)
            freeTemp(t)
        }
        is RegisterNode -> emitCmd(loc, lcmd, null, dest, dest, regArg(right))
        else -> {
            val t = allocTemp(loc)
            evalTo(t, rightArg, loc)
            emitCmd(loc, lcmd, null, dest, dest, t)
            freeTemp(t)
        }
    }
}

// ---------------------------------------------------------------------------
// Shared INC/DEC helper (used by statements and by ++x / x++ expressions)
// ---------------------------------------------------------------------------

internal fun RiscvRatCompiler.compileIncDec(node: Node, operator: Operator, loc: SourceLocation) {
    val imm = when (operator) {
        Operator.INC -> 1
        Operator.DEC -> -1
        else -> errorWrongExpression(node)
    }
    when (val r = resolveArg(node)) {
        is RegisterNode -> {
            val reg = regArg(r)
            emitCmd(loc, RiscvCmd.ADDI, null, reg, reg, ArgNumber(imm))
        }
        is VariableNode -> {
            val tmp = allocTemp(loc)
            compileLoad(tmp, r.address, r.variable.dataType, loc)
            emitCmd(loc, RiscvCmd.ADDI, null, tmp, tmp, ArgNumber(imm))
            compileStore(tmp, r.address, r.variable.dataType, loc)
            freeTemp(tmp)
        }
        else -> errorWrongExpression(node)
    }
}