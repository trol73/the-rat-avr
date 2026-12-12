package ru.trolsoft.therat.riscv

import ru.trolsoft.compiler.general.StructuredData
import ru.trolsoft.compiler.parser.AstNode
import ru.trolsoft.compiler.parser.Node

class RiscvAstNode(
    val structures: Map<String, StructuredData>,
    nodes: List<Node>
) : AstNode(nodes)