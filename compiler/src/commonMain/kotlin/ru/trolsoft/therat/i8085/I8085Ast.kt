package ru.trolsoft.therat.i8085

import ru.trolsoft.compiler.general.StructuredData
import ru.trolsoft.compiler.parser.AstNode
import ru.trolsoft.compiler.parser.Node

class I8085AstNode(
    val structures: Map<String, StructuredData>,
    nodes: List<Node>
) : AstNode(nodes)
