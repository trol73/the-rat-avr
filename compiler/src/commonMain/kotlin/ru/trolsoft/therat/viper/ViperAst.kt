package ru.trolsoft.therat.viper

import ru.trolsoft.compiler.general.StructuredData
import ru.trolsoft.compiler.parser.AstNode
import ru.trolsoft.compiler.parser.Node

class ViperAstNode(
    val structures: Map<String, StructuredData>,
    nodes: List<Node>
) : AstNode(nodes)
