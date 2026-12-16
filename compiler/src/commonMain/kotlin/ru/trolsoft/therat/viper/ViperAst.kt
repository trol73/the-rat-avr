package ru.trolsoft.therat.viper

import ru.trolsoft.compiler.general.StructuredData
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.parser.AstNode
import ru.trolsoft.compiler.parser.Node

data class PinValueNode(
    private val loc: SourceLocation,
    val name: String,
    val number: Int
) : Node {
    override fun getLocation(): SourceLocation = loc
    override fun toString(): String = "pin $name = $number"
}

class ViperAstNode(
    val structures: Map<String, StructuredData>,
    nodes: List<Node>
) : AstNode(nodes)
