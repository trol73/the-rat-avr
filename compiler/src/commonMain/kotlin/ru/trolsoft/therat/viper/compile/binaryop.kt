package ru.trolsoft.therat.viper.compile

import ru.trolsoft.compiler.compiler.CompilerException
import ru.trolsoft.compiler.compiler.errorAddressOutOfRange
import ru.trolsoft.compiler.compiler.errorLimitedValueExpected
import ru.trolsoft.compiler.compiler.errorUnsupportedOperation
import ru.trolsoft.compiler.compiler.errorValueTooBig
import ru.trolsoft.compiler.compiler.errorWrongExpression
import ru.trolsoft.compiler.compiler.internalError
import ru.trolsoft.compiler.general.DataType
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.parser.BinaryOperNode
import ru.trolsoft.compiler.parser.MemArrayNode
import ru.trolsoft.compiler.parser.Node
import ru.trolsoft.compiler.parser.NumberNode
import ru.trolsoft.compiler.parser.Operator
import ru.trolsoft.compiler.parser.PortArrayNode
import ru.trolsoft.compiler.parser.PrefixOperNode
import ru.trolsoft.compiler.parser.RegisterNode
import ru.trolsoft.compiler.parser.SuffixOperNode
import ru.trolsoft.compiler.parser.VariableNode
import ru.trolsoft.compiler.parser.errorNumberExpected
import ru.trolsoft.therat.viper.RegisterPairNode
import ru.trolsoft.therat.viper.ViperRatCompiler
import ru.trolsoft.therat.viper.errorUnsupportedMemoryLoadIndex
import ru.trolsoft.therat.viper.errorUnsupportedMemoryStoreIndex

internal fun ViperRatCompiler.compileAssignOp(assign: BinaryOperNode) {
    compileAssignOp(assign.left, assign.right, assign.getLocation())
}

internal fun ViperRatCompiler.compileAssignOpViper(leftArg: Node, rightArg: Node, loc: SourceLocation) {
    val left = resolveArg(leftArg)
    val right = resolveArg(rightArg)
    when {
        left is RegisterNode -> {
            compileAssignRegisterTo(left, right, loc)
        }
        left is RegisterPairNode -> {
            compileAssignPairTo(left, right, loc)
        }
        right is BinaryOperNode && right.operator == Operator.ASSIGN -> {
            compileAssignOp(right)
            compileAssignOp(left, right.left, loc)
        }
        left is MemArrayNode -> {
            compileAssignMemTo(left, right, loc)
        }
        left is VariableNode -> {
            val leftRes = left.toMemArrayItem()
            if (leftRes is MemArrayNode) {
                compileAssignMemTo(leftRes, right, loc)
            } else {
                errorWrongExpression(leftArg)
            }
        }
        right is RegisterNode -> {
            compileAssignNodeToRegister(left, right, loc)
        }
        else -> {
            errorWrongExpression(leftArg)
        }
    }
}

fun ViperRatCompiler.compileAssignMemTo(memDest: MemArrayNode, src: Node, loc: SourceLocation) {
    when {
        isRegWithOptionalIncOrDec(src) && isRegWithOptionalIncOrDecMemStore(memDest.index) -> {
            compileAssignIndexedMemToReg(memDest.index, src, loc)
        }
        memDest.index is NumberNode -> {
            when {
                isRegWithOptionalIncOrDec(src) -> {
                    compileWithPrefixOrSuffix(src, loc) { reg: Node ->
                        if (reg is RegisterNode) {
                            compileAsmRegNum("storei", reg, memDest.index, loc)
                        } else {
                            errorWrongExpression(src)
                        }
                    }
                }
                else -> errorWrongExpression(src)
            }
        }

        isRegWithOptionalIncOrDec(src) && isRegWithOptionalIncOrDec(memDest.index, "HL") ->
            compileWithPrefixOrSuffix(memDest.index, loc) {
                compileWithPrefixOrSuffix(src, loc) { reg: Node ->
                    if (reg is RegisterNode) {
                        compileAsmRegReg("mov", RegisterNode(memDest.getLocation(), "M"), reg, loc)
                    } else {
                        internalError()
                    }
                }
            }
        isRegWithOptionalIncOrDec(src) -> {
            val innerPair = when (val rawIdx = resolveArg(memDest.index)) {
                is RegisterPairNode -> rawIdx
                is PrefixOperNode -> resolveArg(rawIdx.expression) as? RegisterPairNode
                is SuffixOperNode -> resolveArg(rawIdx.expression) as? RegisterPairNode
                else -> null
            }
            if (innerPair != null && innerPair.pair != "RY") {
                errorUnsupportedMemoryStoreIndex(innerPair)
            }
            errorWrongExpression(memDest.index)
        }
    }
}


