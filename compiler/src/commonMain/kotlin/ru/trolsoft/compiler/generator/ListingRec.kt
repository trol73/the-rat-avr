package ru.trolsoft.compiler.generator

import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.utils.hexByte
import ru.trolsoft.compiler.utils.hexDword

class ListingRec(
    val location: SourceLocation,
    val offset: Int,
    var asmCode: String,
    val dump: ByteArray? = null
) {
    override fun toString() =
        "${location.fileName}:${location.line}\t${hexDword(offset)}: ${if (dump == null || dump.isEmpty()) "" else hexDumpStr(9)}$asmCode"

    fun hexDumpStr(width: Int): String {
        if (dump == null) {
            return SPACES[width]
        }
        return StringBuilder().apply {
            for (b in dump) {
                append(hexByte(b.toInt()))
                append(' ')
            }
            append(SPACES[width-dump.size*3])
        }.toString()
    }

    companion object {
        val SPACES = arrayOf("", " ", "  ", "   ", "    ", "     ", "      ", "       ", "        ", "         ", "          ", "           ", "            ")
    }
}