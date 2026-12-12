package ru.trolsoft.compiler.compiler

import kotlinx.io.Buffer
import kotlinx.io.RawSink
import ru.trolsoft.compiler.general.CycleBlock
import ru.trolsoft.compiler.general.Use
import ru.trolsoft.compiler.general.Var
import ru.trolsoft.compiler.generator.*
import ru.trolsoft.compiler.lexer.CachedFileLoader
import ru.trolsoft.compiler.lexer.FileLoader
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.lexer.TokenStream
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.compiler.utils.*
import ru.trolsoft.therat.arch.ArgLabel
import ru.trolsoft.therat.arch.AsmArg
import ru.trolsoft.therat.arch.AsmCmd
import ru.trolsoft.therat.arch.DeferredNumberArg
import ru.trolsoft.therat.lang.Scanner
import ru.trolsoft.therat.preprocessor.Preprocessor

abstract class Compiler(
    protected val scanner: Scanner,
    private val encodingsPath: String,
    private val console: ConsoleReporter,
    loader: FileLoader? = null,
    private val warningListener: ((String) -> Unit)? = null
) {
    protected val ppc = Preprocessor(loader ?: CachedFileLoader(scanner), console)
    private val encodings = mutableMapOf<String, RatEncoding>()

    protected val gens: MutableList<Generator> = mutableListOf()
    private var hexGen: BinaryFileGenerator? = null
    private var binGen: BinaryFileGenerator? = null
    private var asmGen: AsmFileGenerator? = null
    private var listingGen: ListingGenerator? = null
    internal var currentProgramOffset: Int = 0

    protected var totalCommands: Int = 0
    private var lastBlockCommands: Int = 0
    protected var totalBytes: Int = 0
    private var lastBlockBytes: Int = 0

    protected val constValues = mutableMapOf<String, Node>()
    protected val uses = mutableMapOf<String, Use>()
    protected val vars = mutableMapOf<String, Var>()
    protected val procs = mutableMapOf<String, ProcNode>()
    protected val labels = mutableListOf<String>()
    protected val externalVars = mutableMapOf<String, Var>()
    protected val externalProcs = mutableMapOf<String, ProcNode>()
    internal val cycles = Stack<CycleBlock>()
    protected val inlineCallStack = mutableListOf<ProcNode>()
    protected var variableOffset: Int = 0

    private var encoding: String? = null
    protected var inlineLabel = ""
    protected var inlineLabelCounter = 0

    protected var currentProc: Procedure? = null
    protected var directiveOffsetNode: DirectiveNode? = null
    protected var directiveOffset: Int? = null
    protected var outputStartOffset: Int? = null
    private var outputName: String? = null

    abstract fun parse(stream: TokenStream): AstNode

    abstract fun compile(ast: AstNode)
    abstract fun compileNode(node: Node)

    internal abstract fun compileAssembler(node: AssemblerInstrNode, comment: String? = null)
    internal abstract fun resolveArg(arg: Node): Node
    internal abstract fun compileAssignOp(leftArg: Node, rightArg: Node, loc: SourceLocation)
    internal abstract fun compileBinaryOp(binop: BinaryOperNode)

    protected fun getVar(name: String): Var? = vars[name]
    protected fun getExternVar(name: String): Var? = externalVars[name]
    protected fun getExternProc(name: String): ProcNode? = externalProcs[name]
    internal fun getCycleStartLabel(): String? = cycles.peek()?.startLabel
    internal fun getCycleEndLabel(): String? = cycles.peek()?.endLabel
    fun getRamSize(): Int = variableOffset
    internal open fun getVariableAddress(v: Var): Int = v.offset
    protected fun updateProgramOffset() {
        currentProgramOffset = totalBytes
    }


    fun compile(filePath: String) {
        val stream = ppc.process(filePath)
        val ast = parse(stream)
        compile(ast)
        forGens { done() }
    }

    fun addIncludePaths(paths: List<String>) =
        ppc.addIncludePaths(paths)

    protected fun addGenerator(gen: Generator) = gens.add(gen)

    protected inline fun forGens(crossinline action: Generator.() -> Unit) {
        for (gen in gens) {
            gen.action()
        }
    }

    fun addBinaryGenerator(endian: Endian, fillEmpty: Int = 0, startOffset: Int = 0) {
        val gen = BinaryFileGenerator(endian, OutputFormat.BINARY, fillEmpty, startOffset)
        binGen = gen
        addGenerator(gen)
    }

    fun addIntelHexGenerator(endian: Endian, fillEmpty: Int = 0, width: Int = 16) {
        val gen = BinaryFileGenerator(endian, OutputFormat.INTEL_HEX, fillEmpty, width)
        hexGen = gen
        addGenerator(gen)
    }

    fun addAsmListingGenerator(handler: ((ListingRec) -> Unit)?) {
        if (handler != null) {
            val gen = ListingGenerator(if (binGen != null) binGen else hexGen, handler)
            addGenerator(gen)
            listingGen = gen
        }
    }

    protected open fun createAsmGenerator(): AsmFileGenerator = AsmFileGenerator()

    fun addAsmGenerator() {
        val gen = createAsmGenerator()
        asmGen = gen
        addGenerator(gen)
    }

    fun setBinaryStartOffset(offset: Int) {
        binGen?.setStartOffset(offset)
    }

    fun saveBinary(path: String) = binGen!!.write(path)
    fun saveBinary(stream: RawSink) = binGen!!.write(stream)
    fun saveBinary(buffer: Buffer) {
        binGen!!.write(object : RawSink {
            override fun write(source: Buffer, byteCount: Long) {
                buffer.write(source, byteCount)
            }
            override fun flush() {
                buffer.flush()
            }
            override fun close() {
                buffer.close()
            }
        })
    }
    fun saveHex(path: String) = hexGen!!.write(path)
    fun saveHex(stream: RawSink) = hexGen!!.write(stream)
    fun saveAsm(path: String) = asmGen!!.write(path)
    fun saveAsm(stream: RawSink) = asmGen!!.write(stream)
    fun saveMap(path: String) {
        val bg = binGen
        if (bg != null) {
            bg.saveMapFile(path)
        } else {
            hexGen?.saveMapFile(path)
        }
    }
    fun makeListing() = listingGen?.build()

    fun getOutputSize(): Int {
        val bg = binGen
        return if (bg != null) {
            bg.calculateSize()
        } else {
            val hg = hexGen
            hg?.calculateSize() ?: 0
        }
    }

    open fun getFreeFlashSize() = -1


    internal fun addLabel(label: String, location: SourceLocation) {
        forGens { addLabel(label, location) }
    }

    protected fun generateStartProc(name: String, location: SourceLocation) {
        forGens { startProc(name, location) }
    }

    protected fun generateEndProc(name: String, location: SourceLocation) {
        forGens { endProc(name, location) }
    }

    internal fun resolveProcLabel(name: String, location: SourceLocation, withLineNum: Boolean = false): String {
        val proc = currentProc
        if (proc != null) {
            val inlinePart = if (inlineLabel.isEmpty()) "" else "${inlineLabel}__${inlineLabelCounter}"
            return if (withLineNum) {
                "${proc.name}$inlinePart@$name@${location.line}"
            } else {
                "${proc.name}@$name"
            }
        }
        return name
    }

    fun addProcLabel(name: String, location: SourceLocation, withLineNum: Boolean = false): String {
        val label = resolveProcLabel(name, location, withLineNum)
        addLabel(label, location)
        return label
    }

    internal fun buildArgLabel(
        name: String, location: SourceLocation, withLineNum: Boolean,
        resolver: (Int, Int) -> Int
    ): ArgLabel {
        val localName = resolveProcLabel(name, location, withLineNum)
        return ArgLabel(name, localName, location, resolver)
    }


    fun define(name: String, value: String?) {
        if (value == null) {
            ppc.define(name, null)
        } else {
            val buf = Buffer().apply {
                write(value.encodeToByteArray())
            }
            val tokens = scanner.scan("<cmd>", buf)
            ppc.define(name, tokens)
        }
    }

    fun define(str: String) {
        val pos = str.indexOf('=')
        if (pos < 0) {
            define(str, null)
        } else {
            val name = str.substring(0, pos)
            val value = str.substring(pos + 1)
            define(name, value)
        }
    }

    protected fun addCommand(location: SourceLocation, cmd: AsmCmd, vararg args: AsmArg) {
        forGens { addCommand(location, cmd, *args) }
    }

    protected fun org(offset: Int) {
        forGens { org(offset) }
        lastBlockCommands = 0
        lastBlockBytes = 0
    }

    protected fun addLine() {
        forGens {
            if (this is AsmFileGenerator) {
                addLine("\n")
            }
        }
    }

    protected fun addCommand(location: SourceLocation, cmd: AsmCmd, comment: String?, vararg args: AsmArg) {
        totalCommands++
        lastBlockCommands++
        val cmdSize = cmd.size(*args)
        totalBytes += cmdSize
        lastBlockBytes += cmdSize
        forGens { addCommand(location, cmd, comment, *args) }
    }

    protected fun addByte(b: Int, location: SourceLocation) {
        val v = if (b >= -128 && b <= 127) {
            b and 0xff
        } else if (b !in 0..0xff) {
            errorLimitedValueExpected("Byte", location)
        } else {
            b
        }
        forGens { addByte(v, location) }
    }

    protected fun addWord(b: Int, location: SourceLocation) {
        val v = if (b >= -32768 && b <= 32767) {
            b and 0xffff
        } else if (b !in 0..0xffff) {
            errorLimitedValueExpected("Word", location)
        } else {
            b
        }
        forGens { addWord(v, location) }
    }

    protected fun addDword(b: Int, location: SourceLocation) {
        forGens { addDword(b, location) }
    }

    protected fun addByte(b: DeferredNumberArg, location: SourceLocation) {
        forGens { addByte(b, location) }
    }

    protected fun addWord(b: DeferredNumberArg, location: SourceLocation) {
        forGens { addWord(b, location) }
    }

    protected fun addDword(b: DeferredNumberArg, location: SourceLocation) {
        forGens { addDword(b, location) }
    }

    protected fun addValidation(location: SourceLocation, startLabel: String, endLabel: String, maxSize: Int) {
        forGens { addValidation(location, startLabel, endLabel, maxSize) }
    }

    protected fun validateSizes() {
        forGens { validate() }
    }

    open fun calculateConst(node: Node): Int =
        when (node) {
            is NumberNode -> return node.value
            is VariableNode -> return node.address
            is BinaryOperNode -> return calculateBinaryOpConst(node)
            is PrefixOperNode -> {
                return when (node.operator) {
                    Operator.BINARY_NOT -> {
                        val v = calculateConst(node.expression)
                        if (v <= 0xff) {
                            v.inv() and 0xff
                        } else if (v <= 0xffff) {
                            v.inv() and 0xff
                        } else {
                            errorValueTooBig(node.expression)
                        }
                    }
                    Operator.LOGICAL_NOT -> if (calculateConst(node.expression) == 0) 1 else 0
                    else -> errorWrongExpression(node)
                }
            }

            is IdentifierNode -> {
                val c = constValues[node.name] ?: errorUndefinedIdentifier(node)
                return calculateConst(c)
            }

            else -> errorWrongExpression(node)
        }

    private fun Boolean.toInt() = if (this) 1 else 0

    private fun BinaryOperNode.calcConst(operation: (l: Int, t: Int) -> Int) =
        operation(calculateConst(left), calculateConst(right))

    private fun calculateBinaryOpConst(node: BinaryOperNode): Int =
        when (node.operator) {
            Operator.PLUS -> node.calcConst { l, r -> l + r }
            Operator.MINUS -> node.calcConst { l, r -> l - r }
            Operator.MUL -> node.calcConst { l, r -> l * r }
            Operator.DIV -> node.calcConst { l, r -> l / r }
            Operator.MOD -> node.calcConst { l, r -> l % r }
            Operator.SHL -> node.calcConst { l, r -> l shl r }
            Operator.SHR -> node.calcConst { l, r -> l shr r }
            Operator.OR -> node.calcConst { l, r -> l or r }
            Operator.XOR -> node.calcConst { l, r -> l xor r }
            Operator.AND -> node.calcConst { l, r -> l and r }

            Operator.LOGICAL_OR -> node.calcConst { l, r -> (l != 0 || r != 0).toInt() }
            Operator.LOGICAL_AND -> node.calcConst { l, r -> (l != 0 && r != 0).toInt() }
            Operator.EQ -> node.calcConst { l, r -> (l == r).toInt()}
            Operator.NOT_EQ -> node.calcConst { l, r -> (l != r).toInt()}
            Operator.LESS -> node.calcConst { l, r -> (l < r).toInt()}
            Operator.GREAT -> node.calcConst { l, r -> (l > r).toInt()}
            Operator.LESS_EQ -> node.calcConst { l, r -> (l <= r).toInt()}
            Operator.GREAT_EQ -> node.calcConst { l, r -> (l >= r).toInt()}

            else -> errorWrongExpression(node)
    }

    protected fun getLastBlockCommandsCounter() = lastBlockCommands


    fun warning(msg: String, node: Node) {
        val loc = node.getLocation()
        console.warning(msg, loc)
        warningListener?.invoke("${loc.fileName.resolvePath()}:${loc.line}:${loc.column}: $msg")
    }

    protected fun preloadProcedures(ast: AstNode) {
        for (node in ast.nodes) {
            if (node is ProcNode) {
                if (procs.containsKey(node.name)) {
                    errorProcedureAlreadyDefined(node.name, node)
                }
                procs[node.name] = node
            }
        }
    }

    protected fun preloadLabels(ast: AstNode) {
        for (node in ast.nodes) {
            if (node is LabelNode) {
                if (labels.contains(node.name)) {
                    errorLabelAlreadyDefined(node)
                }
                labels.add(node.name)
            }
        }
    }

    protected fun checkVarDefined(name: String, node: Node) {
        if (vars.containsKey(name) || externalVars.containsKey(name)) {
            errorVariableAlreadyExists(name, node)
        }
    }

    protected fun checkProcDefined(name: String, node: Node) {
        if (procs.containsKey(name) || externalProcs.containsKey(name)) {
            errorProcedureAlreadyDefined(name, node)
        }
    }
    protected fun checkVarOrProcDefined(name: String, node: Node) {
        checkVarDefined(name, node)
        checkProcDefined(name, node)
    }

    internal fun compileAsm(
        cmd: String,
        location: SourceLocation,
        comment: String? = null
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, null)
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmReg(
        cmd: String,
        reg: RegisterNode,
        location: SourceLocation,
        comment: String? = null
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(reg))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmRegReg(
        cmd: String,
        reg1: RegisterNode,
        reg2: RegisterNode,
        location: SourceLocation,
        comment: String? = null
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(reg1, reg2))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmRegNum(
        cmd: String,
        reg1: RegisterNode,
        num2: NumberNode,
        location: SourceLocation,
        comment: String? = null
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(reg1, num2))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmRegNum(
        cmd: String,
        reg1: RegisterNode,
        num2: Int,
        location: SourceLocation,
        comment: String? = null,
        radix: Int = 10
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(reg1, NumberNode(location, num2, radix)))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmNum(
        cmd: String,
        num: Int,
        location: SourceLocation,
        comment: String? = null,
        radix: Int = 10
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(NumberNode(location, num, radix)))
        compileAssembler(cmdNode, comment)
    }

    internal fun compileAsmNum(
        cmd: String,
        num: NumberNode,
        location: SourceLocation,
        comment: String? = null,
    ) {
        val cmdNode = AssemblerInstrNode(location, cmd, listOf(num))
        compileAssembler(cmdNode, comment)
    }

    internal fun findProc(node: FunctionCallNode): ProcNode {
        val proc = procs[node.name]
        if (proc != null) {
            return proc
        }
        return externalProcs[node.name] ?: errorProcedureNotFound(node)
    }

    protected fun resolveInlineArg(name: String): Node? {
        if (inlineCallStack.isEmpty()) {
            return null
        }
        for (i in inlineCallStack.size - 1 downTo 0) {
            val proc = inlineCallStack[i]
            val arg = proc.getArg(name)
            if (arg != null) {
                return arg
            }
        }
        return null
    }


    internal fun simplifyBinaryOp(node: BinaryOperNode): Node {
        val left = resolveArg(node.left)
        val right = resolveArg(node.right)
        if (left is BinaryOperNode && right is NumberNode && left.operator != Operator.ARROW_RIGHT) {
            val leftRight = resolveArg(left.right)
            if (leftRight is NumberNode) {
                when {
                    node.operator == Operator.PLUS && left.operator == Operator.PLUS -> {
                        // binop(+, binop(+, X, const1), const2) -> binop(+, X, const1+const2)
                        val leftLeft = resolveArg(left.left)
                        val c = leftRight.value + right.value
                        return simplifyNodePlusConst(leftLeft, c)
                    }
                    node.operator == Operator.PLUS && left.operator == Operator.MINUS -> {
                        // binop(+, binop(-, X, const1), const2) -> binop(+, X, -const1+const2)
                        val leftLeft = resolveArg(left.left)
                        val c = -leftRight.value + right.value
                        return simplifyNodePlusConst(leftLeft, c)
                    }
                    node.operator == Operator.MINUS && left.operator == Operator.PLUS -> {
                        // binop(-, binop(+, X, const1), const2) -> binop(+, X, const1-const2)
                        val leftLeft = resolveArg(left.left)
                        val c =  leftRight.value - right.value
                        return simplifyNodePlusConst(leftLeft, c)
                    }
                    node.operator == Operator.MINUS && left.operator == Operator.MINUS -> {
                        // binop(-, binop(-, X, const1), const2) -> binop(+, X, -const1-const2)
                        val leftLeft = resolveArg(left.left)
                        val c =  -leftRight.value - right.value
                        return simplifyNodePlusConst(leftLeft, c)
                    }
                }
            }
            return BinaryOperNode(node.getLocation(), node.operator, left, right)
        } else if (left is BinaryOperNode) {
            return BinaryOperNode(node.getLocation(), node.operator, simplifyBinaryOp(left), right)
        }

//    * binop(const, const) -> const
//    * binop(+, binop(+, X, const1), const2) -> binop(+, X, const1+const2)

        return BinaryOperNode(node.getLocation(), node.operator, left, right)
    }

    private fun simplifyNodePlusConst(node: Node, c: Int): Node {
        return when {
            c == 0 -> node
            c > 0 -> {
                val cn = NumberNode(node.getLocation(), c)
                BinaryOperNode(node.getLocation(), Operator.PLUS, node, cn)
            }
            else -> {
                val cn = NumberNode(node.getLocation(), -c)
                BinaryOperNode(node.getLocation(), Operator.MINUS, node, cn)
            }
        }
    }

    private fun decomposeAssignOperation(node: BinaryOperNode, dest: Node, out: ArrayDeque<BinaryOperNode>) {
        val loc = node.getLocation()
        when (node.left) {
            is BinaryOperNode -> {
                if (node.right is NumberNode ||
                    (node.right is RegisterNode && dest is RegisterNode) ||
                    (node.right is RegisterGroupNode && dest is RegisterGroupNode)
                    ) {
                    val op = BinaryOperNode(loc, node.operator.toSelfAssign(), dest, node.right)
                    out.addFirst(op)
                    decomposeAssignOperation(node.left, dest, out)
                } else {
                    errorUnsupportedOperation(node)
                }
            }
            else -> {
                val op = BinaryOperNode(loc, node.operator.toSelfAssign(), dest, node.right)
                out.addFirst(op)
                if (dest is RegisterNode && node.left is RegisterNode && dest.reg == node.left.reg) {
                    return
                } else if (dest is RegisterGroupNode && node.left is RegisterGroupNode && dest == node.left) {
                    return
                }
                val op2 = BinaryOperNode(loc, Operator.ASSIGN, dest, node.left)
                out.addFirst(op2)
            }
        }
    }

    internal fun decomposeAssignOperation(node: BinaryOperNode, dest: Node): List<BinaryOperNode> =
        ArrayDeque<BinaryOperNode>().also {
            decomposeAssignOperation(node, dest, it)
        }

    internal fun expandBinaryOp(node: BinaryOperNode, out: MutableList<Node>, dest: Node): Node? {
        // dest - RegisterNode | RegisterPairNode
        // dest = base
        return when (node.left) {
            is BinaryOperNode -> {
                val base = expandBinaryOp(node.left, out, dest)
                if (base != null) {
                    val ex = BinaryOperNode(node.getLocation(), node.operator, dest, node.right)
                    out.add(ex)
                }
                base
            }

            is PrgArrayNode, is MemArrayNode, is IoPortNode -> {
                val base = node.left
                val ex = BinaryOperNode(node.getLocation(), node.operator, base, node.right)
                out.add(ex)
                base
            }

            else -> {
                out.add(node)
                when {
                    node.left is VariableNode || node.right is VariableNode
                            || node.left is ExternVarNode || node.right is ExternVarNode
                            || node.left is ResolvedExternVar || node.right is ResolvedExternVar -> null
                    node.left is RegisterNode -> node.left
                    node.right is RegisterNode && node.operator == Operator.PLUS -> node.right
                    else -> null
                }
            }
        }

//    * (ASSIGN, r1, (MINUS, (MINUS, (PLUS, (SHL, r2, 3), r3), r4), 1))
//    * r1 = r2
//    * (MINUS, (MINUS, (PLUS, (SHL_ASSIGN, r1, 3), r3), r4), 1)
//    *
//    * r1 = r2
//    * (SHL_ASSIGN, r1, 3)
//    * (PLUS_ASSIGN, r1, r3)
//    * (MINUS_ASSIGN, r1, r4)
//    * (MINUS_ASSIGN, r1, 1)

//   r26 = prg[Z++] & r29
//
//
    }


    fun setEncoding(name: String) {
        if (!encodings.contains(name)) {
            try {
                encodings[name] = RatEncodingReader().read("$encodingsPath/$name.enc")
            } catch (e: ParserException) {
                throw CompilerException(e.message!!, e.location, e)
            }
        }
        encoding = name
    }

    protected fun resolveChar(ch: CharLiteralNode): Int {
        return if (encoding == null) {
            ch.char.code
        } else {
            encodings[encoding]?.getCode(ch.char) ?: errorCantResolveChar(ch)
        }
    }

    protected fun resolveChar(s: StringLiteralNode, pos: Int) =
        resolveChar(
            CharLiteralNode(
                SourceLocation(s.getLocation(), pos),
                s.str[pos]
            )
        )

    protected fun processConst(node: ConstValueNode) {
        if (constValues.containsKey(node.name)) {
            errorConstantAlreadyDefined(node.name, node)
        }
        constValues[node.name] = node.expr
    }

    protected fun processEncodingDirective(node: DirectiveNode) {
        val args = node.args ?: errorArgumentExpected(node)
        if (args.size != 1) {
            errorTooManyArgumentsInDirective(node)
        }
        val enc = args[0]
        if (enc !is StringLiteralNode) {
            errorStringExpected(node)
        }
        try {
            setEncoding(enc.str)
        } catch (_: kotlinx.io.IOException) {
            errorEncodingNotFound(enc)
        }
    }

    protected fun processOutputDirective(node: DirectiveNode) {
        val args = node.args ?: errorArgumentExpected(node)
        if (args.size != 1) {
            errorTooManyArgumentsInDirective(node)
        }
        val name = args[0]
        if (name !is StringLiteralNode) {
            errorStringExpected(node)
        }
        outputName = name.str
    }

    fun getOutputName() = outputName

    protected fun compileInlineOrNextCall(node: FunctionCallNode, astNodes: List<Node>) {
        val proc = findProc(node)
        if (proc.inline) {
            compileInlineCall(node, proc)
        } else {
            val currentProcIndex = astNodes.indexOf(currentProc!!.node)
            val calledProcIndex = astNodes.indexOf(proc)
            if (currentProcIndex < 0 || calledProcIndex < 0 || currentProcIndex + 1 != calledProcIndex) {
                errorNotInlineProcCall(node)
            }
            if (node.args.isNotEmpty()) {
                compileCallArgsAssignments(node, proc)
            }
        }
    }

    protected fun compileInlineCall(node: FunctionCallNode, proc: ProcNode) {
        for (prev in inlineCallStack) {
            if (prev.name == node.name) {
                errorRecursiveInlineCall(node)
            }
        }

        compileCallArgsAssignments(node, proc)
        inlineCallStack.add(proc)
        val labelSuffix = "_inl_${currentProc?.name ?: ""}_${node.getLocation().line}"
        inlineLabel += labelSuffix
        inlineLabelCounter++
        compileNode(proc.body)
        inlineLabel = inlineLabel.substring(0, inlineLabel.length - labelSuffix.length)
        inlineCallStack.removeAt(inlineCallStack.size - 1)
    }

    private fun compileCallArgsAssignments(
        node: FunctionCallNode,
        proc: ProcNode
    ) {
        for (a in node.args) {
            if (a !is CallArgumentNode) {
                errorWrongArgument(a)
            }
        }
        if (node.args.size == 1 && (node.args[0] as CallArgumentNode).name == null) {
            val a = node.args[0] as CallArgumentNode
            val procArg = resolveArg(proc.args[0].expr)
            compileAssignOp(procArg, a.expr, a.getLocation())
        } else {
            for (callArgNode in node.args) {
                val callArg = callArgNode as CallArgumentNode
                val argName = callArg.name ?: errorWrongArgument(callArg)
                val dest = proc.getArg(argName) ?: errorWrongArgument(callArg)
                compileAssignOp(dest, callArg.expr, callArg.getLocation())
            }
        }
    }

    internal fun compileArrowRightOp(binop: BinaryOperNode, allowNonInline: Boolean = false) {
        if (binop.left is FunctionCallNode) {
            val funcCall = binop.left
            val proc = findProc(funcCall)
            if (proc.inline) {
                compileInlineCall(funcCall, proc)
            } else if (!allowNonInline) {
                errorNonInlineProcWithoutCallKeyword(proc, funcCall)
            }
            if (proc.results.isNotEmpty()) {
                val loc = binop.getLocation()
                val dest = binop.right

                // Handle named destinations (CallArgumentNode or CompoundStmt of CallArgumentNode)
                val namedDests = collectNamedDestinations(dest)

                if (namedDests.isNotEmpty()) {
                    // Named destinations: map by name
                    for (callArg in namedDests) {
                        val destName = callArg.name ?: errorWrongArgument(callArg)
                        val procResult = proc.results.find { it.name == destName }
                            ?: errorUnknownResultName(destName, callArg.getLocation())
                        // Use compileAssignOp to copy: dest = result
                        compileAssignOp(callArg.expr, procResult.expr, loc)
                    }
                } else if (proc.results.size == 1) {
                    // Single result
                    val result = proc.results[0]
                    compileAssignOp(dest, result.expr, loc)
                } else {
                    // Multiple results with positional destination
                    val destResolved = resolveArg(dest)
                    if (destResolved is RegisterGroupNode) {
                        for ((i, result) in proc.results.withIndex()) {
                            if (i < destResolved.size()) {
                                compileAssignOp(destResolved.getReg(i), result.expr, loc)
                            }
                        }
                    }
                }
            } else {
                errorUnexpectedFunctionOutput(binop)
            }
        } else {
            errorUnsupportedOperation(binop)
        }
    }

    protected fun compileCallWithResult(arrowNode: BinaryOperNode, asmCallCompiler: (funcName: IdentifierNode) -> Unit) {
        val funcCall = arrowNode.left
        if (funcCall !is FunctionCallNode) {
            errorUnsupportedOperation(arrowNode)
        }

        val proc = findProc(funcCall)

        for (callArg in funcCall.args) {
            if (callArg !is CallArgumentNode) {
                errorWrongArgument(callArg)
            }
            if (callArg.name == null && proc.args.size == 1) {
                val procArg = proc.args[0]
                compileAssignOp(procArg.expr, callArg.expr, callArg.getLocation())
            } else {
                val argName = callArg.name ?: errorWrongArgument(callArg)
                val expr = proc.getArg(argName) ?: errorWrongArgument(callArg)
                compileAssignOp(expr, callArg.expr, callArg.getLocation())
            }
        }

        val argNode = IdentifierNode(funcCall.getLocation(), funcCall.name)
        asmCallCompiler(argNode)

        compileArrowRightOp(arrowNode, allowNonInline = true)
    }


    private fun collectNamedDestinations(dest: Node): List<CallArgumentNode> {
        return when (dest) {
            is CallArgumentNode -> listOf(dest)
            is CompoundStmt -> dest.nodes.filterIsInstance<CallArgumentNode>()
            else -> emptyList()
        }
    }

    protected fun processUse(node: UseNode) {
        val resolvedReg = if (node.reg is IdentifierNode) {
            val name = node.reg.name
            if (uses.containsKey(name)) {
                uses[name]?.reg ?: node.reg
            } else if (currentProc != null && currentProc!!.hasUse(name)) {
                currentProc!!.getUse(name)!!.reg
            } else {
                node.reg
            }
        } else {
            node.reg
        }

        val use = Use(node.name, resolvedReg, node.capture)

        val proc = currentProc
        if (node.isReuse) {
            // reuse is only allowed inside procedures
            if (proc == null) {
                errorReuseOnlyInProc(node)
            }
            // Procedure scope: remove only local aliases pointing to the same register
            val procToRemove = proc.getUses().entries.filter { (_, u) -> isSameRegister(u.reg, resolvedReg) }
                .map { it.key }.toSet()

            // Check if a global alias points to the same register (cannot remove global from proc scope)
            val globalHasSameReg = uses.any { (_, u) -> isSameRegister(u.reg, resolvedReg) }

            // Check if there is any alias pointing to this register (global or local)
            val hasAnyAliasForReg = procToRemove.isNotEmpty() || globalHasSameReg
            if (!hasAnyAliasForReg) {
                errorReuseNoAliasForRegister(node)
            }

            // If the only alias for this register is global, we cannot remove it
            if (globalHasSameReg && procToRemove.isEmpty()) {
                errorReuseNoAliasForRegister(node)
            }

            // Check if alias with this name still exists (points to a different register)
            // This check must consider both local and global aliases
            val hasAliasWithSameName = proc.hasUse(use.name) || uses.containsKey(use.name)
            if (hasAliasWithSameName) {
                errorProcUseAlreadyDefined(node)
            }

            // Check if the alias with this name is the one being removed (meaningless reuse)
            if (procToRemove.contains(use.name)) {
                errorProcUseAlreadyDefined(node)
            }

            procToRemove.forEach { proc.removeUse(it) }
            proc.addUse(use)
        } else {
            // Regular use: error if alias with this name already exists
            if (proc == null) {
                if (uses.containsKey(use.name)) {
                    errorGlobalUseAlreadyDefined(node)
                }
                uses[use.name] = use
            } else {
                if (proc.hasUse(use.name)) {
                    errorProcUseAlreadyDefined(node)
                }
                if (uses.containsKey(use.name)) {
                    warning("Name shadowed: ${use.name}", node)
                }
                proc.addUse(use)
            }
        }
    }

    internal open fun isRegWithOptionalIncOrDec(node: Node, regName: String? = null): Boolean {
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
            is RegisterNode -> node
            is RegisterPairNode -> node
            else -> return false
        }
        if (regName == null) {
            return expr is RegisterNode || expr is RegisterPairNode
        }
        val arg = resolveArg(expr)
        return (arg is RegisterNode && arg.reg.equals(regName, true)) ||
            (arg is RegisterPairNode && arg.pair.equals(regName, true))
    }

    open fun resolveIndexedArg(arg: IndexedNode): Node {
        val resolvedName = resolveArg(arg.name)
        if (resolvedName is RegisterGroupNode && arg.index is NumberNode) {
            if (arg.index.value < 0) {
                errorInvalidBitNumber(arg.index)
            }
            val bit = arg.index.value
            val regNum = resolvedName.size() - 1 - bit / 8
            return RegisterBitNode(resolvedName.getReg(regNum), bit % 8)
        }
        return when (arg.name.name) {
            "mem" -> MemArrayNode(arg.getLocation(), resolveArg(arg.index))
            else -> resolveIndexedArgElse(resolvedName, arg)
        }
    }

    protected open fun resolveIndexedArgElse(resolvedName: Node, arg: IndexedNode): Node = arg

    protected fun resolveVariableArrayArg(name: VariableNode, index: Node, arg: IndexedNode): Node {
        val v = name.variable
        return if (index is NumberNode && v.arraySize != null && v.structName == null) {
            val address = getVariableAddress(v) + index.value * v.dataType.ramSize
            VariableNode(
                arg.getLocation(),
                Var("${v.name}[${index.value}]", v.dataType, null, address, null),
                address
            )
        } else {
            arg
        }
    }

    open fun compileProc(proc: ProcNode) {
        handleOrgDirectiveBeforeBody(proc)
        if (!proc.inline) {
            val location = proc.getLocation()
            handleProcStartHooks(proc, location)
            val bodyStartCommands = totalCommands
            addLabel(proc.name, location)
            currentProc = Procedure(proc.name, proc.args, proc.results, proc)
            // Process local const declarations in the procedure body
            for (bodyNode in proc.body) {
                if (bodyNode is ConstValueNode) {
                    currentProc!!.addConst(bodyNode.name, bodyNode.expr)
                }
            }
            compileNode(proc.body)
            addLine()
            currentProc = null
            updateProgramOffset()
            handleProcEndHooks(proc, location, bodyStartCommands)
        }
        checkProcArgsAfterBody(proc.args)
    }

    protected open fun handleOrgDirectiveBeforeBody(proc: ProcNode) {
        val dirOffset = directiveOffset
        if (dirOffset != null) {
            if (proc.inline) {
                errorUnexpectedDirective(directiveOffsetNode!!)
            }
            org(dirOffset)
            directiveOffset = null
            directiveOffsetNode = null
        }
    }

    protected open fun handleProcStartHooks(proc: ProcNode, location: SourceLocation) {}

    protected open fun handleProcEndHooks(proc: ProcNode, location: SourceLocation, bodyStartCommands: Int) {}

    protected open fun checkProcArgsAfterBody(args: List<ProcArgumentNode>) {}

    // --- Function call argument handling (common to Viper/I8085) ---

    protected open fun optimizeAssignments(assignments: List<Pair<Node, Node>>): List<Pair<Node, Node>?> {
        if (assignments.size < 2) {
            return assignments
        }
        val res = mutableListOf<Pair<Node, Node>?>()
        val indexesMap = mutableMapOf<String, Int>()
        val valuesMap = mutableMapOf<String, Int>()
        for ((i, pair) in assignments.withIndex()) {
            res.add(pair)
            val reg = pair.first
            val value = resolveArg(pair.second)
            if (reg !is RegisterNode || value !is NumberNode) continue
            indexesMap[reg.reg.uppercase()] = i
            valuesMap[reg.reg.uppercase()] = value.value
        }
        applyPairOptimization(res, indexesMap, valuesMap)
        return res
    }

    protected open fun applyPairOptimization(
        res: MutableList<Pair<Node, Node>?>,
        indexesMap: Map<String, Int>,
        valuesMap: Map<String, Int>
    ) {}

    protected fun compileFunctionCallArgs(node: FunctionCallNode) {
        val proc = findProc(node)
        val assignments = mutableListOf<Pair<Node, Node>>()
        for (callArg in node.args) {
            if (callArg !is CallArgumentNode) {
                errorWrongArgument(callArg)
            }
            if (proc.args.size < node.args.size) {
                errorProcedureArgumentsCount(proc, node)
            }
            if (callArg.name == null && proc.args.size == 1) {
                val procArg = proc.args[0]
                assignments.add(Pair(procArg.expr, callArg.expr))
            } else {
                val argName = callArg.name ?: errorWrongArgument(callArg)
                val expr = proc.getArg(argName) ?: errorWrongArgument(callArg)
                assignments.add(Pair(expr, callArg.expr))
            }
        }
        for (a in optimizeAssignments(assignments)) {
            if (a != null) {
                compileAssignOp(a.first, a.second, a.second.getLocation())
            }
        }
    }

    protected open fun processOrgDirective(node: DirectiveNode) {
        val args = node.args ?: errorArgumentExpected(node)
        if (args.size != 1) {
            errorTooManyArgumentsInDirective(node)
        }
        val arg = calculateConst(args[0])
        directiveOffset = arg
        directiveOffsetNode = node
    }

}