private fun ViperRatCompiler.compilePrefixIncDec(node: Node, loc: SourceLocation): Node =
    when (node) {
        is PrefixOperNode -> {
            compileIncDec(node.expression, node.operator, loc)
            node.expression
        }
        is SuffixOperNode ->  {
            node.expression
        }
        is RegisterNode, is RegisterPairNode -> node
        else -> internalError()
    }

private fun ViperRatCompiler.compileSuffixIncDec(node: Node, loc: SourceLocation): Node =
    when (node) {
        is SuffixOperNode -> {
            compileIncDec(node.expression, node.operator, loc)
            node.expression
        }
        is PrefixOperNode -> node.expression
        is RegisterNode, is RegisterPairNode -> node
        else -> internalError()
    }

private fun ViperRatCompiler.compileWithPrefixOrSuffix(node: Node, loc: SourceLocation, operation: (node: Node) -> Unit) {
    val regOrPair = compilePrefixIncDec(node, loc)
    operation.invoke(resolveArg(regOrPair))
    compileSuffixIncDec(node, loc)
}

private fun ViperRatCompiler.compileIncDec(reg: Node, operator: Operator, loc: SourceLocation) {
    when (val arg = resolveArg(reg)) {
        is RegisterNode -> {
            when (operator) {
                Operator.INC -> compileAsmReg("inr", arg, loc)
                Operator.DEC -> compileAsmReg("dcr", arg, loc)
                else -> internalError()
            }
        }
        is RegisterPairNode -> {
            when (operator) {
                Operator.INC -> compileAsmPair("inx", arg, loc)
                Operator.DEC -> compileAsmPair("dcx", arg, loc)
                else -> internalError()
            }
        }
        else -> internalError()
    }
}

internal fun ViperRatCompiler.isRegWithOptionalIncOrDec(node: Node, regName: String? = null): Boolean {
    val expr = when (node) {
        is PrefixOperNode -> {
            if (node.operator != Operator.INC && node.operator != Operator.DEC) {
                return false
            }
            node.expression
        }
        is SuffixOperNode -> {
            if (node.operator != Operator.DEC && node.operator != Operator.INC) {
                return false
            }
            node.expression
        }
        is RegisterNode, is RegisterPairNode -> node
        else -> return false
    }
    if (regName == null) {
        return expr is RegisterNode || expr is RegisterPairNode
    }
    val arg = resolveArg(expr)
    return arg is RegisterNode && arg.reg.equals(regName, true) || arg is RegisterPairNode && arg.pair.equals(regName, true)
}

private fun ViperRatCompiler.isRegWithOptionalIncOrDecMemStore(node: Node): Boolean {
    val expr = when (node) {
        is PrefixOperNode -> {
            if (node.operator != Operator.INC && node.operator != Operator.DEC) {
                return false
            }
            node.expression
        }
        is SuffixOperNode -> {
            if (node.operator != Operator.DEC && node.operator != Operator.INC) {
                return false
            }
            node.expression
        }
        is RegisterPairNode -> node
        else -> return false
    }
    val arg = resolveArg(expr)
    return arg is RegisterPairNode && arg.pair.equals("RY", true)
}

