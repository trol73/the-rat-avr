package ru.trolsoft.compiler.compiler

import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.parser.AssemblerInstrNode
import ru.trolsoft.compiler.parser.BinaryOperNode
import ru.trolsoft.compiler.parser.CharLiteralNode
import ru.trolsoft.compiler.parser.DataBlockNode
import ru.trolsoft.compiler.parser.DirectiveNode
import ru.trolsoft.compiler.parser.FunctionCallNode
import ru.trolsoft.compiler.parser.IdentifierNode
import ru.trolsoft.compiler.parser.IoPortNode
import ru.trolsoft.compiler.parser.LabelNode
import ru.trolsoft.compiler.parser.Node
import ru.trolsoft.compiler.parser.NumberNode
import ru.trolsoft.compiler.parser.ProcNode
import ru.trolsoft.compiler.parser.ProgramMemNode
import ru.trolsoft.compiler.parser.RegisterBitNode
import ru.trolsoft.compiler.parser.RegisterGroupNode
import ru.trolsoft.compiler.parser.RegisterNode
import ru.trolsoft.compiler.parser.StringLiteralNode
import ru.trolsoft.compiler.parser.UseNode
import ru.trolsoft.compiler.parser.VariableNode
import ru.trolsoft.compiler.utils.hexWord
import ru.trolsoft.therat.lang.IdentifierToken

fun internalError(): Nothing {
    throw RuntimeException("Internal error")
}

fun errorWrongExpression(node: Node): Nothing {
    throw CompilerException("Wrong expression", node.getLocation())
}

fun errorWrongExpression(loc: SourceLocation): Nothing {
    throw CompilerException("Wrong expression", loc)
}

fun errorUndefinedIdentifier(node: IdentifierNode): Nothing {
    throw CompilerException("Unknown identifier: ${node.name}", node.getLocation())
}

fun errorDirectPortWrite(port: IoPortNode, value: NumberNode): Nothing {
    throw CompilerException(
        "Can't write to port directly. You can do this using a temporary register, like so:\n\t ${port.name} = r24 = $value.",
        port.getLocation()
    )
}

fun errorDirectMemeWrite(mem: VariableNode, value: Node): Nothing {
    throw CompilerException(
        "Can't write to memory directly. You can do this using a temporary register, like so:\n\t ${mem.variable.name} = r24 = $value.",
        mem.getLocation()
    )
}

fun errorDirectRegBitsWrite(dest: RegisterBitNode, src: RegisterBitNode): Nothing {
    throw CompilerException(
        "Can't assign register bits directly. But you can do this using the T flag:\n\t ${dest.reg.reg}[${dest.bit}] <- ${src.reg.reg}[${src.bit}]",
        dest.getLocation()
    )
}

fun errorStructuredFieldNotFound(field: IdentifierToken, struct: String): Nothing {
    throw CompilerException("Unknown field '${field.name}' for structure $struct", field.location)
}

fun errorArrayOfPrimitivesExpected(loc: SourceLocation): Nothing {
    throw CompilerException("Array of primitives expected", loc)
}

fun errorArrayOfPrimitivesExpected(node: Node): Nothing {
    errorArrayOfPrimitivesExpected(node.getLocation())
}

fun errorStringExpected(node: Node): Nothing {
    throw CompilerException("String expected", node.getLocation())
}
fun errorWrongArraySize(expectedSize: Int, node: DataBlockNode): Nothing {
    throw CompilerException(
        "Wrong array size. Expected $expectedSize but found ${node.items.size} items",
        node.getLocation()
    )
}

fun errorWrongArraySize(loc: SourceLocation): Nothing {
    throw CompilerException("Wrong array size.", loc)
}

internal fun errorAddRegisterToGroup(group: RegisterGroupNode, reg: RegisterNode): Nothing {
    val zeroReg = if (reg.reg == "r1") "r0" else "r1"
    var add = ""
    repeat(group.size() - 1) {
        add += "$zeroReg."
    }
    throw CompilerException(
        "You can't just add a register to a group. The easiest way to do this is to use a register that contains 0 (for example, it could be $zeroReg), like so:\n\t $group += $add${reg.reg}",
        reg.getLocation()
    )
}

internal fun errorProcedureAlreadyDefined(name: String, node: Node): Nothing {
    throw CompilerException("Procedure already defined: $name", node.getLocation())
}

internal fun errorConstantAlreadyDefined(name: String, node: Node): Nothing {
    throw CompilerException("Constant '$name' already defined", node.getLocation())
}

internal fun errorLabelAlreadyDefined(node: LabelNode): Nothing {
    throw CompilerException("Label already defined: ${node.name}", node.getLocation())
}

internal fun errorUnexpectedDirective(node: DirectiveNode): Nothing {
    throw CompilerException("Unexpected directive", node.getLocation())
}

internal fun errorTooManyArgumentsInAsmInstruction(node: AssemblerInstrNode): Nothing {
    throw CompilerException("Too many arguments", node.getLocation())
}

internal fun errorUnexpectedArgument(node: Node): Nothing {
    throw CompilerException("Unexpected argument: $node", node.getLocation())
}

internal fun errorWrongAssemblerInstruction(node: AssemblerInstrNode): Nothing {
    throw CompilerException("Hm.. Wrong assembler instruction: ${node.instr}", node.getLocation())
}

internal fun errorUnexpectedExpression(node: Node): Nothing {
    throw CompilerException("Unexpected expression", node.getLocation())
}

