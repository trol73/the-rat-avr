package ru.trolsoft.therat.viper

import ru.trolsoft.compiler.general.DataType
import ru.trolsoft.compiler.general.StructUnion
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.lexer.TokenStream
import ru.trolsoft.compiler.parser.*
import ru.trolsoft.therat.lang.*

class ViperRatParser(
    stream: TokenStream,
    scanner: Scanner
) : RatParser(stream, scanner) {

    override fun parse(): ViperAstNode {
        val nodes = mutableListOf<Node>()
        while (!stream.eof()) {
            when (val t = stream.nextToken()) {
                is KeywordToken -> when (t.name) {
                    "proc" -> nodes.add(parseProc(t))
                    "inline" -> nodes.add(parseInline())
                    "extern" -> nodes.add(parseExtern(t))
                    "var" -> parseVarDeclaration(nodes)
                    "use" -> nodes.add(parseUseBlock(t))
                    "reuse" -> nodes.add(parseReuseBlock(t))
                    "struct" -> parseStructOrUnionDeclaration(StructUnion.STRUCT)
                    "union" -> parseStructOrUnionDeclaration(StructUnion.UNION)
                    "typedef" -> parseTypedefStruct()
                    "const" -> nodes.add(parseConst(t))
                    "template" -> parseTemplate()
                    "pin" -> nodes.add(parsePin(t))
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
        return ViperAstNode(structures, nodes)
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

    private fun parseInline(): ProcNode {
        if (eof()) {
            errorUnexpectedEof(stream)
        }
        val procToken = nextKeyword("proc")
        return parseProc(procToken, true)
    }

    private fun parsePin(pinToken: KeywordToken): PinValueNode {
        val loc = pinToken.location
        val name = nextIdentifier()
        checkOperator("=")
        val num = nextNumber()
        if (!eof()) {
            val nt = nextToken()
            if (nt !is NewLineToken && nt !is LineCommentToken && nt !is BlockCommentToken) {
                unreadLast()
            }
        }
        return PinValueNode(loc, name.name, num.value)
    }

    override fun parseDataType(t: DataTypeToken): DataType =
        when (t.name) {
            "byte" -> DataType.BYTE
            "word" -> DataType.WORD
            "dword" -> DataType.DWORD
            "qword" -> DataType.QWORD
            "ptr" -> DataType.PTR
            "uint8_t" -> DataType.BYTE
            "uint16_t" -> DataType.WORD
            "uint32_t" -> DataType.DWORD
            "uint64_t" -> DataType.QWORD
            "int8_t" -> DataType.BYTE
            "int16_t" -> DataType.WORD
            "int32_t" -> DataType.DWORD
            "int64_t" -> DataType.QWORD
            "char" -> DataType.BYTE
            else -> throw Exception("Internal error, wrong data type: " + t.name)
        }
}