private fun ViperRatCompiler.compileAssignIndexedMemToReg(index: Node, src: Node, loc: SourceLocation) {
    when (index) {
        is RegisterPairNode -> {
            // mem[RY] = reg → store reg
            val reg = resolveArg(src) as RegisterNode
            compileAsmReg("store", reg, loc)
        }
        is PrefixOperNode -> {
            // mem[++RY] = reg → inc RY; store reg
            val pair = resolveArg(index.expression) as RegisterPairNode
            if (pair.pair != "RY") errorUnsupportedMemoryStoreIndex(pair)
            val cmd = if (index.operator == Operator.INC) "inc" else "dec"
            compileAsmPair(cmd, pair, loc)
            val reg = resolveArg(src) as RegisterNode
            compileAsmReg("store", reg, loc)
        }
        is SuffixOperNode -> {
            // mem[RY++] = reg → store reg; inc RY
            val pair = resolveArg(index.expression) as RegisterPairNode
            if (pair.pair != "RY") errorUnsupportedMemoryStoreIndex(pair)
            val reg = resolveArg(src) as RegisterNode
            compileAsmReg("store", reg, loc)
            val cmd = if (index.operator == Operator.INC) "inc" else "dec"
            compileAsmPair(cmd, pair, loc)
        }
    }
}

internal fun ViperRatCompiler.compileAssignRegisterTo(dest: RegisterNode, right: Node, loc: SourceLocation) {
//    val src = if (right is VariableNode) right.toMemArrayItem() else resolveArg(right)
    val src = resolveArg(right)
    when {
        src is NumberNode -> {
            if (src.value == 0 && dest.isR0()) {
                compileAsmRegReg("xor", dest, dest, loc)
            } else if (src.value < 0 && src.value >= -128) {
                compileAsmRegNum("movi", dest, src.value and 0xff, loc)
            } else if (src.value in 0..0xff) {
                compileAsmRegNum("movi", dest, src, loc)
            } else {
                errorLimitedValueExpected("Byte", loc)
            }
        }
        src is RegisterNode -> {
            if (dest.reg != src.reg) {
                compileAsmRegReg("mov", dest, src, loc)
            } else if (dest.reg == src.reg) {
                // do nothing
            } else {
                errorUnsupportedOperation(src)
            }
        }
        src is BinaryOperNode -> {
            compileAssignRegistersToBinaryOp(dest, src, loc)
        }
        src is VariableNode -> {
            if (src.variable.offset > 0xff) {
                errorAddressOutOfRange(src)
            }
            compileAsmRegNum("loadi", dest, src.variable.offset, loc, radix = 16)
        }
        src is MemArrayNode -> {
            val index = resolveArg(src.index)
            if (isRegWithOptionalIncOrDec(index)) {
                compileAssignRegToMem(dest, index, loc)
            } else {
                errorWrongExpression(src)
            }
        }
//        reg.isA() && src is MemArrayNode -> {
//            val index = resolveArg(src.index)
//            when {
//                index is NumberNode -> {
//                    compileAsmNum("lda", index, loc)
//                }
//
//                isRegWithOptionalIncOrDec(index, "HL") -> {
//                    compileWithPrefixOrSuffix(index, loc) {
//                        compileAsmRegReg("mov", reg, RegisterNode(src.getLocation(), "M"), loc)
//                    }
//                }
//                (isRegWithOptionalIncOrDec(index, "BC") || isRegWithOptionalIncOrDec(index, "DE")) -> {
//                    compileWithPrefixOrSuffix(index, loc) { pair ->
//                        compileAsmPair("ldax", pair as RegisterPairNode, loc)
//                    }
//                }
//                else -> errorWrongExpression(reg)
//            }
//        }
//        src is MemArrayNode && isRegWithOptionalIncOrDec(src.index, "HL") ->
//            compileWithPrefixOrSuffix(src.index, loc) {
//                compileAsmRegReg("mov", reg, RegisterNode(src.getLocation(), "M"), loc)
//            }

//        src is SuffixOperNode && (src.operator == Operator.INC || src.operator == Operator.DEC) -> {
//            compileAssignRegisterTo(reg, resolveArg(src.expression), loc)
//            compileRegOp(reg, src.operator)
//        }
//        src is RegisterPairNode -> errorRegisterExpectedButPairFound(src)
//        src is PortArrayNode -> {
//            if (!reg.isA()) {
//                errorPortsCanOnlyReadWriteToA(reg)
//            }
//            if (src.index !is NumberNode) {
//                errorNumberExpected(src.index)
//            }
//            if (src.index.value < 0 || src.index.value > 0xff) {
//                errorWrongPortOffset(src.index)
//            }
//            compileAsmNum("in", src.index, loc)
//        }
//        reg.isA() && src is PrefixOperNode && src.operator == Operator.BINARY_NOT -> {
//            if (!src.expression.isA()) {
//                compileAssignRegisterTo(reg, resolveArg(src.expression), loc)
//            }
//            compileAsm("cma", loc)
//        }
        isRegWithOptionalIncOrDec(src) ->
            compileWithPrefixOrSuffix(src, loc) {
                val srcReg = it as RegisterNode
                if (dest.reg != srcReg.reg) {
                    compileAsmRegReg("mov", dest, srcReg, loc)
                }
            }
        else -> {
            errorWrongExpression(dest)
        }
    }
}

