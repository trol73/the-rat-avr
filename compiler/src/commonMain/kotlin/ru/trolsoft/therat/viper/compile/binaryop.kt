package ru.trolsoft.therat.viper.compile

import ru.trolsoft.compiler.compiler.*
import ru.trolsoft.compiler.general.DataType
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.parser.*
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
        right is BinaryOperNode && right.operator == Operator.ASSIGN -> {
            compileAssignOp(right)
            compileAssignOp(left, right.left, loc)
        }
        left is RegisterNode -> {
            compileAssignRegisterTo(left, right, loc)
        }
        left is RegisterPairNode -> {
            compileAssignPairTo(left, right, loc)
        }
        left is RegisterGroupNode -> {
            compileAssignGroupTo(left, right, loc)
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
                Operator.INC -> compileAsmReg("inc", arg, loc)
                Operator.DEC -> compileAsmReg("dec", arg, loc)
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
        src is FunctionCallNode && src.isSizeOf() -> {
            // sizeof(proc) is resolved after the procedure is compiled
            compileAssignRegisterToDeferred(dest, src, loc)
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
            when {
                index is NumberNode -> {
                    compileAsmRegNum("loadi", dest, index, loc)
                }
                isRegWithOptionalIncOrDec(index) -> {
                    compileAssignRegToMem(dest, index, loc)
                }
                index is IdentifierNode -> errorUnsupportedMemoryLoadIndex(index)
                else -> errorWrongExpression(src)
            }
        }
//        reg.isA() && src is MemArrayNode -> {
//            val index = resolveArg(src.index)
//            when {
//                index is NumberNode -> {
//                    compileAsmNum("lda", index, loc)
//                }
//
//                else -> errorWrongExpression(reg)
//            }
//        }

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
        src is IdentifierNode -> {
            errorUndefinedIdentifier(src)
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
        else -> errorUnsupportedMemoryLoadIndex(index)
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
        is IdentifierNode -> {
            val name = src.name
            if (isKnownLabel(name)) {
                // Deferred resolution: create ProgramMemNode and split into high/low bytes
                val labelNode = ProgramMemNode(loc, name)
                val lowNode = BinaryOperNode(loc, Operator.AND, labelNode, NumberNode(loc, 0xff))
                val highNode = BinaryOperNode(loc, Operator.SHR, labelNode, NumberNode(loc, 8))

                compileAssignRegisterToDeferred(dest.highReg(), highNode, loc)
                compileAssignRegisterToDeferred(dest.lowReg(), lowNode, loc)
            } else {
                errorUndefinedIdentifier(src)
            }
        }

        is VariableNode if (src.variable.arraySize != null) -> {
            val addr = src.variable.offset
            val high = NumberNode(loc, addr shr 8 and 0xff, 16)
            val low = NumberNode(loc, addr and 0xff, 16)

            compileAssignRegisterTo(dest.highReg(), high, loc)
            compileAssignRegisterTo(dest.lowReg(), low, loc)
        }
        is RegisterPairNode -> {
            if (src.pair.uppercase() != dest.pair.uppercase()) {
                compileAssignRegisterTo(dest.highReg(), src.highReg(), loc)
                compileAssignRegisterTo(dest.lowReg(), src.lowReg(), loc)
            }
        }
        is RegisterGroupNode -> {
            if (src.size() != 2) {
                errorWrongExpression(src)
            }
            compileAssignRegisterTo(dest.highReg(), src.highReg(), loc)
            compileAssignRegisterTo(dest.lowReg(), src.lowReg(), loc)
        }

        else -> {
            errorWrongExpression(loc)
        }
    }
}

