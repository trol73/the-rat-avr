package ru.trolsoft.therat.riscv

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
import ru.trolsoft.therat.arch.ArgNumber
import ru.trolsoft.therat.arch.ArgNumberWithRadix
import ru.trolsoft.therat.arch.AsmArg
import ru.trolsoft.therat.arch.riscv.ArgReg
import ru.trolsoft.therat.arch.riscv.ArgType
import ru.trolsoft.therat.arch.riscv.RiscvCmd
import ru.trolsoft.therat.riscv.compile.*

/**
 * RAT compiler for RISC-V (RV32IM).
 *
 * Memory model:
 *  - code is emitted at `$org` (default 0);
 *  - variables live in a data segment based at [dataBase] (default 0x1000) and
 *    are addressed GP-relative (`lw/sw off(gp)`) when within +/-2KiB of the base,
 *    otherwise the absolute address is materialized with `lui`+`addi`;
 *  - the GP register is initialized to [dataBase] in the program prologue.
 *
 * Calling convention (v1): explicit registers in the procedure declaration,
 * AVR-style (`proc foo(a: A0) -> (res: A0)`). A call lays the arguments into the
 * declared registers (base [Compiler] mechanics) and emits `jal`.
 */
class RiscvRatCompiler(
    encodingsPath: String,
    console: ConsoleReporter,
    fileLoader: FileLoader? = null,
    internal val dataBase: Int = DEFAULT_DATA_BASE
) : Compiler(
    RiscvScanner(), encodingsPath, console, fileLoader
) {
    companion object {
        /** Default base address of the data segment (4 KiB). */
        const val DEFAULT_DATA_BASE = 0x0000_1000
    }

    private val structures0 = mutableMapOf<String, StructuredData>()
    private val externalAddresses = mutableMapOf<String, Int>()

    private var ast: RiscvAstNode? = null

    override fun parse(stream: TokenStream): AstNode = RiscvRatParser(stream, scanner).parse()

    override fun createAsmGenerator() = RiscvAsmFileGenerator()

    // ------------------------------------------------------------------
    // Top-level compile
    // ------------------------------------------------------------------

    override fun compile(ast: AstNode) {
        this.ast = ast as RiscvAstNode
        structures0.putAll(ast.structures)

        preloadProcedures(ast)
        preloadLabels(ast)

        // Program prologue: initialize the global-pointer (data base) register.
        val prologueLoc = if (ast.nodes.isNotEmpty()) ast.nodes.first().getLocation() else SourceLocation("", 0, 0)
        compileLoadConst(ArgReg.GP, dataBase, prologueLoc)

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
                is DataBlockNode -> pendingLabel = processDataBlock(pendingLabel, node)
                is ExternProcNode -> compileExternProc(node)
                is ExternVarNode -> compileExternVar(node)
                is ConstValueNode -> processConst(node)
                else -> TODO("unexpected node: $node")
            }
        }
        checkCodeDataCollision()
    }

    private fun processDataBlock(pendingLabel: String?, node: DataBlockNode): String? {
        var pending = pendingLabel
        if (pending != null) {
            // The label preceding a data block points at the first data byte.
            addProcLabel(pending, node.getLocation())
            pending = null
        }
        compileDataBlock(node)
        return pending
    }

    // ------------------------------------------------------------------
    // Identifier / expression resolution
    // ------------------------------------------------------------------

    override fun resolveArg(arg: Node): Node {
        when (arg) {
            is IdentifierNode -> return resolveIdentifierArg(arg)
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

    private fun resolveIdentifierArg(arg: IdentifierNode): Node {
        // External procedure address (for `jal`/`lui`-style references).
        externalAddresses[arg.name]?.let {
            return NumberNode(arg.getLocation(), it, 16)
        }
        constValues[arg.name]?.let { constExpr ->
            return resolveArg(resolveArg(constExpr))
        }
        // Local consts shadow global consts.
        currentProc?.getConst(arg.name)?.let { localConst ->
            return resolveArg(resolveArg(localConst))
        }
        val inlineArg = resolveInlineArg(arg.name)
        when {
            inlineCallStack.isNotEmpty() && inlineArg != null -> {
                return resolveArg(inlineArg)
            }

            currentProc != null && currentProc!!.hasUse(arg.name) -> {
                return currentProc!!.getUse(arg.name)!!.reg
            }

            currentProc != null && currentProc!!.hasArg(arg) -> {
                val procArg = currentProc!!.getArg(arg) ?: internalError()
                return resolveArg(procArg)
            }

            getVar(arg.name) != null -> {
                val variable = getVar(arg.name)!!
                return VariableNode(arg.getLocation(), variable, getVariableAddress(variable))
            }

            getExternVar(arg.name) != null -> {
                // External variables are always absolute; resolve them to a
                // VariableNode so the regular load/store machinery applies.
                val v = getExternVar(arg.name)!!
                return VariableNode(arg.getLocation(), v, v.offset)
            }

            getExternProc(arg.name) != null -> {
                val p = getExternProc(arg.name)!!
                return ResolvedExternProc(arg.getLocation(), arg.name, p.args, p.results)
            }

            uses.containsKey(arg.name) -> {
                return uses[arg.name]?.reg ?: internalError()
            }
        }
        return arg
    }

    override fun resolveIndexedArgElse(resolvedName: Node, arg: IndexedNode): Node {
        val index = resolveArg(arg.index)
        return when (resolvedName) {
            is VariableNode -> {
                // v1 supports constant array subscripts only.
                if (resolvedName.variable.arraySize != null && index !is NumberNode) {
                    errorUnsupportedOperation(arg)
                }
                resolveVariableArrayArg(resolvedName, index, arg)
            }
            else -> arg
        }
    }

    private fun resolveBinaryOpArg(arg: BinaryOperNode): Node {
        if (arg.operator == Operator.ARROW_RIGHT) {
            return resolveRightArrowed(arg)
        }
        val left = resolveArg(arg.left)
        val right = resolveArg(arg.right)
        if (left is NumberNode && right is NumberNode) {
            val resolvedNode = BinaryOperNode(arg.getLocation(), arg.operator, left, right)
            return NumberNode(arg.getLocation(), calculateConst(resolvedNode), left.radix)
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
            // 32-bit bitwise NOT.
            return NumberNode(arg.getLocation(), expr.value.inv(), 10)
        }
        return arg
    }

    // ------------------------------------------------------------------
    // Statement dispatch
    // ------------------------------------------------------------------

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
            is DoWhileNode -> compileLoop(LoopNode(node.getLocation(), node.cond, node.body))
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
            is GotoNode -> compileJump(node.label, node.getLocation())
            is DataBlockNode -> compileDataBlock(node)
            is FunctionCallNode -> compileRiscvCall(node)
            is UseNode -> processUse(node)
            is SaveregsNode -> errorUnsupportedOperation(node)
            is BreakNode -> {
                val endLabel = getCycleEndLabel() ?: errorParentCycleNotFound(node)
                compileJump(endLabel, node.getLocation())
            }
            is ContinueNode -> {
                val startLabel = getCycleStartLabel() ?: errorParentCycleNotFound(node)
                compileJump(startLabel, node.getLocation())
            }
            is ConstValueNode -> { /* already processed */ }
            is IdentifierNode -> errorUnexpectedExpression(node)
            else -> errorUnexpectedExpression(node)
        }
    }

    /**
     * RAT statement-level call. Inline procedures are inlined by the base
     * machinery; non-inline ones get a real `jal RA, proc` (unlike the AVR
     * fall-through model the callee may live anywhere and recursion works).
     */
    private fun compileRiscvCall(node: FunctionCallNode) {
        val proc = findProc(node)
        if (proc.inline) {
            compileInlineCall(node, proc)
        } else {
            compileFunctionCallArgs(node)
            compileJalTo(proc.name, node.getLocation())
        }
    }

    override fun handleProcEndHooks(proc: ProcNode, location: SourceLocation, bodyStartCommands: Int) {
        // Non-inline procedures return via the address left in RA by `jal`.
        // An explicit `ret` at the end of the body is kept as written.
        if (!bodyEndsWithRet(proc.body)) {
            addCommand(location, RiscvCmd.RET, null)
        }
    }

    private fun bodyEndsWithRet(body: Node): Boolean = when (body) {
        is CompoundStmt -> body.nodes.isNotEmpty() && bodyEndsWithRet(body.nodes.last())
        is AssemblerInstrNode -> body.instr == "ret"
        else -> false
    }

    // ------------------------------------------------------------------
    // Assembler instructions
    // ------------------------------------------------------------------

    override fun compileAssembler(node: AssemblerInstrNode, comment: String?) {
        val cmd = RiscvCmd.getByName(node.instr)
        if (cmd == null) {
            // Sequence pseudo-instructions are expanded here.
            if (expandPseudoInstruction(node)) {
                return
            }
            errorWrongAssemblerInstruction(node)
        }
        val location = node.getLocation()
        when {
            node.args == null -> addCommand(location, cmd, comment)

            node.args.size == 1 -> {
                val argNode = node.args[0]
                // `jal func() -> dest` with a result.
                if (cmd == RiscvCmd.JAL &&
                    argNode is BinaryOperNode && argNode.operator == Operator.ARROW_RIGHT
                ) {
                    compileCallWithResult(argNode) { funcName ->
                        addCommand(
                            location, cmd, comment,
                            ArgReg.RA, branchLabelArg(funcName.name, location)
                        )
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

            node.args.size == 3 -> {
                val arg1 = prepareAsmArg(node.args[0], cmd.arg1)
                val arg2 = prepareAsmArg(node.args[1], cmd.arg2)
                val arg3 = prepareAsmArg(node.args[2], cmd.arg3)
                addCommand(location, cmd, comment, arg1, arg2, arg3)
            }

            else -> errorTooManyArgumentsInAsmInstruction(node)
        }
    }

    /**
     * Expand sequence pseudo-instructions (not present in [RiscvCmd]) into real
     * instructions. Returns true if the node was handled.
     */
    private fun expandPseudoInstruction(node: AssemblerInstrNode): Boolean {
        val loc = node.getLocation()
        val args = node.args ?: return false
        when (node.instr.lowercase()) {
            "beqz" -> return emitBranch(node, RiscvCmd.BEQ, listOf(args[0], zeroRegNode(loc), args[1]))
            "bnez" -> return emitBranch(node, RiscvCmd.BNE, listOf(args[0], zeroRegNode(loc), args[1]))
            "blez" -> return emitBranch(node, RiscvCmd.BGE, listOf(zeroRegNode(loc), args[0], args[1]))
            "bgez" -> return emitBranch(node, RiscvCmd.BGE, listOf(args[0], zeroRegNode(loc), args[1]))
            "bltz" -> return emitBranch(node, RiscvCmd.BLT, listOf(args[0], zeroRegNode(loc), args[1]))
            "bgtz" -> return emitBranch(node, RiscvCmd.BLT, listOf(zeroRegNode(loc), args[0], args[1]))
            "bgt" -> return emitBranch(node, RiscvCmd.BLT, listOf(args[1], args[0], args[2]))
            "ble" -> return emitBranch(node, RiscvCmd.BGE, listOf(args[1], args[0], args[2]))
            "bgtu" -> return emitBranch(node, RiscvCmd.BLTU, listOf(args[1], args[0], args[2]))
            "bleu" -> return emitBranch(node, RiscvCmd.BGEU, listOf(args[1], args[0], args[2]))
            "seqz" -> {
                // seqz rd, rs  ==  sltiu rd, rs, 1
                val rd = prepareAsmArg(args[0], ArgType.REG)
                val rs = prepareAsmArg(args[1], ArgType.REG)
                addCommand(loc, RiscvCmd.SLTIU, null, rd, rs, ArgNumber(1))
                return true
            }
            "snez" -> {
                // snez rd, rs  ==  sltu rd, zero, rs
                val rd = prepareAsmArg(args[0], ArgType.REG)
                val rs = prepareAsmArg(args[1], ArgType.REG)
                addCommand(loc, RiscvCmd.SLTU, null, rd, ArgReg.ZERO, rs)
                return true
            }
            "sltz" -> {
                // sltz rd, rs  ==  slt rd, zero, rs
                val rd = prepareAsmArg(args[0], ArgType.REG)
                val rs = prepareAsmArg(args[1], ArgType.REG)
                addCommand(loc, RiscvCmd.SLT, null, rd, ArgReg.ZERO, rs)
                return true
            }
            "sgtz" -> {
                // sgtz rd, rs  ==  slt rd, rs, zero
                val rd = prepareAsmArg(args[0], ArgType.REG)
                val rs = prepareAsmArg(args[1], ArgType.REG)
                addCommand(loc, RiscvCmd.SLT, null, rd, rs, ArgReg.ZERO)
                return true
            }
            else -> return false
        }
    }

    private fun zeroRegNode(loc: SourceLocation) = RegisterNode(loc, "ZERO")

    private fun emitBranch(node: AssemblerInstrNode, cmd: RiscvCmd, argNodes: List<Node>): Boolean {
        val loc = node.getLocation()
        val a1 = prepareAsmArg(argNodes[0], cmd.arg1)
        val a2 = prepareAsmArg(argNodes[1], cmd.arg2)
        val a3 = prepareAsmArg(argNodes[2], cmd.arg3)
        addCommand(loc, cmd, null, a1, a2, a3)
        return true
    }

    // ------------------------------------------------------------------
    // AsmArg preparation
    // ------------------------------------------------------------------

    internal fun prepareAsmArg(node: Node, type: ArgType?): AsmArg =
        when (val arg = resolveArg(node)) {
            is NumberNode -> ArgNumberWithRadix(arg.value, arg.radix)

            is RegisterNode -> ArgReg.fromStr(arg.reg) ?: errorRegisterExpected(arg)

            is IdentifierNode -> prepareAsmArgIdentifier(type, arg)

            is VariableNode -> {
                // A bare variable reference in a numeric position is its address.
                ArgNumber(arg.address)
            }

            is FunctionCallNode -> {
                compileFunctionCallArgs(arg)
                prepareAsmArg(IdentifierNode(arg.getLocation(), arg.name), type)
            }

            else -> errorUnexpectedExpression(node)
        }

    private fun prepareAsmArgIdentifier(type: ArgType?, arg: IdentifierNode): ArgLabel {
        // Absolute label reference (procedure/data address).
        val absResolver = { _: Int, labelOffset: Int -> labelOffset }
        // PC-relative label reference (branches/jumps). All RISC-V instructions
        // are 4 bytes and branch/jump immediates are relative to the current
        // instruction, so the offset is simply (label - current).
        val relResolver = { currentOffset: Int, labelOffset: Int -> labelOffset - currentOffset }

        return if (type == ArgType.LABEL) {
            if (procs.containsKey(arg.name) || getExternProc(arg.name) != null || labels.contains(arg.name)) {
                ArgLabel(arg.name, arg.name, arg.getLocation(), relResolver)
            } else {
                buildArgLabel(arg.name, arg.getLocation(), false, relResolver)
            }
        } else {
            if (procs.containsKey(arg.name) || labels.contains(arg.name) || getExternProc(arg.name) != null) {
                ArgLabel(arg.name, arg.name, arg.getLocation(), absResolver)
            } else {
                buildArgLabel(arg.name, arg.getLocation(), false, absResolver)
            }
        }
    }

    // ------------------------------------------------------------------
    // Code generation helpers
    // ------------------------------------------------------------------

    internal fun compileJump(label: String, location: SourceLocation, comment: String? = null) {
        val cmdNode = AssemblerInstrNode(location, "j", listOf(IdentifierNode(location, label)))
        compileAssembler(cmdNode, comment)
    }

    /**
     * Label argument for a PC-relative branch/jump: all RISC-V instructions are
     * 4 bytes wide and branch/jump immediates are relative to the current
     * instruction, so the resolver is simply (label - current).
     */
    internal fun branchLabelArg(name: String, location: SourceLocation): ArgLabel {
        val relResolver: (Int, Int) -> Int = { currentOffset, labelOffset -> labelOffset - currentOffset }
        return buildArgLabel(name, location, false, relResolver)
    }

    /** `b<cmd> rs, zero, label` — branch on a register compared against zero. */
    internal fun compileBranch(cmd: RiscvCmd, rs: ArgReg, label: String, location: SourceLocation) {
        require(cmd == RiscvCmd.BEQ || cmd == RiscvCmd.BNE) { "expected BEQ/BNE but $cmd found" }
        addCommand(location, cmd, null, rs, ArgReg.ZERO, branchLabelArg(label, location))
    }

    /** `jal ra, label` — call a non-inline procedure. */
    internal fun compileJalTo(procName: String, location: SourceLocation) {
        addCommand(location, RiscvCmd.JAL, null, ArgReg.RA, branchLabelArg(procName, location))
    }

    /** Emit a raw instruction; internal so the compile/ extensions can use it. */
    internal fun emitCmd(location: SourceLocation, cmd: RiscvCmd, comment: String?, vararg args: AsmArg) {
        addCommand(location, cmd, comment, *args)
    }

    internal fun compileAsmRegRegNum(cmd: String, reg1: RegisterNode, reg2: RegisterNode, num: NumberNode, location: SourceLocation, comment: String? = null) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(reg1, reg2, num))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmRegRegLabel(cmd: String, reg1: RegisterNode, reg2: RegisterNode, label: String, location: SourceLocation, comment: String? = null) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(reg1, reg2, IdentifierNode(location, label)))
        compileAssembler(cmdNode, comment)
    }

    /**
     * Materialize a 32-bit constant into [dest] using `lui`+`addi` (or a single
     * `addi`/`li` when the value fits in a 12-bit immediate).
     */
    internal fun compileLoadConst(dest: ArgReg, value: Int, loc: SourceLocation) {
        if (value in -2048..2047) {
            // li dest, value  ==  addi dest, zero, value
            addCommand(loc, RiscvCmd.ADDI, null, dest, ArgReg.ZERO, ArgNumber(value))
        } else {
            // Round up so the lower 12 bits (addi) always fit in a signed 12-bit
            // immediate; lui then carries the upper 20 bits.
            // -0x1000 == 0xffff_f000 as a 32-bit Int mask.
            val upper = (value + 0x800) and -0x1000
            // Arithmetic shr yields the correct signed 20-bit lui immediate,
            // including for addresses with bit 31 set (e.g. 0x8000_0000).
            val luiValue = upper shr 12
            val low = value - upper
            addCommand(loc, RiscvCmd.LUI, null, dest, ArgNumber(luiValue))
            if (low != 0) {
                addCommand(loc, RiscvCmd.ADDI, null, dest, dest, ArgNumber(low))
            }
        }
    }

    // --- low-level load/store primitives ---------------------------------

    internal fun regArg(reg: RegisterNode): ArgReg =
        ArgReg.fromStr(reg.reg) ?: errorRegisterExpected(reg)

    /** dest = mem[address] with the given width (BYTE/WORD/DWORD/PTR). */
    internal fun compileLoad(dest: ArgReg, address: Int, dataType: DataType, loc: SourceLocation) {
        val cmd = when (dataType) {
            DataType.BYTE -> RiscvCmd.LBU
            DataType.WORD -> RiscvCmd.LHU
            DataType.DWORD, DataType.PTR -> RiscvCmd.LW
            else -> errorUnsupportedLoadStore(dataType, loc)
        }
        loadStoreAt(dest, address, cmd, loc)
    }

    /** mem[address] = src with the given width (BYTE/WORD/DWORD/PTR). */
    internal fun compileStore(src: ArgReg, address: Int, dataType: DataType, loc: SourceLocation) {
        val cmd = when (dataType) {
            DataType.BYTE -> RiscvCmd.SB
            DataType.WORD -> RiscvCmd.SH
            DataType.DWORD, DataType.PTR -> RiscvCmd.SW
            else -> errorUnsupportedLoadStore(dataType, loc)
        }
        loadStoreAt(src, address, cmd, loc)
    }

    private fun loadStoreAt(reg: ArgReg, address: Int, cmd: RiscvCmd, loc: SourceLocation) {
        val offset = address - dataBase
        if (offset in -2048..2047) {
            // GP-relative: lw/sw off(gp)
            addCommand(loc, cmd, null, reg, ArgReg.GP, ArgNumber(offset))
        } else {
            // Far address: materialize it into a scratch register first. The
            // scratch is allocated from the temp pool so it never collides with
            // registers already in use by an enclosing expression.
            val tmp = allocTemp(loc)
            compileLoadConst(tmp, address, loc)
            addCommand(loc, cmd, null, reg, tmp, ArgNumber(0))
            freeTemp(tmp)
        }
    }

    private fun errorUnsupportedLoadStore(dataType: DataType, loc: SourceLocation): Nothing {
        throw CompilerException("Unsupported data type for load/store: $dataType", loc)
    }

    // --- temporary register allocator ------------------------------------
    // Expression evaluation needs scratch registers. Only the T registers are
    // used as scratch (A registers hold procedure arguments, S are callee-saved).

    private val tempPool = arrayOf(
        ArgReg.T0, ArgReg.T1, ArgReg.T2, ArgReg.T3, ArgReg.T4, ArgReg.T5, ArgReg.T6
    )
    private val activeTemps = mutableSetOf<ArgReg>()

    internal fun allocTemp(loc: SourceLocation): ArgReg {
        for (t in tempPool) {
            if (!activeTemps.contains(t)) {
                activeTemps.add(t)
                return t
            }
        }
        throw CompilerException("Out of temporary registers", loc)
    }

    internal fun freeTemp(t: ArgReg) {
        activeTemps.remove(t)
    }

    // ------------------------------------------------------------------
    // Variables and data
    // ------------------------------------------------------------------

    internal fun processVar(node: Node) {
        val (name, dataType, arraySize, structName, absolute) = when (node) {
            is VarDeclarationNode ->
                Quint(name = node.name, dataType = node.dataType, arraySize = null, structName = node.structName, absolute = node.absolute)
            is DataArrayDeclarationNode ->
                Quint(name = node.name, dataType = node.dataType, arraySize = calculateConst(node.size), structName = node.structName, absolute = node.absolute)
            else -> internalError()
        }
        val offset = absolute ?: (dataBase + variableOffset)
        val v = Var(name, dataType, arraySize, offset, structName)
        val itemSize = if (dataType == DataType.STRUCTURED) {
            val s = structures0[structName] ?: throw CompilerException("Unknown struct type: $structName", node.getLocation())
            s.getSize()
        } else {
            v.ramSize()
        }
        variableOffset += itemSize
        if (vars.containsKey(v.name)) {
            errorVariableAlreadyExists(v.name, node)
        }
        if (externalVars.containsKey(v.name)) {
            errorVariableAlreadyExists(v.name, node)
        }
        vars[v.name] = v
    }

    private data class Quint(
        val name: String,
        val dataType: DataType,
        val arraySize: Int?,
        val structName: String?,
        val absolute: Int?
    )

    private fun compileDataBlock(node: DataBlockNode): Int {
        val dirOffset = directiveOffset
        if (dirOffset != null) {
            org(dirOffset)
            directiveOffset = null
            directiveOffsetNode = null
        }
        val size = when (node.type) {
            DataType.BYTE, DataType.WORD, DataType.DWORD, DataType.QWORD -> compilePrimitiveDataBlock(node)
            else -> errorWrongDataType(node)
        }
        totalBytes += size
        currentProgramOffset = totalBytes
        return size
    }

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
            DataType.QWORD -> {
                addDword(value.value, value.getLocation())
                addDword(0, value.getLocation())
            }
            else -> internalError()
        }
        return type.ramSize
    }

    private fun processDirective(node: DirectiveNode) {
        when (node.name) {
            "org" -> processOrgDirective(node)
            "encoding" -> processEncodingDirective(node)
            "output" -> processOutputDirective(node)
            else -> errorInvalidDirective(node)
        }
    }

    override fun processOrgDirective(node: DirectiveNode) {
        super.processOrgDirective(node)
        if (outputStartOffset == null) {
            setBinaryStartOffset(directiveOffset!!)
            outputStartOffset = directiveOffset
        }
    }

    private fun compileExternProc(node: ExternProcNode) {
        val name = node.proc.name
        checkVarOrProcDefined(name, node)
        externalProcs[name] = node.proc
        node.address?.let { externalAddresses[name] = it }
    }

    private fun compileExternVar(node: ExternVarNode) {
        for (vNode in node) {
            val (name, dataType, arraySize, structName, absolute) = when (vNode) {
                is VarDeclarationNode ->
                    Quint(vNode.name, vNode.dataType, null, vNode.structName, vNode.absolute)
                is DataArrayDeclarationNode ->
                    Quint(vNode.name, vNode.dataType, calculateConst(vNode.size), vNode.structName, vNode.absolute)
                else -> internalError()
            }
            if (absolute == null) {
                errorUnsupportedOperation(vNode)
            }
            val v = Var(name, dataType, arraySize, absolute, structName)
            if (vars.containsKey(name) || externalVars.containsKey(name)) {
                errorVariableAlreadyExists(name, vNode)
            }
            externalVars[name] = v
        }
    }

    internal fun findProcNode(name: String): ProcNode? = procs[name]

    internal fun isKnownLabel(name: String): Boolean =
        externalAddresses.containsKey(name) || procs.containsKey(name) || labels.contains(name)

    // ------------------------------------------------------------------
    // 32-bit constant folding (override the AVR-oriented base implementation)
    // ------------------------------------------------------------------

    override fun calculateConst(node: Node): Int =
        when (node) {
            is PrefixOperNode -> when (node.operator) {
                Operator.BINARY_NOT -> calculateConst(node.expression).inv()
                Operator.LOGICAL_NOT -> if (calculateConst(node.expression) == 0) 1 else 0
                Operator.MINUS -> -calculateConst(node.expression)
                else -> errorWrongExpression(node)
            }

            is IdentifierNode -> {
                constValues[node.name]?.let { return calculateConst(it) }
                currentProc?.getConst(node.name)?.let { return calculateConst(it) }
                errorUndefinedIdentifier(node)
            }

            else -> super.calculateConst(node)
        }

    // ------------------------------------------------------------------
    // Code/data collision check
    // ------------------------------------------------------------------

    private fun checkCodeDataCollision() {
        // Code occupies [org, codeEnd); data starts at dataBase.
        // totalBytes tracks the linear emitted size; if it reaches dataBase the
        // code has run into the data segment.
        if (totalBytes > dataBase) {
            throw CompilerException(
                "Code segment (${totalBytes} bytes) collides with data segment at 0x${dataBase.toString(16)}",
                SourceLocation("", 0, 0)
            )
        }
    }

    // ------------------------------------------------------------------
    // Binary operation dispatch
    // ------------------------------------------------------------------

    override fun compileAssignOp(leftArg: Node, rightArg: Node, loc: SourceLocation) =
        compileAssignOpRiscv(leftArg, rightArg, loc)

    override fun compileBinaryOp(binop: BinaryOperNode) =
        when (binop.operator) {
            Operator.ASSIGN -> compileAssignOp(binop)
            Operator.PLUS_ASSIGN -> compilePlusAssignOp(binop)
            Operator.MINUS_ASSIGN -> compilePlusAssignOp(binop)
            Operator.MUL_ASSIGN -> compileMulAssignOp(binop)
            Operator.OR_ASSIGN -> compileOrAndXorAssignOp(binop)
            Operator.XOR_ASSIGN -> compileOrAndXorAssignOp(binop)
            Operator.AND_ASSIGN -> compileOrAndXorAssignOp(binop)
            Operator.SHL_ASSIGN -> compileShiftAssignOp(binop)
            Operator.SHR_ASSIGN -> compileShiftAssignOp(binop)
            Operator.ARROW_RIGHT -> compileRiscvArrowCall(binop)
            else -> errorWrongExpression(binop)
        }

    /**
     * `procCall(args) -> dest` at statement level. Inline procedures are inlined
     * by the base machinery; non-inline ones get a real `jal RA, proc` before
     * the results are copied to the destination.
     */
    private fun compileRiscvArrowCall(binop: BinaryOperNode) {
        val funcCall = binop.left
        if (funcCall is FunctionCallNode) {
            val proc = findProc(funcCall)
            if (!proc.inline) {
                compileFunctionCallArgs(funcCall)
                compileJalTo(proc.name, funcCall.getLocation())
            }
        }
        compileArrowRightOp(binop, allowNonInline = true)
    }

    internal val structures: Map<String, StructuredData> get() = structures0
}

private fun errorNumberExpected(node: Node): Nothing {
    throw CompilerException("Number expected", node.getLocation())
}