private fun ViperRatCompiler.compileAssignRegToMem(dest: RegisterNode, index: Node, loc: SourceLocation) {
    when (index) {
        is RegisterPairNode -> {
            if (index.pair != "RZ") errorUnsupportedMemoryLoadIndex(index)
            // mem[RZ] → load Rn (без inc/dec)
            compileAsmReg("load", dest, loc)
        }
        is PrefixOperNode -> {
            // mem[++RZ] → inc RZ; load Rn
            val pair = resolveArg(index.expression) as RegisterPairNode
            if (pair.pair != "RZ") errorUnsupportedMemoryLoadIndex(pair)
            val cmd = if (index.operator == Operator.INC) "inc" else "dec"
            compileAsmPair(cmd, pair, loc)
            compileAsmReg("load", dest, loc)
        }
        is SuffixOperNode -> {
            // mem[RZ++] → load Rn; inc RZ
            val pair = resolveArg(index.expression) as RegisterPairNode
            if (pair.pair != "RZ") errorUnsupportedMemoryLoadIndex(pair)
            compileAsmReg("load", dest, loc)
            val cmd = if (index.operator == Operator.INC) "inc" else "dec"
            compileAsmPair(cmd, pair, loc)
        }
    }
}


fun ViperRatCompiler.compileAssignPairTo(dest: RegisterPairNode, right: Node, loc: SourceLocation) {
    val src = if (right is VariableNode) right.toMemArrayItem() else resolveArg(right)
    when (src) {
        is NumberNode -> {
            if (src.value > 0xffff) {
                errorValueTooBig(src)
            }
            val high = NumberNode(loc, src.value shr 8 and 0xff, src.radix)
            val low = NumberNode(loc, src.value and 0xff, src.radix)

            compileAssignRegisterTo(dest.highReg(), high, loc)
            compileAssignRegisterTo(dest.lowReg(), low, loc)
        }
//        src is IdentifierNode -> compileAsmPairLabel("lxi", dest, src, loc)
//        src is BinaryOperNode -> compileAssignRegistersToBinaryOp(dest, src, loc)
//        dest.isSP() && src.isHL() -> compileAsm("sphl", loc)
//        dest.isHL() && src is MemArrayNode && src.index is NumberNode -> {
//            compileAsmNum("lhld", src.index, loc)
//        }
//        src is RegisterPairNode && src.pair == dest.pair -> {
//            // игнорируем, это может быть аргумент функции, выполняющий роль комментария
//        }
//        src is RegisterNode -> errorPairExpectedButRegisterFound(src)
        is VariableNode if (src.variable.arraySize != null) -> {
            val addr = src.variable.offset
            val high = NumberNode(loc, addr shr 8 and 0xff, 16)
            val low = NumberNode(loc, addr and 0xff, 16)

            compileAssignRegisterTo(dest.highReg(), high, loc)
            compileAssignRegisterTo(dest.lowReg(), low, loc)
        }
        is RegisterPairNode -> {
            if (src.pair.uppercase() != dest.pair.uppercase()) {
                errorWrongExpression(loc)
            }
        }

        else -> {
            errorWrongExpression(loc)
        }
    }
}

