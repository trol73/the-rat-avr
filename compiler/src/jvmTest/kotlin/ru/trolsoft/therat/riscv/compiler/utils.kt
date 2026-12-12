package ru.trolsoft.therat.riscv.compiler

import kotlinx.io.Buffer
import kotlinx.io.readString
import ru.trolsoft.compiler.generator.Endian
import ru.trolsoft.compiler.generator.ListingRec
import ru.trolsoft.compiler.lexer.FileLoader
import ru.trolsoft.compiler.lexer.TokenStream
import ru.trolsoft.compiler.utils.ConsoleReporter
import ru.trolsoft.therat.riscv.RiscvRatCompiler
import ru.trolsoft.therat.riscv.RiscvScanner

private class TestFileLoaderStub(private val text: String) : FileLoader {
    override fun loadSource(path: String): TokenStream {
        val scanner = RiscvScanner()
        val buf = Buffer().apply { write(text.toByteArray()) }
        return TokenStream(scanner.scan(path, buf).toMutableList(), path)
    }
}

fun compileCode(code: String, listing: MutableList<ListingRec>? = null): List<String> {
    val loader = TestFileLoaderStub(code)
    val console = ConsoleReporter({ }, { })
    val out = Buffer()
    RiscvRatCompiler("", console, loader).apply {
        addAsmGenerator()
        addBinaryGenerator(Endian.LITTLE, 0, 0)
        if (listing != null) {
            addAsmListingGenerator {
                listing.add(it)
            }
        }
        compile("file.riscv")
        saveAsm(out)
        makeListing()
    }

    val lines = out.readString().split("\n")
    val res = mutableListOf<String>()
    for (s in lines) {
        if (s.isEmpty()) {
            continue
        }
        var cleaned = s.replace('\t', ' ').trim()
        while (cleaned.contains("  ")) {
            cleaned = cleaned.replace("  ", " ")
        }
        res.add(cleaned)
    }

    out.close()
    return res
}

fun compileProc(procBody: String) = compileCode("proc main() {\n$procBody\n}")