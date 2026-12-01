package ru.trolsoft.compiler.compiler

import ru.trolsoft.compiler.parser.Node
import ru.trolsoft.compiler.parser.Operator
import ru.trolsoft.compiler.parser.RegisterNode

internal fun Operator.toSelfAssign() =
    when (this) {
        Operator.PLUS -> Operator.PLUS_ASSIGN
        Operator.MINUS -> Operator.MINUS_ASSIGN
        Operator.AND -> Operator.AND_ASSIGN
        Operator.OR -> Operator.OR_ASSIGN
        Operator.SHL -> Operator.SHL_ASSIGN
        Operator.SHR -> Operator.SHR_ASSIGN
        Operator.MUL -> Operator.MUL_ASSIGN
        Operator.DIV -> Operator.DIV_ASSIGN
        Operator.MOD -> Operator.MOD_ASSIGN
        Operator.XOR -> Operator.XOR_ASSIGN
        else -> internalError()
    }

fun isSameRegister(a: Node, b: Node): Boolean =
    if (a === b) {
        true
    } else if (a is RegisterNode && b is RegisterNode) {
        a.reg == b.reg
    } else {
        false
    }