private fun ViperRatCompiler.compileAssignRegistersToBinaryOp(reg: Node, binop: BinaryOperNode, loc: SourceLocation) {
    if (reg !is RegisterNode && reg !is RegisterPairNode) {
        errorWrongExpression(binop)
    }
    if (binop.operator == Operator.ASSIGN) {
        compileAssignOp(binop)
        compileAssignOp(reg, resolveArg(binop.left), loc)
        return
    }
    val simplified = simplifyBinaryOp(binop)
    if (simplified is BinaryOperNode) {
        val parts = decomposeAssignOperation(simplified, reg)
        for (op in parts) {
            compileBinaryOp(op)
        }
    } else {
        compileAssignOp(reg, simplified, loc)
    }
}


internal fun ViperRatCompiler.compileAssignNodeToRegister(left: Node, reg: RegisterNode, loc: SourceLocation) {
    val dest = if (left is VariableNode) left.toMemArrayItem() else left
    if (dest is MemArrayNode) {
        val index = dest.index
        if (index is NumberNode) {
            compileAsmRegNum("storei", reg, index, loc)
        } else {
            errorUnsupportedOperation(dest)
        }
    } else if (dest is PortArrayNode) {
        if (dest.index !is NumberNode) {
            errorNumberExpected(dest.index)
        }
        if (dest.index.value < 0 || dest.index.value > 0xff) {
            errorWrongPortOffset(dest.index)
        }
        compileAsmNum("out", dest.index, loc)

    } else {
        errorWrongExpression(dest)
    }
}

private fun VariableNode.toMemArrayItem() =
    if (variable.arraySize == null && variable.structName == null && variable.dataType != DataType.PTR && variable.dataType != DataType.STRUCTURED && variable.dataType != DataType.PRGPTR) {
        MemArrayNode(getLocation(), NumberNode(getLocation(), address, 16))
    } else {
        this
    }

fun ViperRatCompiler.compilePlusAssignOp(binop: BinaryOperNode) {
    val left = resolveArg(binop.left)
    val right = resolveArg(binop.right)
    val loc = binop.getLocation()
    val minus = binop.operator == Operator.MINUS_ASSIGN
    compilePlusMinusAssignOp(left, right, loc, minus)
}

fun ViperRatCompiler.compilePlusMinusAssignOp(left: Node, right: Node, loc: SourceLocation, minus: Boolean) {
    if (left is RegisterNode) {
        when (right) {
            is NumberNode -> {
//                if (right.value.absoluteValue == 1) {
                val num = right.value
                val signed = if (minus) -num else num
                when {
                    num == 0 -> warning("zero argument", right)
                    signed == 1 -> compileAsmReg("inc", left, loc)
                    signed == -1 -> compileAsmReg("dec", left, loc)
                    else -> {
//                        if (!left.isR0()) {
//                            error
//                        }
                        if (!left.isR0()) {
                            errorUnsupportedOperation(left)
                        } else if (minus) {
                            compileAsmRegNum("subi", left, num, loc)
                        } else {
                            compileAsmRegNum("addi", left, num, loc)
                        }
                    }
                }
//                } else {
//
//                }

            }

            is RegisterNode -> {
                compileAsmRegReg(if (minus) "sub" else "add", left, right, loc)
            }

            is MemArrayNode -> {
                if (isRegWithOptionalIncOrDec(right.index, "HL")) {
                    compileWithPrefixOrSuffix(right.index, loc) {
                        compilePlusMinusAssignOp(left, RegisterNode(right.getLocation(), "M"), loc, minus)
                    }
                } else {
                    errorWrongExpression(right)
                }
            }

            else -> {
                errorWrongExpression(left)
            }
        }
//    } else if (left is RegisterNode && right is RegisterNode) {
//        if (right.isR0() && left.isLowerReg()) {
//            val op = if (plus) "add" else "sub"
//            compileAsmRegReg(op, )
//        } else {
//
//        }
//    } else if (left is RegisterPairNode) {

//        compileAsmPair("dad", right, loc)
    } else if (left is RegisterNode && right is BinaryOperNode) {
        val simplified = simplifyBinaryOp(right)
        if (simplified is BinaryOperNode) {
            when (simplified.operator) {
                Operator.PLUS -> {
                    compilePlusMinusAssignOp(left, simplified.left, simplified.getLocation(), minus)
                    compilePlusMinusAssignOp(left, simplified.right, simplified.getLocation(), minus)
                }
                Operator.MINUS -> {
                    compilePlusMinusAssignOp(left, simplified.left, simplified.getLocation(), minus)
                    compilePlusMinusAssignOp(left, simplified.right, simplified.getLocation(), !minus)
                }
                else -> errorWrongExpression(simplified)
            }
        }
    } else {
        errorWrongExpression(left)
    }
}

