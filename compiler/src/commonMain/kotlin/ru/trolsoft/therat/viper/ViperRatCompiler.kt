package ru.trolsoft.therat.viper

import ru.trolsoft.compiler.compiler.*
import ru.trolsoft.compiler.general.DataType
import ru.trolsoft.compiler.general.StructuredData
import ru.trolsoft.compiler.general.Var
import ru.trolsoft.compiler.lexer.FileLoader
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.lexer.TokenStream
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.compiler.utils.ConsoleReporter
import ru.trolsoft.therat.arch.ArgLabel
import ru.trolsoft.therat.arch.ArgNumberWithRadix
import ru.trolsoft.therat.arch.AsmArg
import ru.trolsoft.therat.arch.DeferredNumberArg
import ru.trolsoft.therat.arch.LabelResolver
import ru.trolsoft.therat.arch.viper.*
import ru.trolsoft.therat.viper.compile.*

class ViperRatCompiler(
    encodingsPath: String,
    console: ConsoleReporter,
    fileLoader: FileLoader? = null
) : Compiler(
    ViperScanner(), encodingsPath, console, fileLoader
) {
    private val structures = mutableMapOf<String, StructuredData>()
    private val externalAddresses = mutableMapOf<String, Int>()
    private val pins = mutableMapOf<String, Int>()
    private var chipSize = 40
    private var varBaseOffset: Int = 0

    private var ast: ViperAstNode? = null

    override fun parse(stream: TokenStream): AstNode = ViperRatParser(stream, scanner).parse()


    internal val dataBlockLabels = mutableMapOf<String, Int>()
    private val procAddresses = mutableMapOf<String, Int>()

    // Total emitted size (code + data) of each compiled procedure, for sizeof(proc)
    internal val procSizes = mutableMapOf<String, Int>()
    private var procStartBytes = 0

    override fun handleProcStartHooks(proc: ProcNode, location: SourceLocation) {
        // Track procedure start offsets so deferred label resolution can find
        // them later (ASM generator stores labels with offset -1 and cannot resolve them)
        updateProgramOffset()
        procAddresses[proc.name] = currentProgramOffset
        procStartBytes = totalBytes
    }

    override fun handleProcEndHooks(proc: ProcNode, location: SourceLocation, bodyStartCommands: Int) {
        procSizes[proc.name] = totalBytes - procStartBytes
    }

    override fun compile(ast: AstNode) {
        this.ast = ast as ViperAstNode
        this.structures.putAll(ast.structures)

        preloadProcedures(ast)
        preloadLabels(ast)
        var pendingLabel: String? = null
        for (node in ast) {
            when (node) {
                is ProcNode -> compileProc(node)
                is VarDeclarationNode -> processVar(node)
                is DataArrayDeclarationNode -> processVar(node)
                is UseNode -> processUse(node)
                is DirectiveNode -> processDirective(node)
                is LabelNode -> {
                    addProcLabel(node.name, node.getLocation())
                    pendingLabel = node.name
                }
                is DataBlockNode -> pendingLabel = processDataBock(pendingLabel, node)

                is ExternProcNode -> compileExternProc(node)
                is ConstValueNode -> processConst(node)
                is PinValueNode -> processPin(node)

                else -> TODO("unexpected node: $node")
            }
        }
    }

    private fun processDataBock(pendingLabel: String?, node: DataBlockNode): String? {
        var pendingLabel1 = pendingLabel
        val label = pendingLabel1
        if (label != null) {
            dataBlockLabels[label] = currentProgramOffset
            pendingLabel1 = null
        }
        val size = compileDataBlock(node)
        // Top-level data blocks occupy an even number of bytes (word alignment),
        // so the next top-level label/proc gets a correct address. The padding
        // byte is accounted for in the offset but not emitted into the listing.
//        if (size % 2 != 0) {
//            totalBytes += 1
//        }
        currentProgramOffset = totalBytes
        return pendingLabel1
    }

    private fun processPin(node: PinValueNode) {
        if (node.number !in 1..chipSize) {
            errorWrongPinNumber(node, chipSize)
        }
        val panelPin =
            if (node.number > chipSize / 2) node.number + (40 - chipSize)
            else node.number
        pins[node.name] = panelPin - 1
    }


    override fun resolveArg(arg: Node): Node {
        when (arg) {
            is IdentifierNode -> return resolveIdentifierArg(arg)
            is RegisterNode -> {
                if (isViperPair(arg.reg)) {
                    return RegisterPairNode(arg.getLocation(), arg.reg)
                }
            }
            is CharLiteralNode -> return NumberNode(arg.getLocation(), resolveChar(arg))
            is IndexedNode -> return resolveIndexedArg(arg)
            is BinaryOperNode -> return resolveBinaryOpArg(arg)
            is PrefixOperNode -> return resolvePrefixOpArg(arg)
            is FunctionCallNode -> {
                if (arg.isBuiltin()) {
                    return arg.compileBuiltin(this)
                }
            }
        }
        return arg
    }

    override fun compileAssignOp(leftArg: Node, rightArg: Node, loc: SourceLocation) =
        compileAssignOpViper(leftArg, rightArg, loc)

    override fun compileBinaryOp(binop: BinaryOperNode) =
        when (binop.operator) {
            Operator.ASSIGN -> compileAssignOp(binop)
            Operator.PLUS_ASSIGN -> compilePlusAssignOp(binop)
            Operator.MINUS_ASSIGN -> compilePlusAssignOp(binop)
            Operator.OR_ASSIGN -> compileOrAndXorAssignOp(binop)
            Operator.XOR_ASSIGN -> compileOrAndXorAssignOp(binop)
            Operator.AND_ASSIGN -> compileOrAndXorAssignOp(binop)
            Operator.SHL_ASSIGN -> compileShiftAssignOp(binop)
            Operator.SHR_ASSIGN -> compileShiftAssignOp(binop)
            Operator.MUL_ASSIGN -> compileMulAssignOp(binop)
            Operator.ARROW_LEFT -> compileArrowLeftOp(binop)
            Operator.ARROW_RIGHT -> compileArrowRightOp(binop)

            else -> errorWrongExpression(binop)
        }

    private fun resolveIdentifierArg(arg: IdentifierNode): Node {
        pins[arg.name]?.let { return NumberNode(arg.getLocation(), it) }
        val externalProc = externalAddresses[arg.name]
        if (externalProc != null) {
            return NumberNode(arg.getLocation(), externalProc, 16)
        }
        constValues[arg.name]?.let { constExpr ->
            val resolved = resolveArg(constExpr)
            return resolveArg(resolved)
        }
        // Local consts shadow global consts
        val proc = currentProc
        proc?.getConst(arg.name)?.let { localConst ->
            val resolved = resolveArg(localConst)
            return resolveArg(resolved)
        }
        val inlineArg = resolveInlineArg(arg.name)
        when {
            inlineCallStack.isNotEmpty() && inlineArg != null -> {
                return resolveArg(inlineArg)
            }

            proc != null && proc.hasUse(arg.name) -> {
                return proc.getUse(arg.name)!!.reg
            }

            proc != null && proc.hasArg(arg) -> {
                val procArg = proc.getArg(arg) ?: internalError()
                return resolveArg(procArg)
            }

//            uses.containsKey(arg.name) -> {
//                return uses[arg.name]?.reg ?: internalError()
//            }

            getVar(arg.name) != null -> {
                val variable = getVar(arg.name)!!
                return VariableNode(arg.getLocation(), variable, variable.offset)
            }
//            getExternVar(arg.name) != null -> {
//                val v = getExternVar(arg.name)!!
//                val struct = structures[v.structName]
//                return ResolvedExternVar(arg.getLocation(), arg.name, v.arraySize, v.dataType, struct)
//            }
        }
        return arg
    }

    override fun resolveIndexedArgElse(resolvedName: Node, arg: IndexedNode): Node =
        when (arg.name.name) {
            "port" -> PortArrayNode(arg.getLocation(), resolveArg(arg.index))
            else -> {
                val index = resolveArg(arg.index)
                when (resolvedName) {
                    is VariableNode -> resolveVariableArrayArg(resolvedName, index, arg)
                    else -> arg
                }
            }
        }

    private fun resolveBinaryOpArg(arg: BinaryOperNode): Node {
        if (arg.operator == Operator.ARROW_RIGHT) {
            return resolveRightArrowed(arg)
        } else {
            val left = resolveArg(arg.left)
            val right = resolveArg(arg.right)
            if (left is NumberNode && right is NumberNode) {
                val resolvedNode = BinaryOperNode(arg.getLocation(), arg.operator, left, right)
                return NumberNode(arg.getLocation(), super.calculateConst(resolvedNode), left.radix)
            }
        }
        return arg
    }

    private fun resolveRightArrowed(arg: BinaryOperNode): Node {
        val left = resolveArg(arg.left)
        val right = arg.right as? IdentifierNode ?: resolveArg(arg.right)
        return BinaryOperNode(arg.getLocation(), arg.operator, left, right)
    }

    private fun resolvePrefixOpArg(arg: PrefixOperNode): Node {
        val expr = resolveArg(arg.expression)
        if (arg.operator == Operator.BINARY_NOT && expr is NumberNode) {
            return NumberNode(arg.getLocation(), 0xFF - expr.value, 2)
        }
        return arg
    }

    override fun compileNode(node: Node) {
        when (node) {
            is CompoundStmt -> {
                for (n in node.nodes) {
                    compileNode(n)
                }
            }

            is AssemblerInstrNode -> compileAssembler(node)
            is LabelNode -> {
                if (node.global) {
                    addLabel(node.name, node.getLocation())
                } else {
                    addProcLabel(node.name, node.getLocation())
                }
            }

            is LoopNode -> compileLoop(node)
            is BinaryOperNode -> compileBinaryOp(node)
            is SuffixOperNode -> compileSuffixOp(node)
            is PrefixOperNode -> {
                if (node.operator == Operator.INC || node.operator == Operator.DEC) {
                    compilePrefixOp(node)
                } else {
                    errorUnexpectedExpression(node)
                }
            }
            is IfNode -> compileIf(node)
//            is DoWhileNode -> compileDoWhile(this, node)
            is DataBlockNode -> compileDataBlock(node)
            is FunctionCallNode -> compileInlineOrNextCall(node, ast?.nodes ?: emptyList())
            is UseNode -> processUse(node)
            is SaveregsNode -> processSaveregs(node)
//            is BreakNode -> processBreak(node)
            is ConstValueNode -> { /* already processed */ }
            is PinValueNode -> { /* already processed */ }
            is IdentifierNode -> errorUnexpectedExpression(node)
            else -> {
                errorUnexpectedExpression(node)
                //TODO("${node.javaClass} ${node.getLocation()} $node\n")
            }
        }
    }

    override fun compileAssembler(node: AssemblerInstrNode, comment: String?) {
        val cmd = ViperCmd.getByName(node.instr) ?: errorWrongAssemblerInstruction(node)
        val location = node.getLocation()
        when {
            node.args == null -> addCommand(location, cmd, comment)
            node.args.size == 1 -> {
                val argNode = node.args[0]
                if (cmd == ViperCmd.CALL && argNode is BinaryOperNode && argNode.operator == Operator.ARROW_RIGHT) {
                    compileCallWithResult(argNode) { funcName ->
                        val arg = prepareAsmArgIdentifier(cmd.arg1, funcName)
                        addCommand(location, cmd, comment, arg)
                    }
                } else {
                    val arg = prepareAsmArg(argNode, cmd.arg1)
                    addCommand(location, cmd, comment, arg)
                }
            }

            node.args.size == 2 -> {
                val arg1 = prepareAsmArg(node.args[0], cmd.arg1)
                val arg2 = prepareAsmArg(node.args[1], cmd.arg2)
                addCommand(location, cmd, comment, arg1, arg2)
            }

            else -> errorTooManyArgumentsInAsmInstruction(node)
        }
    }



    private fun prepareAsmArg(node: Node, type: ArgType?): AsmArg =
        when (val arg = resolveArg(node)) {
            is NumberNode -> {
                ArgNumberWithRadix(arg.value, arg.radix)
            }

            is RegisterNode -> {
                ArgReg.fromStr(arg.reg) ?: errorRegisterExpected(arg)
            }

            is RegisterPairNode -> {
                ArgRegPair.fromStr(arg.pair) ?: errorPairExpected(arg)
            }

            is IdentifierNode -> {
                prepareAsmArgIdentifier(type, arg)
            }

            is FunctionCallNode -> {
                compileFunctionCallArgs(arg)
                prepareAsmArg(IdentifierNode(arg.getLocation(), arg.name), type)
            }

            is MemArrayNode -> {
//                if (arg.index.isHL()) {
//                    ArgReg.M
//                } else {
                    errorUnexpectedExpression(node)
//                }
            }

            else -> errorUnexpectedExpression(node)
        }

    private fun prepareAsmArgIdentifier(type: ArgType?, arg: IdentifierNode): ArgLabel = if (type == ArgType.LABEL_ABS || type == ArgType.CONST) {
        val resolver = { _: Int, labelOffset: Int -> labelOffset }
        if (procs.containsKey(arg.name) || labels.contains(arg.name)) {
            ArgLabel(arg.name, arg.name, arg.getLocation(), resolver)
        } else {
            buildArgLabel(arg.name, arg.getLocation(), false, resolver)
        }
    } else if (type == ArgType.LABEL_REL) {
        val resolver = { currentOffset: Int, labelOffset: Int ->
            (labelOffset - currentOffset) - 2
        }
        if (procs.containsKey(arg.name) || getExternProc(arg.name) != null) {
            ArgLabel(arg.name, arg.name, arg.getLocation(), resolver)
        } else {
            buildArgLabel(arg.name, arg.getLocation(), false, resolver)
        }
    } else {
        errorUnexpectedExpression(arg)
    }

    private fun compileExternProc(node: ExternProcNode) {
        val name = node.proc.name
        checkVarOrProcDefined(name, node)
        externalProcs[name] = node.proc
        externalAddresses[name] = node.address!!
    }

    internal fun compileAsmPair(
        cmd: String,
        pair: RegisterPairNode,
        location: SourceLocation,
        comment: String? = null
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(pair))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmLabel(
        cmd: String,
        lbl: String,
        location: SourceLocation,
        comment: String? = null
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(IdentifierNode(location, lbl)))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAssignRegisterToDeferred(dest: RegisterNode, expr: Node, location: SourceLocation) {
        val deferredArg = DeferredNumberArg(expr, this::resolveDeferredLabel)
        addCommand(location, ViperCmd.MOVI, null, ArgReg.fromStr(dest.reg) ?: errorRegisterExpected(dest), deferredArg)
    }

    internal fun resolveDeferredLabel(arg: DeferredNumberArg, labelResolver: LabelResolver): Int {
        val resolved = resolveDeferredLabelNode(arg.node, labelResolver)
        if (resolved is NumberNode) {
            return resolved.value
        }
        errorWrongExpression(arg.node)
    }

    private fun procSizeOfCallArg(node: FunctionCallNode): String {
        val arg = node.args.firstOrNull()
        if (arg !is CallArgumentNode) {
            errorWrongExpression(node)
        }
        val resolved = resolveArg(arg.expr)
        if (resolved is IdentifierNode) {
            return resolved.name
        }
        errorWrongExpression(node)
    }

    internal fun resolveDeferredLabelNode(node: Node, labelResolver: LabelResolver): Node {
        return when (node) {
            is FunctionCallNode if (node.isSizeOf()) -> {
                // sizeof(proc): the size is tracked during compilation of the procedure
                val procName = procSizeOfCallArg(node)
                val size = procSizes[procName] ?: errorProcedureSizeNotFound(procName, node)
                NumberNode(node.getLocation(), size, 16)
            }
            is ProgramMemNode -> {
                // Compiler-side offsets first: the ASM generator stores labels
                // with offset -1 and cannot resolve them, so check the maps
                // tracked during compilation (procs, data blocks, external procs)
                val directOffset = procAddresses[node.label]
                    ?: dataBlockLabels[node.label]
                    ?: externalAddresses[node.label]
                    ?: labelResolver.resolve(node.label)
                    ?: run {
                        // Try to construct local name using currentProc (if available during deferred resolution)
                        val procName = currentProc?.name ?: return@run null
                        labelResolver.resolve("${procName}@${node.label}")
                    }
                    ?: errorLabelNotFound(node)
                NumberNode(node.getLocation(), directOffset)
            }
            is BinaryOperNode -> {
                val left = resolveDeferredLabelNode(node.left, labelResolver)
                val right = resolveDeferredLabelNode(node.right, labelResolver)
                NumberNode(
                    node.getLocation(),
                    calculateConst(BinaryOperNode(node.getLocation(), node.operator, left, right))
                )
            }
            else -> resolveArg(node)
        }
    }

    private fun processSaveregs(node: SaveregsNode) {
        val regs = mutableListOf<Node>()
        for (arg in node.args) {
            when (val reg = resolveArg(arg)) {
                is RegisterNode -> {
                    compileAsmReg("push", reg, arg.getLocation())
                    regs.add(reg)
                }
                is RegisterPairNode -> {
                    val hi = reg.highReg()
                    compileAsmReg("push", hi, arg.getLocation())
                    regs.add(hi)
                    val low = reg.lowReg()
                    compileAsmReg("push", low, arg.getLocation())
                    regs.add(low)
                }
                else -> {
                    errorUnexpectedArgument(arg)
                }
            }
        }
        compileNode(node.body)
        for (arg in regs.reversed()) {
            when (arg) {
                is RegisterNode -> {
                    compileAsmReg("pop", arg, arg.getLocation())
                }
                else -> {
                    internalError()
                }
            }
        }
    }

    private fun compileDataBlock(node: DataBlockNode): Int {
        val dirOffset = directiveOffset
        if (dirOffset != null) {
            org(dirOffset)
            directiveOffset = null
            directiveOffsetNode = null
        }
        val size = when (node.type) {
//            DataType.STRUCTURED -> compileStructuredDataBlock(node)
            DataType.BYTE, DataType.WORD, DataType.DWORD -> compilePrimitiveDataBlock(node)
            else -> errorWrongDataType(node)
        }
        // Count raw data bytes so totalBytes reflects the real program size.
        // sizeof(proc) = totalBytes - procStartBytes, so data inside a proc is
        // measured without alignment padding.
        totalBytes += size
        return size
    }

    internal fun findProcNode(name: String): ProcNode? = procs[name]

    private fun compilePrimitiveDataBlock(node: DataBlockNode): Int {
        var bytes = 0
        for (itm in node) {
            val item = if (itm is BinaryOperNode) resolveArg(itm) else itm
            when (item) {
                is StringLiteralNode -> {
                    if (node.type != DataType.BYTE) {
                        errorNumberExpected(item)
                    }
                    for (i in item.str.indices) {
                        addByte(resolveChar(item, i), item.getLocation())
                        bytes++
                    }
                }

                is NumberNode -> {
                    bytes += compilePrimitiveDataItem(node.type, item)
                }

                is CharLiteralNode -> {
                    if (node.type != DataType.BYTE) {
                        errorNumberExpected(item)
                    }

                    addByte(resolveChar(item), item.getLocation())
                    bytes++
                }

                is IdentifierNode -> {
                    // consts (const X = ...) are substituted as numeric values
                    val resolved = resolveArg(item)
                    if (resolved !is NumberNode) {
                        errorUnexpectedArgument(item)
                    }
                    bytes += compilePrimitiveDataItem(node.type, resolved)
                }

                else -> errorUnexpectedArgument(item)
            }
        }
        return bytes
    }

    private fun compilePrimitiveDataItem(type: DataType, value: NumberNode): Int {
        when (type) {
            DataType.BYTE -> addByte(value.value, value.getLocation())
            DataType.WORD -> addWord(value.value, value.getLocation())
            DataType.DWORD -> addDword(value.value, value.getLocation())
            else -> internalError()
        }
        return type.ramSize
    }

    private fun processVar(node: Node) {
        val variable = when (node) {
            is VarDeclarationNode -> {
                if (node.absolute != null) {
                    varBaseOffset = node.absolute
                    variableOffset = 0
                }
                val base = varBaseOffset
                val offset = node.absolute ?: (base + variableOffset)
                val v = Var(node.name, node.dataType, null, offset, node.structName)
                variableOffset += v.ramSize()
                v
            }
            is DataArrayDeclarationNode -> {
                if (node.absolute != null) {
                    varBaseOffset = node.absolute
                    variableOffset = 0
                }
                val base = varBaseOffset
                val size = calculateConst(node.size)
                val offset = node.absolute ?: (base + variableOffset)
                val v = Var(node.name, node.dataType, size, offset, node.structName)
                variableOffset += v.ramSize()
                v
            }

            else -> internalError()
        }

        if (vars.containsKey(variable.name)) {
            errorVariableAlreadyExists(variable.name, node)
        }
        if (externalVars.containsKey(variable.name)) {
            errorVariableAlreadyExists(variable.name, node)
        }
        vars[variable.name] = variable
    }

    private fun processDirective(node: DirectiveNode) {
        when (node.name) {
            "org" -> processOrgDirective(node)
            "encoding" -> processEncodingDirective(node)
            "output" -> processOutputDirective(node)
            "chip_size" -> processChipSizeDirective(node)
            else -> errorInvalidDirective(node)
        }
    }

    override fun processOrgDirective(node: DirectiveNode) {
        super.processOrgDirective(node)

        if (outputStartOffset == null) {
            setBinaryStartOffset(directiveOffset!!)
            outputStartOffset = directiveOffset
        } else {
            TODO()
        }
    }

    private fun processChipSizeDirective(node: DirectiveNode) {
        val args = node.args ?: errorArgumentExpected(node)
        if (args.size != 1) {
            errorTooManyArgumentsInDirective(node)
        }
        val arg = args[0]
        if (arg !is NumberNode) {
            errorNumberExpected(arg)
        }
        val n = arg.value
        if (n !in 2..40 || n % 2 != 0) {
            errorInvalidChipSize(node)
        }
        chipSize = n
    }

    internal fun RegisterPairNode.lowReg() =
        when (this.pair) {
            "RX" -> RegisterNode(getLocation(), "R2")
            "RY" -> RegisterNode(getLocation(), "R4")
            "RZ" -> RegisterNode(getLocation(), "R6")
            else -> internalError()
        }

    internal fun RegisterPairNode.highReg() =
        when (this.pair) {
            "RX" -> RegisterNode(getLocation(), "R3")
            "RY" -> RegisterNode(getLocation(), "R5")
            "RZ" -> RegisterNode(getLocation(), "R7")
            else -> internalError()
        }

    internal fun isKnownLabel(name: String): Boolean =
        externalAddresses.containsKey(name) || procs.containsKey(name) || labels.contains(name)

    internal fun isPinRef(name: String): Boolean = name in pins

    internal fun pinNumber(name: String): Int = pins[name] ?: internalError()

    internal fun compilePinJump(cmd: String, pin: Int, label: String, location: SourceLocation) {
        val cmdNode = AssemblerInstrNode(
            location,
            cmd,
            listOf(NumberNode(location, pin), IdentifierNode(location, label))
        )
        compileAssembler(cmdNode)
    }

}

internal fun errorUnsupportedMemoryLoadIndex(pair: RegisterPairNode): Nothing {
    throw CompilerException("Memory load requires RZ register pair as index", pair.getLocation())
}

internal fun errorUnsupportedMemoryStoreIndex(pair: RegisterPairNode): Nothing {
    throw CompilerException("Memory store requires RY register pair as index", pair.getLocation())
}

internal fun errorWrongPinNumber(node: PinValueNode, chipSize: Int): Nothing {
    throw CompilerException("Wrong pin number (1..$chipSize expected).", node.getLocation())
}

internal fun errorInvalidChipSize(node: DirectiveNode): Nothing {
    throw CompilerException("Wrong chip size (even number, 2..40 expected).", node.getLocation())
}