internal fun errorRegisterExpected(node: RegisterNode): Nothing {
    throw CompilerException("Register expected: ${node.reg}", node.getLocation())
}

internal fun errorVariableAlreadyExists(name: String, node: Node): Nothing {
    throw CompilerException("Variable '$name' already exists", node.getLocation())
}

internal fun errorProcedureNotFound(node: FunctionCallNode): Nothing {
    throw CompilerException("Procedure not found: ${node.name}", node.getLocation())
}

internal fun errorWrongArgument(node: Node): Nothing {
    throw CompilerException("Wrong argument: $node", node.getLocation())
}

internal fun errorProcedureArgumentsCount(proc: ProcNode, callNode: FunctionCallNode): Nothing {
    throw CompilerException("Procedure ${proc.name} has ${proc.args.size} arguments, but ${callNode.args.size} are passed", callNode.getLocation())
}

internal fun errorNonInlineProcWithoutCallKeyword(proc: ProcNode, callNode: FunctionCallNode): Nothing {
    throw CompilerException("Procedure '${proc.name}' is not inline and must be called with assembler command", callNode.getLocation())
}

internal fun errorInvalidBitNumber(bit: Int, node: Node): Nothing {
    throw CompilerException("Invalid bit number (0..7 expected): $bit", node.getLocation())
}

internal fun errorInvalidBitNumber(bit: NumberNode): Nothing {
    throw CompilerException("Invalid bit number: ${bit.value}", bit.getLocation())
}

internal fun errorWrongDataType(node: DataBlockNode): Nothing {
    throw CompilerException(
        "Wrong data type: ${node.type.toString().lowercase()}",
        node.getLocation()
    )
}

internal fun errorInvalidDirective(node: DirectiveNode): Nothing {
    throw CompilerException("Invalid directive: ${node.name}", node.getLocation())
}

internal fun errorArgumentExpected(node: DirectiveNode): Nothing {
    throw CompilerException("Argument expected", node.getLocation())
}

internal fun errorTooManyArgumentsInDirective(node: DirectiveNode): Nothing {
    throw CompilerException("Extra arguments in directive", node.getLocation())
}

internal fun errorParentCycleNotFound(node: Node): Nothing {
    throw CompilerException("Parent cycle not found", node.getLocation())
}

internal fun errorCantResolveChar(ch: CharLiteralNode): Nothing {
    throw CompilerException("Can't resolve character '${ch.char}' (0x${hexWord(ch.char.code)})", ch.getLocation())
}

internal fun errorEncodingNotFound(name: StringLiteralNode): Nothing {
    throw CompilerException("Encoding not found: ${name.str}", name.getLocation())
}

internal fun errorLimitedValueExpected(type: String, loc: SourceLocation): Nothing {
    throw CompilerException("$type value expected", loc)
}

internal fun errorUnsupportedOperation(location: SourceLocation): Nothing {
    throw CompilerException("Unsupported operation", location)
}

internal fun errorUnsupportedOperation(node: Node): Nothing {
    errorUnsupportedOperation(node.getLocation())
}

internal fun errorUnknownLabel(name: String, loc: SourceLocation): Nothing {
    throw CompilerException("Unknown label: $name", loc)
}

fun errorProcedureSizeNotFound(name: String, node: Node): Nothing {
    throw CompilerException("Procedure size is not available: $name", node.getLocation())
}

internal fun errorVariableNotFound(node: Node): Nothing {
    throw CompilerException("Variable not found: $node", node.getLocation())
}

internal fun errorValueTooBig(node: Node): Nothing {
    throw CompilerException("Value too big: $node", node.getLocation())
}

internal fun errorLabelNotFound(node: ProgramMemNode): Nothing {
    throw CompilerException("Label not found: ${node.label}", node.getLocation())
}

internal fun errorPairExpected(node: Node): Nothing {
    throw CompilerException("Register pair expected", node.getLocation())
}

internal fun errorRecursiveInlineCall(node: FunctionCallNode): Nothing {
    throw CompilerException("Recursive inline call", node.getLocation())
}

internal fun errorNotInlineProcCall(node: FunctionCallNode): Nothing {
    throw CompilerException("Not inline function call", node.getLocation())
}

internal fun errorUnknownResultName(name: String, location: SourceLocation): Nothing {
    throw CompilerException("Unknown result name: $name", location)
}

internal fun errorUnexpectedFunctionOutput(binop: BinaryOperNode): Nothing {
    throw CompilerException("Unexpected function output", binop.getLocation())
}

fun errorAddressOutOfRange(v: VariableNode): Nothing {
    throw CompilerException("Address ${v.variable.offset} out of range", v.getLocation())
}

internal fun errorReuseOnlyInProc(node: UseNode): Nothing {
    throw CompilerException("reuse is only allowed inside procedures", node.getLocation())
}

internal fun errorGlobalUseAlreadyDefined(node: UseNode): Nothing {
    throw CompilerException("Global alias ${node.name} already defined", node.getLocation())
}

internal fun errorProcUseAlreadyDefined(node: UseNode): Nothing {
    throw CompilerException("Local alias ${node.name} already defined", node.getLocation())
}

internal fun errorReuseNoAliasForRegister(node: UseNode): Nothing {
    val regName = when (val reg = node.reg) {
        is RegisterNode -> reg.reg
        is RegisterGroupNode -> node.reg[0]
        else -> reg.toString()
    }
    throw CompilerException("No alias found for register $regName", node.getLocation())
}