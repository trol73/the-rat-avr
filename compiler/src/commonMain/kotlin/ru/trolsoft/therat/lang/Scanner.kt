package ru.trolsoft.therat.lang

import kotlinx.io.RawSource
import ru.trolsoft.compiler.lexer.LexerException
import ru.trolsoft.compiler.lexer.LexerInput
import ru.trolsoft.compiler.lexer.SourceLocation
import ru.trolsoft.compiler.utils.*
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

private const val operators = "+-=!<>|&*/^%~"

private val preprocessorDirectives = setOf(
    "define", "undef", "include", "ifdef", "ifndef", "if", "else", "elif", "endif", "warning", "error", "message"
)

open class Scanner {
    private var firstTokenInLine: Boolean = true
    private var assemblerLine: Boolean = false

    fun scan(fileName: String): List<Token> {
        val path = Path(fileName)
        return scan(path.toString(), SystemFileSystem.source(path))
    }

    fun scan(fileName: String, stream: RawSource): List<Token> {
        val result = mutableListOf<Token>()
        val input = LexerInput(stream, fileName)
        firstTokenInLine = true
        assemblerLine = false
        var token: Token?
        while (true) {
            token = nextToken(input)
            if (token == null) {
                break
            }
            result.add(token)
            firstTokenInLine = token is NewLineToken
        }
        return result
    }

    private fun nextToken(input: LexerInput): Token? {
        val loc = input.getLocation()
        val ch = input.read()
        when {
            ch == LexerInput.EOF -> return null
            isLineEnd(ch) -> return processNewLine(input, loc)
            isDigit(ch) -> return processDigit(input, ch)
            ch == ';' -> return processLineComment(input)
            isOperator(ch) -> return processOperator(input, ch)
            ch == '\'' -> return  processSingleQuote(input)
            ch == '"' -> return  processDoubleQuote(input)
            isBracket(ch) -> return processBracket(input, ch)
            ch == ',' -> return processCommaToken(input)
            ch == '.' -> return processDotToken(input)
            ch == ':' -> return processColonToken(input)
            ch == '#' -> return processPreprocessorDirective(input, loc)
            ch == '@' -> return processGlobalLabel(input)
            ch == '\\' -> return processBackslash(input)
            isLetter(ch) -> return processIdentifier(input, loc)
            isWhitespace(ch) -> {
                skipWhitespace(input)
                return nextToken(input)
            }
            ch == '$' && firstTokenInLine -> return processDirective(input)
            ch == '$' -> return processTemplateVar(input, loc)
        }
        throw LexerException("Unexpected token", input.getLocation())
    }


    private fun skipWhitespace(input: LexerInput) {
        while (true) {
            val ch = input.read()
            if (!isWhitespace(ch)) {
                input.backup()
                input.extractText()
                return
            }
        }
    }

    private fun processNewLine(input: LexerInput, loc: SourceLocation): Token {
        input.readWhile { isLineEnd(it) || isWhitespace(it)}
        input.extractText()
        assemblerLine = false
        return NewLineToken(loc)
    }

    private fun processDigit(input: LexerInput, ch: Char): Token {
        if (ch == '0') {
            val second = input.read()
            val base: Int = when {
                second == 'x' || second == 'X' -> { 16 }
                second == 'b' || second == 'B' -> { 2 }
                isDigit(second) -> { 8 }
                isLetter(second) && second != '_' -> {
                    val loc = input.getLocation()
                    throw LexerException("wrong number", loc)
                }
                else -> {
                    input.backup()
                    val loc = input.getLocation()
                    val value = input.extractText().toInt()
                    return NumberToken(value, loc)
                }
            }
            input.readWhile { isNumberChar(it, base) || it == '_' }
            val loc = input.getLocation()
            val text = input.extractText().replace("_", "")
            when (base) {
                2 -> return NumberToken(text.substring(2).toLong(2).toInt(), loc, 2)
                8 -> return NumberToken(text.substring(1).toLong(8).toInt(), loc, 8)
                16 -> return NumberToken(text.substring(2).toLong(16).toInt(), loc, 16)
            }
        }
        input.readWhile { isDigit(it) }
        val loc = input.getLocation()
        val text = input.extractText().replace("_", "")
        return NumberToken(text.toInt(), loc)
    }

    private fun processLineComment(input: LexerInput): LineCommentToken {
        val loc = input.getLocation()
        input.extractText()
        input.readWhile { !isLineEnd(it) }
        return LineCommentToken(input.extractText(), loc)
    }

