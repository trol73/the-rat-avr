package ru.trolsoft.compiler.generator

import kotlinx.io.RawSink
import kotlinx.io.buffered
import kotlinx.io.writeString
import ru.trolsoft.compiler.utils.hexByte

fun BinaryOutput.saveToCArrayFile(
    stream: RawSink,
    fillUnused: Int,
    name: String,
    startOffset: Int = 0,
    columns: Int = 16
) {
    val lineBuilder = HexLineBuffer(columns)
    val buf = stream.buffered()
    var offset = 0
    buf.writeString("const uint8_t $name[] = {")
    if (this.isEmpty()) {
        buf.writeString("};")
        buf.flush()
        buf.close()
        return
    }
    buf.writeString("\n")
    for (page in this.pages) {
        while (offset < page.startAddress) {
            if (offset >= startOffset) {
                lineBuilder.add(fillUnused.toByte())
                offset++
                if (lineBuilder.isReady()) {
                    buf.writeString(lineBuilder.build())
                }
            }
        }
        for (v in page) {
            lineBuilder.add(v)
            offset++
            if (lineBuilder.isReady()) {
                buf.writeString(lineBuilder.build())
            }
        }
    }
    if (!lineBuilder.isEmpty()) {
        buf.writeString(lineBuilder.build(finish = true))
    }
    if (!lineBuilder.endsWithNl()) {
        buf.writeString("\n")
    }
    buf.writeString("};")
    buf.flush()
    buf.close()
}

private class HexLineBuffer(val columns: Int) {
    private val sb = StringBuilder().append('\t')
    private var len = 0
    private var lastNl = false

    fun add(b: Byte) {
        val v = b.toInt() and 0xff
        if (len > 0) {
            sb.append(", ")
        }
        sb.append("0x")
        sb.append(hexByte(v))
        len++
    }

    fun isReady() = len >= columns
    fun isEmpty() = len == 0
    fun endsWithNl() = lastNl

    fun build(finish: Boolean = false): String {
        if (!finish) {
            sb.append(",\n")
        }
        val result = sb.toString()
        sb.clear()
        sb.append('\t')
        len = 0
        lastNl = result.endsWith('\n')
        return result
    }
}