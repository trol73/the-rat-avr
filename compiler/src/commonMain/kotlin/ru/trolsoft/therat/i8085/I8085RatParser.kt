package ru.trolsoft.therat.i8085

import ru.trolsoft.compiler.general.DataType
import ru.trolsoft.compiler.general.StructUnion
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.lexer.TokenStream
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.therat.lang.*

class I8085RatParser(
    stream: TokenStream,
    scanner: Scanner
) : RatParser(stream, scanner) {

    override fun parse(): I8085AstNode {
        val nodes = mutableListOf<Node>()
        while (!stream.eof()) {
            when (val t = stream.nextToken()) {
                is KeywordToken -> when (t.name) {
                    "proc" -> nodes.add(parseProc(t))
                    "inline" -> nodes.add(parseInline(t))
                    "extern" -> nodes.add(parseExtern(t))
                    "var" -> parseVarDeclaration(nodes)
//                    "use" -> nodes.add(parseUseBlock(t))
                    "struct" -> parseStructOrUnionDeclaration(StructUnion.STRUCT)
                    "union" -> parseStructOrUnionDeclaration(StructUnion.UNION)
                    "typedef" -> parseTypedefStruct()
                    "const" -> nodes.add(parseConst(t))
                    "template" -> parseTemplate()
                    else -> errorUnexpectedToken(t)
                }
                is LineCommentToken -> {
                    // ignore
                }
                is BlockCommentToken -> {
                    // ignore
                }
                is NewLineToken -> {
                    // ignore
                }
                is DataTypeToken -> {
                    when (t.name) {
                        "byte", "word", "dword", "qword" -> nodes.add(parseDataBlock(t))
                        else -> errorUnexpectedToken(t)
                    }
                }
                is DirectiveToken -> {
                    parseDirective(nodes, t)
                }
                is LabelToken -> {
                    nodes.add(LabelNode(t.location, t.name, true))
                }
                is IdentifierToken -> {
                    val struct = structures[t.name]
                    if (struct != null) {
                        nodes.add(parseStructuredDataBlock(struct, t.location))
                    } else if (!tryProcessTemplate(t)) {
                        errorUnexpectedToken(t)
                    }
                }
                else -> {
                    errorUnexpectedToken(t)
                }
            }
        }
        return I8085AstNode(structures, nodes)
    }

    override fun resolveArgExpression(token: Token): Node = when (token) {
        is RegisterToken -> parseRegisterOrGroup(token)
        is IdentifierToken -> parseIdentifierOrGroup(token)
        else -> errorRegisterExpected(token)
    }

    override fun createExternProcNode(location: SourceLocation, proc: ProcNode): Node {
        nextKeyword("absolute")
        val offset = nextNumber()
        return ExternProcNode(location, proc, offset.value)
    }

    private fun parseInline(t: KeywordToken): ProcNode {
        if (eof()) {
            errorUnexpectedEof(stream)
        }
        val procToken = nextKeyword("proc")
        return parseProc(procToken, true)
    }

    override fun parseDataType(t: DataTypeToken): DataType =
        when (t.name) {
            "byte" -> DataType.BYTE
            "word" -> DataType.WORD
            "dword" -> DataType.DWORD
            "qword" -> DataType.QWORD
            "ptr" -> DataType.PTR
            else -> throw Exception("Internal error, wrong data type: " + t.name)
        }
}