    private fun processOperator(input: LexerInput, ch: Char): Token {
        val loc = input.getLocation()
        if (ch == '/') {
            return processSlashOperator(input)
        }
        val ch2 = input.read()
        return when {
            ch == ch2 -> {
                when (ch) {
                    '>', '<' -> {
                        val ch3 = input.read()
                        if (ch3 != '=') {
                            input.backup()
                        }
                        OperatorToken(input.extractText(), loc)
                    }
                    '|', '&', '+', '-', '=' -> {
                        OperatorToken(input.extractText(), loc)
                    }
                    else -> {
                        input.backup()
                        OperatorToken(input.extractText(), loc)
                    }
                }
            }
            ch2 == '=' -> {
                OperatorToken(input.extractText(), loc)
            }
            ch == '-' && ch2 == '>' -> {
                OperatorToken(input.extractText(), loc)
            }
            ch == '<' && ch2 == '-' -> {
                OperatorToken(input.extractText(), loc)
            }
            else -> {
                input.backup()
                OperatorToken(input.extractText(), loc)
            }
        }
    }

    private fun processSlashOperator(input: LexerInput): Token {
        val loc = input.getLocation()
        val ch1 = input.read()
        when (ch1) {
            '*' -> {
                while (true) {
                    input.readWhile { it != '*' }
                    val ch2 = input.read()
                    if (ch2 == LexerInput.EOF) {
                        throw LexerException("Unclosed comment block", loc)
                    } else if (ch2 == '*' && input.read() == '/') {
                        val text = input.extractText()
                        return BlockCommentToken(text.substring(2, text.length-2), loc)
                    }
                }
            }
            '/' -> return processLineComment(input)
            '=' -> return OperatorToken("/=", loc)
            else -> {
                input.backup()
                return OperatorToken(input.extractText(), loc)
            }
        }
    }


    private fun processSingleQuote(input: LexerInput): CharLiteralToken {

        fun checkIncorrectLiteral(ch: Char) {
            if (ch == '\n' || ch == '\r') {
                input.backup()
                input.extractText()
                errorIncorrectCharLiteral(input)
            } else if (ch == '\t') {
                errorIncorrectCharLiteral(input)
            }
        }


        val ch = input.read()
        if (ch == '\'') {
            throw LexerException("Empty character literal", input.getLocation())
        }
        checkIncorrectLiteral(ch)
        val ch2 = input.read()
        checkIncorrectLiteral(ch2)
        if (ch != '\\') {
            if (ch2 != '\'') {
                errorIncorrectCharLiteral(input)
            }
            val loc = input.getLocation()
            input.extractText()
            return CharLiteralToken(ch, loc)
        } else {
            if (input.read() != '\'') {
                errorIncorrectCharLiteral(input)
            }
            val loc = input.getLocation()
            input.extractText()
            when (ch2) {
                'n' -> return CharLiteralToken('\n', loc)
                'r' -> return CharLiteralToken('\r', loc)
                't' -> return CharLiteralToken('\t', loc)
                '\\' -> return CharLiteralToken('\\', loc)
                '\'' -> return CharLiteralToken('\'', loc)
            }
            errorIllegalEscape(input)
        }
    }

    private fun processDoubleQuote(input: LexerInput): StringLiteralToken {
        val result = StringBuilder()
        while (true) {
            when (val ch = input.read()) {
                '\\' -> {
                    val ch2 = input.read()
                    when (ch2) {
                        '\\' -> result.append('\\')
                        'n' -> result.append('\n')
                        'r' -> result.append('\r')
                        't' -> result.append('\t')
                        '"' -> result.append('"')
                        'x' -> {
                            val ch3 = input.read()
                            if (!isHexDigit(ch3)) {
                                input.backup()
                                input.extractText()
                                errorIllegalEscape(input)
                            }
                            val ch4 = input.read()
                            if (!isHexDigit(ch4)) {
                                input.backup()
                                input.extractText()
                                errorIllegalEscape(input)
                            }
                            result.append((ch3.toString() + ch4).toInt(16).toChar())
                        }

                        else -> {
                            input.backup()
                            input.extractText()
                            errorIllegalEscape(input)
                        }
                    }
                }
                '"' -> {
                    val loc = input.getLocation()
                    input.extractText()
                    return StringLiteralToken(result.toString(), loc)
                }
                '\r', '\n', LexerInput.EOF -> {
                    input.backup()
                    input.extractText()
                    throw LexerException("Incorrect string literal", input.getLocation())
                }
                else -> {
                    result.append(ch)
                }
            }
        }
    }


    private fun processBracket(input: LexerInput, ch: Char): BracketToken {
        val loc = input.getLocation()
        input.extractText()
        return BracketToken(ch, loc)
    }