fun ViperRatCompiler.compileOrAndXorAssignOp(binop: BinaryOperNode) {
    val left = resolveArg(binop.left)
    val right = resolveArg(binop.right)

    when (right) {
        is NumberNode -> {
            if (left !is RegisterNode || !left.isR0()) {
                errorWrongExpression(binop)
            }
            when (binop.operator) {
                Operator.AND_ASSIGN -> compileAsmRegNum("andi", left, right, binop.getLocation())
                Operator.OR_ASSIGN -> compileAsmRegNum("ori", left, right, binop.getLocation())
                Operator.XOR_ASSIGN -> compileAsmRegNum("xori", left, right, binop.getLocation())
                else -> errorWrongExpression(binop)
            }
        }

        is RegisterNode -> {
            if (left !is RegisterNode || !left.isLowerReg()) {
                errorWrongExpression(binop)
            }
            if (!right.isR0()) {
                errorWrongExpression(binop)
            }
            when (binop.operator) {
                Operator.AND_ASSIGN -> compileAsmRegReg("and", left, right, binop.getLocation())
                Operator.OR_ASSIGN -> compileAsmRegReg("or", left, right, binop.getLocation())
                Operator.XOR_ASSIGN -> compileAsmRegReg("xor", left, right, binop.getLocation())
                else -> errorWrongExpression(binop)
            }
        }

        else -> {
            errorWrongExpression(binop)
        }
    }
}

fun ViperRatCompiler.compileShiftAssignOp(binop: BinaryOperNode) {
    val left = resolveArg(binop.left)
    val right = resolveArg(binop.right)
    if (right !is NumberNode) {
        errorWrongExpression(binop)
    }
    if (left.isR0() && left is RegisterNode) {
        for (i in 1..right.value) {
            when (binop.operator) {
                Operator.SHL_ASSIGN -> compileAsmReg("lsl", left, binop.getLocation())
                Operator.SHR_ASSIGN -> compileAsmReg("lsr", left, binop.getLocation())
                else -> internalError()
            }
        }
//    } else if (left.isHL() && binop.operator == Operator.SHL_ASSIGN) {
//        for (i in 1..right.value) {
//            compileAsmPair("dad", RegisterPairNode(left.getLocation(), "HL"), binop.getLocation())
//        }
    } else {
        errorWrongExpression(binop)
    }
}

fun ViperRatCompiler.compileMulAssignOp(binop: BinaryOperNode) {
    val left = resolveArg(binop.left)
    val right = resolveArg(binop.right)
    if (right !is NumberNode || !(left is RegisterNode && left.isR0())) {
        errorWrongExpression(binop)
    }
    when (right.value) {
        2 -> {
            compileAsmRegReg("add", left, left,binop.getLocation())
        }
        4 -> {
            compileAsmRegReg("add", left, left,binop.getLocation())
            compileAsmRegReg("add", left, left,binop.getLocation())
        }
        8 -> {
            compileAsmRegReg("add", left, left,binop.getLocation())
            compileAsmRegReg("add", left, left,binop.getLocation())
            compileAsmRegReg("add", left, left,binop.getLocation())
        }
        else -> {
            errorWrongExpression(binop)
        }
    }
}

internal fun errorWrongPortOffset(node: NumberNode): Nothing {
    throw CompilerException("Wrong port number (0..0xFF expected).", node.getLocation())
}

private val lowerRegsSet = setOf("R0", "R1", "R2", "R3")
internal fun Node.isR0() = this is RegisterNode && this.reg.uppercase() == "R0"
internal fun Node.isLowerReg() = this is RegisterNode && this.reg in lowerRegsSet