fun ViperRatCompiler.compileAssignGroupTo(dest: RegisterGroupNode, right: Node, loc: SourceLocation) {
    if (dest.size() != 2) {
        errorWrongExpression(dest)
    }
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
        is IdentifierNode -> {
            val name = src.name
            if (isKnownLabel(name)) {
                // Deferred resolution: create ProgramMemNode and split into high/low bytes
                val labelNode = ProgramMemNode(loc, name)
                val lowNode = BinaryOperNode(loc, Operator.AND, labelNode, NumberNode(loc, 0xff))
                val highNode = BinaryOperNode(loc, Operator.SHR, labelNode, NumberNode(loc, 8))

                compileAssignRegisterToDeferred(dest.highReg(), highNode, loc)
                compileAssignRegisterToDeferred(dest.lowReg(), lowNode, loc)
            } else {
                errorUndefinedIdentifier(src)
            }
        }
        is VariableNode if (src.variable.arraySize != null) -> {
            val addr = src.variable.offset
            val high = NumberNode(loc, addr shr 8 and 0xff, 16)
            val low = NumberNode(loc, addr and 0xff, 16)

            compileAssignRegisterTo(dest.highReg(), high, loc)
            compileAssignRegisterTo(dest.lowReg(), low, loc)
        }
        is RegisterPairNode -> {
            compileAssignRegisterTo(dest.highReg(), src.highReg(), loc)
            compileAssignRegisterTo(dest.lowReg(), src.lowReg(), loc)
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

/**
 * Compiles the `<-` operator: an assignment to a register pair/group whose value is
 * computed through the scratch register R0 (R0's previous value is clobbered).
 */
internal fun ViperRatCompiler.compileArrowLeftOp(binop: BinaryOperNode) {
    val dest = resolveArg(binop.left)
    val right = resolveArg(binop.right)
    if (right is BinaryOperNode && right.operator != Operator.ASSIGN) {
        val simplified = simplifyBinaryOp(right)
        if (simplified is BinaryOperNode && dest.isRegBasedPair()) {
            compileArrowLeftBinaryOpToPair(dest, simplified, binop.getLocation())
        } else if (simplified is BinaryOperNode && dest is RegisterNode) {
            compileArrowLeftBinaryOpToReg(dest, simplified, binop.getLocation())
        } else {
            compileAssignOpViper(dest, simplified, binop.getLocation())
        }
    } else {
        compileAssignOpViper(dest, right, binop.getLocation())
    }
}

/**
 * Compiles `<-` whose destination is a single register and whose value is a binary
 * operation: the operation is evaluated into the scratch register R0 (R0's previous
 * value is clobbered and is not preserved), then R0 is moved into the destination.
 */
private fun ViperRatCompiler.compileArrowLeftBinaryOpToReg(dest: RegisterNode, binop: BinaryOperNode, loc: SourceLocation) {
    val r0 = RegisterNode(loc, "R0")
    compileAssignOpViper(r0, binop, loc)
    if (dest.reg != r0.reg) {
        compileAsmRegReg("mov", dest, r0, loc)
    }
}

private fun ViperRatCompiler.regBasedPairRegs(node: Node): Pair<RegisterNode, RegisterNode> = when (node) {
    is RegisterPairNode -> node.highReg() to node.lowReg()
    is RegisterGroupNode -> node.highReg() to node.lowReg()
    else -> errorWrongExpression(node)
}

private fun ViperRatCompiler.compileArrowLeftBinaryOpToPair(dest: Node, binop: BinaryOperNode, loc: SourceLocation) {
    // Collect the left spine of the operation chain (innermost first)
    val spine = ArrayList<BinaryOperNode>()
    var cur = binop
    while (true) {
        spine.add(cur)
        val left = resolveArg(cur.left)
        if (left is BinaryOperNode) {
            cur = left
        } else {
            break
        }
    }
    spine.reverse()

    var base = resolveArg(spine[0].left)
    if (spine.size == 1) {
        val left = resolveArg(spine[0].left)
        val operand = resolveArg(spine[0].right)
        // When the right operand is register-based, it serves as the base
        // and the left operand is added to it; otherwise the left operand is the base.
        if (operand.isRegBasedPair()) {
            base = operand
            spine[0] = BinaryOperNode(spine[0].getLocation(), spine[0].operator, operand, left)
        }
    }

    val (destHigh, destLow) = regBasedPairRegs(dest)
    val (baseHigh, baseLow) = regBasedPairRegs(base)
    val r0 = RegisterNode(loc, "R0")

    // Low byte: R0 = baseLow (+/-) operands, then store to the low byte of dest
    if (baseLow.reg != r0.reg) {
        compileAsmRegReg("mov", r0, baseLow, loc)
    }
    for (op in spine) {
        compileArrowLeftOpR0(r0, op, lowByte = true, loc)
    }
    if (destLow.reg != r0.reg) {
        compileAsmRegReg("mov", destLow, r0, loc)
    }

    // High byte: R0 = baseHigh (+/-) operands with carry, then store to the high byte of dest
    if (baseHigh.reg != r0.reg) {
        compileAsmRegReg("mov", r0, baseHigh, loc)
    }
    for (op in spine) {
        compileArrowLeftOpR0(r0, op, lowByte = false, loc)
    }
    if (destHigh.reg != r0.reg) {
        compileAsmRegReg("mov", destHigh, r0, loc)
    }
}

private fun ViperRatCompiler.compileArrowLeftOpR0(r0: RegisterNode, op: BinaryOperNode, lowByte: Boolean, loc: SourceLocation) {
    val operand = resolveArg(op.right)
    val sub = op.operator == Operator.MINUS
    val regLowCmd = if (sub) "sub" else "add"
    val regHighCmd = if (sub) "sbc" else "adc"
    when (operand) {
        is RegisterPairNode -> {
            val reg = if (lowByte) operand.lowReg() else operand.highReg()
            compileAsmRegReg(if (lowByte) regLowCmd else regHighCmd, r0, reg, loc)
        }
        is RegisterGroupNode if operand.size() == 2 -> {
            val reg = if (lowByte) operand.lowReg() else operand.highReg()
            compileAsmRegReg(if (lowByte) regLowCmd else regHighCmd, r0, reg, loc)
        }
        is NumberNode -> {
            val value = operand.value
            val byte = if (lowByte) value and 0xff else (value shr 8) and 0xff
            val cmd = when {
                lowByte && sub -> "subi"
                lowByte -> "addi"
                sub -> "sbci"
                else -> "adci"
            }
            compileAsmRegNum(cmd, r0, byte, loc)
        }
        is VariableNode -> {
            val addr = operand.variable.offset
            val byte = if (lowByte) addr and 0xff else (addr shr 8) and 0xff
            val cmd = when {
                lowByte && sub -> "subi"
                lowByte -> "addi"
                sub -> "sbci"
                else -> "adci"
            }
            compileAsmRegNum(cmd, r0, byte, loc)
        }
        else -> errorWrongExpression(operand)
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
        if (dest.index.value !in 0..0xff) {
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
                errorWrongExpression(right)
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
internal fun Node.isLowerReg() = this is RegisterNode && this.reg.uppercase() in lowerRegsSet
internal fun Node.isRegBasedPair() = this is RegisterPairNode || (this is RegisterGroupNode && size() == 2)