    private fun processCommaToken(input: LexerInput): CommaToken {
        val loc = input.getLocation()
        input.extractText()
        return CommaToken(loc)
    }

    private fun processDotToken(input: LexerInput): DotToken {
        val loc = input.getLocation()
        input.extractText()
        return DotToken(loc)
    }

    private fun processColonToken(input: LexerInput): ColonToken {
        val loc = input.getLocation()
        input.extractText()
        return ColonToken(loc)
    }

    private fun processBackslash(input: LexerInput): BackslashToken {
        val loc = input.getLocation()
        input.extractText()
        return BackslashToken(loc)
    }


    private fun processPreprocessorDirective(input: LexerInput, loc: SourceLocation): PreprocessorToken {
        input.readWhile { isLetter(it) }
        val name = input.extractText().substring(1)
        if (!isPreprocessorDirective(name)) {
            throw LexerException("Invalid preprocessor directive: $name", loc)
        }
        return PreprocessorToken(name, loc)
    }

    private fun processIdentifier(input: LexerInput, loc: SourceLocation): Token {
        input.readWhile { isLetter(it) || isDigit(it) }
        val str = input.extractText()
        if (firstTokenInLine) {
            val ch = input.read()
            if (ch == ':') {
                input.extractText()
                return LabelToken(str, loc)
            } else if (ch != LexerInput.EOF) {
                input.backup()
            }
        }
        return processIdentifier(str, loc)
    }

    private fun processIdentifier(str: String, loc: SourceLocation): Token = when {
        isKeyword(str) -> {
            if (checkKeyword(str, firstTokenInLine, assemblerLine)) {
                KeywordToken(str, loc)
            } else {
                IdentifierToken(str, loc)
            }
        }

        isDataType(str) -> DataTypeToken(str, loc)
        isRegister(str) -> RegisterToken(str, loc)
        isAssemblerInstruction(str) -> {
            assemblerLine = true
            AssemblerToken(str, loc)
        }

        else -> IdentifierToken(str, loc)
    }

    private fun processGlobalLabel(input: LexerInput): GlobalLabelToken {
        val loc = input.getLocation()
        if (!isLetter(input.read())) {
            errorUnexpectedChar(loc)
        }
        input.readWhile { isLetter(it) || isDigit(it) }
        val name = input.extractText().substring(1)
        val ch = input.read()
        if (ch != ':') {
            errorUnexpectedChar(loc)
        }
        return GlobalLabelToken(name, loc)
    }

    private fun processDirective(input: LexerInput): DirectiveToken {
        val loc = input.getLocation()
        if (!isLetter(input.read())) {
            throw LexerException("Unexpected char", loc)
        }
        input.readWhile { isLetter(it) || isDigit(it) }

        val name = input.extractText().substring(1)
        return DirectiveToken(name, loc)
    }

    private fun processTemplateVar(input: LexerInput, loc: SourceLocation): TemplateVarToken {
        // $ is already in currentToken, so we need to remove it first
        input.extractText()  // clear "$" from currentToken
        val ch = input.read()
        if (ch != '{') {
            throw LexerException("Expected '{' after '$'", input.getLocation())
        }
        input.readWhile { isLetter(it) || isDigit(it) || it == '_' }
        val text = input.getText()  // e.g., "{num"
        val name = text.substring(1)  // extract "num"
        input.extractText()  // clear buffer
        val closing = input.read()
        if (closing != '}') {
            throw LexerException("Expected '}' after template variable name", input.getLocation())
        }
        return TemplateVarToken(name, loc)
    }

    open fun isPreprocessorDirective(s: String): Boolean = preprocessorDirectives.contains(s)

    open fun isKeyword(s: String): Boolean = false
    open fun checkKeyword(name: String, firstLineToken: Boolean, assemblerLine: Boolean): Boolean = !assemblerLine
    open fun isDataType(s: String): Boolean = false
    open fun isRegister(s: String): Boolean = false
    open fun isAssemblerInstruction(s: String): Boolean = false
}

private fun isOperator(ch: Char): Boolean = operators.contains(ch)

private fun isBracket(ch: Char): Boolean = ch == '(' || ch == ')' || ch == '{' || ch == '}' || ch == '[' || ch == ']'

private fun errorIncorrectCharLiteral(input: LexerInput): Nothing {
    throw LexerException("Incorrect character literal", input.getLocation())
}

private fun errorIllegalEscape(input: LexerInput): Nothing {
    throw LexerException("Illegal escape", input.getLocation())
}

private fun errorUnexpectedChar(loc: SourceLocation): Nothing {
    throw LexerException("Unexpected char", loc)
}