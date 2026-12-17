package com.ideanotes.pro.math

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class MathResult(
    val normalizedExpression: String,
    val formattedResult: String,
    val numericValue: Double
) {
    /** An unrounded literal for use in a subsequent calculation. */
    val reusableResult: String
        get() = MathExpressionEvaluator.reusableLiteral(numericValue)
}

/**
 * Pure-Kotlin handwritten math normalizer and recursive-descent expression evaluator
 * for IdeaNotes Pro (MyScript-style ink math solving).
 */
object MathExpressionEvaluator {

    // Math previews also receive entire non-math paragraphs from the recognizer.
    private const val MAX_INPUT_LENGTH = 2048
    private const val MAX_NESTING = 48
    private val TRAILING_SOLVE_MARKERS = Regex("""[\s=?]+$""")
    private val UNICODE_SUPERSCRIPT_REGEX = Regex("""[⁺⁻⁰¹²³⁴⁵⁶⁷⁸⁹]+""")
    private val SQRT_PAREN_REGEX = Regex("""√\s*\(""")
    private val SQRT_ATOM_REGEX = Regex(
        """√\s*((?:\d+(?:\.\d+)?|\.\d+)(?:e[+-]?\d+)?|pi\b|e\b)""",
        RegexOption.IGNORE_CASE
    )
    private val CBRT_PAREN_REGEX = Regex("""∛\s*\(""")
    private val CBRT_ATOM_REGEX = Regex(
        """∛\s*([+-]?(?:(?:\d+(?:\.\d+)?|\.\d+)(?:e[+-]?\d+)?|pi\b|e\b))""",
        RegexOption.IGNORE_CASE
    )
    private val PERCENT_OF = Regex("""%\s*of\b\s*""", RegexOption.IGNORE_CASE)
    private val X_MULTIPLY_REGEX = Regex(
        """([\d\)!])(\s*)[xX](\s*)(?=[\d\(]|sqrt\b|cbrt\b|abs\b|sin\b|cos\b|tan\b|log\b|ln\b|pi\b|e\b)""",
        RegexOption.IGNORE_CASE
    )
    private val IMPLICIT_MULT_BEFORE_PAREN = Regex("""([\d\)!])\s*\(""")
    private val IMPLICIT_MULT_AFTER_PAREN = Regex("""\)\s*(\d)""")
    private val IMPLICIT_MULT_BEFORE_IDENT = Regex(
        """([\d\)!])(?!(?<=\d)e[+-]\d)\s*(?=(?:sqrt|cbrt|abs|sin|cos|tan|log|ln|pi|e)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val IMPLICIT_MULT_CONST_PAREN = Regex("""\b(pi|e)\s*\(""", RegexOption.IGNORE_CASE)

    /**
     * Cleans common handwritten OCR quirks before parsing:
     * - strips trailing `=` or `?`
     * - converts `×`, `·`, and `x`/`X` between digits/parens to `*`
     * - converts `÷` to `/`
     * - converts Unicode minus/dashes (`−`, `–`, `—`) to `-`
     * - converts `√144` / `√(9+16)` to `sqrt(144)` / `sqrt(9+16)`
     * - converts `π` to `pi`
     * - inserts explicit `*` for implicit multiplication (`2(3+4)` -> `2*(3+4)`, `3pi` -> `3*pi`)
     */
    fun normalizeOcrMath(raw: String): String = normalize(raw, graph = false)

    private fun normalize(raw: String, graph: Boolean): String {
        if (raw.length > MAX_INPUT_LENGTH) return ""
        var s = raw.trim()
        if (s.isEmpty()) return ""

        // Strip trailing '=' or '?' prompts often written at the end of an equation
        s = s.replace(TRAILING_SOLVE_MARKERS, "").trim()
        if (s.isEmpty()) return ""

        // Normalize Unicode math operators and symbols
        s = s
            .replace('×', '*')
            .replace('·', '*')
            .replace('∙', '*')
            .replace('∗', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace('–', '-')
            .replace('—', '-')
            .replace('！', '!')
            .replace('％', '%')
            .replace("π", "pi")
            .replace("Π", "pi")

        // Convert Unicode superscripts (e.g., 5² -> 5^2, 10⁻³ -> 10^-3)
        // Validate before flattening so 2²3 cannot silently become 2^23.
        for (run in UNICODE_SUPERSCRIPT_REGEX.findAll(s)) {
            val digits = run.value.drop(if (run.value.first() in "⁺⁻") 1 else 0)
            val next = s.getOrNull(run.range.last + 1)
            if (digits.isEmpty() || digits.any { it in "⁺⁻" } ||
                next == '.' || next?.isDigit() == true) return ""
        }
        s = UNICODE_SUPERSCRIPT_REGEX.replace(s) { match ->
            val mapped = buildString(match.value.length) {
                for (ch in match.value) {
                    append(
                        when (ch) {
                            '⁰' -> '0'
                            '¹' -> '1'
                            '²' -> '2'
                            '³' -> '3'
                            '⁴' -> '4'
                            '⁵' -> '5'
                            '⁶' -> '6'
                            '⁷' -> '7'
                            '⁸' -> '8'
                            '⁹' -> '9'
                            '⁺' -> '+'
                            '⁻' -> '-'
                            else -> ch
                        }
                    )
                }
            }
            "^$mapped"
        }

        // Convert square root symbols: √(9+16) -> sqrt(9+16), √144 -> sqrt(144)
        s = SQRT_PAREN_REGEX.replace(s, "sqrt(")
        s = SQRT_ATOM_REGEX.replace(s, "sqrt($1)")

        s = CBRT_PAREN_REGEX.replace(s, "cbrt(")
        s = CBRT_ATOM_REGEX.replace(s, "cbrt($1)")
        // Make "15% of 80" explicit without changing the meaning of "15 % 80".
        s = PERCENT_OF.replace(s, "% * ")

        // Convert 'x' / 'X' used as multiplication between digits/parens/functions
        while (!graph) {
            val next = X_MULTIPLY_REGEX.replace(s, "$1$2*$3")
            if (next == s) break
            s = next
        }

        // Handle implicit multiplication: 2(3+4) -> 2*(3+4), (2+3)(4+5) -> (2+3)*(4+5), 3pi -> 3*pi
        s = IMPLICIT_MULT_BEFORE_PAREN.replace(s, "$1*(")
        s = IMPLICIT_MULT_AFTER_PAREN.replace(s, ")*$1")
        s = IMPLICIT_MULT_BEFORE_IDENT.replace(s, "$1*")
        s = IMPLICIT_MULT_CONST_PAREN.replace(s, "$1*(")

        return s.trim()
    }

    /**
     * Normalizes, parses, and evaluates [rawInput].
     * Returns [Result.failure] on empty/non-math text, syntax errors, division by zero,
     * domain errors, or non-finite results (NaN / Infinite).
     */
    fun evaluate(rawInput: String): Result<MathResult> = runCatching {
        require(rawInput.length <= MAX_INPUT_LENGTH) { "Expression is too long." }
        val normalized = normalizeOcrMath(rawInput)
        require(normalized.isNotBlank()) { "Expression is empty." }

        val tokens = tokenize(normalized)
        require(tokens.isNotEmpty()) { "Expression contains no valid math tokens." }

        val parser = Parser(tokens)
        val rawValue = parser.parse()

        if (!rawValue.isFinite()) {
            throw ArithmeticException("Result is not a finite number.")
        }

        val cleanValue = if (rawValue == 0.0) 0.0 else rawValue

        MathResult(
            normalizedExpression = normalized,
            formattedResult = formatNumber(cleanValue),
            numericValue = cleanValue
        )
    }

    // The graph variable is a primary, never textual substitution. This preserves
    // the sign of the base in x^2 and leaves ordinary OCR multiplication unchanged.
    internal fun graphFunction(expression: String): (Double) -> Double {
        val explicit = expression
            .replace(Regex("""([πΠ]|[pP][iI])(?=[xX])"""), "$1*")
            .replace(Regex("""√\s*[xX]\b"""), "sqrt(x)")
            .replace(Regex("""∛\s*[xX]\b"""), "cbrt(x)")
        val normalized = normalize(explicit, graph = true)
        val tokens = ArrayList<Token>()
        for (token in tokenize(normalized)) {
            val prev = tokens.lastOrNull()
            if ((token.text == "x" && (prev?.type == TokenType.NUMBER ||
                    prev?.type == TokenType.RPAREN || prev?.text == "pi" || prev?.text == "e")) ||
                (prev?.text == "x" && (token.type == TokenType.LPAREN || token.type == TokenType.IDENT))
            ) tokens.add(Token(TokenType.STAR, "*"))
            tokens.add(token)
        }
        require(tokens.isNotEmpty() && tokens.size <= 160)
        return { x -> Parser(tokens, x).parse() }
    }

    internal fun formatNumber(value: Double): String {
        val magnitude = abs(value)
        if (!value.isFinite() || magnitude < 0.001 || magnitude >= 1e15) {
            return reusableLiteral(value)
        }
        return BigDecimal.valueOf(value)
            .setScale(6, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    internal fun reusableLiteral(value: Double): String {
        if (!value.isFinite()) return value.toString()
        if (value == 0.0) return "0"

        val decimal = BigDecimal.valueOf(value).stripTrailingZeros()
        val magnitude = abs(value)
        return if (magnitude >= 1e-6 && magnitude < 1e15) decimal.toPlainString()
        else decimal.toString()
    }

    private enum class TokenType {
        NUMBER,
        IDENT,
        PLUS,
        MINUS,
        STAR,
        SLASH,
        CARET,
        PERCENT,
        FACTORIAL,
        LPAREN,
        RPAREN
    }

    private data class Token(
        val type: TokenType,
        val text: String,
        val numberValue: Double = Double.NaN
    )

    private fun tokenize(input: String): List<Token> {
        val tokens = ArrayList<Token>()
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '+' -> {
                    tokens.add(Token(TokenType.PLUS, "+"))
                    i++
                }
                ch == '-' -> {
                    tokens.add(Token(TokenType.MINUS, "-"))
                    i++
                }
                ch == '*' -> {
                    tokens.add(Token(TokenType.STAR, "*"))
                    i++
                }
                ch == '/' -> {
                    tokens.add(Token(TokenType.SLASH, "/"))
                    i++
                }
                ch == '^' -> {
                    tokens.add(Token(TokenType.CARET, "^"))
                    i++
                }
                ch == '!' -> {
                    tokens.add(Token(TokenType.FACTORIAL, "!"))
                    i++
                }
                ch == '%' -> {
                    tokens.add(Token(TokenType.PERCENT, "%"))
                    i++
                }
                ch == '(' -> {
                    tokens.add(Token(TokenType.LPAREN, "("))
                    i++
                }
                ch == ')' -> {
                    tokens.add(Token(TokenType.RPAREN, ")"))
                    i++
                }
                ch.isDigit() || ch == '.' -> {
                    val start = i
                    var dotCount = 0
                    while (i < n && (input[i].isDigit() || input[i] == '.')) {
                        if (input[i] == '.') dotCount++
                        i++
                    }
                    // Read scientific output as a single literal. A standalone e remains Euler's number.
                    if (i < n && (input[i] == 'e' || input[i] == 'E')) {
                        var exponent = i + 1
                        if (exponent < n && (input[exponent] == '+' || input[exponent] == '-')) exponent++
                        if (exponent < n && input[exponent].isDigit()) {
                            i = exponent
                            while (i < n && input[i].isDigit()) i++
                        }
                    }
                    val numStr = input.substring(start, i)
                    if (dotCount > 1 || numStr == ".") {
                        throw IllegalArgumentException("Invalid number literal: '$numStr'")
                    }
                    val parsed = numStr.toDoubleOrNull()
                        ?: throw IllegalArgumentException("Invalid number literal: '$numStr'")
                    require(parsed.isFinite()) { "Number is too large." }
                    if (parsed == 0.0 && numStr.takeWhile { it != 'e' && it != 'E' }.any { it in '1'..'9' }) {
                        throw ArithmeticException("Number is too small.")
                    }
                    tokens.add(Token(TokenType.NUMBER, numStr, parsed))
                }
                ch.isLetter() -> {
                    val start = i
                    while (i < n && input[i].isLetter()) {
                        i++
                    }
                    val ident = input.substring(start, i)
                    tokens.add(Token(TokenType.IDENT, ident.lowercase(Locale.US)))
                }
                else -> {
                    throw IllegalArgumentException("Unexpected character '$ch' in expression.")
                }
            }
        }
        return tokens
    }

    /**
     * Recursive-descent grammar:
     *   expression     := term ( ('+' | '-') term )*
     *   term           := unary ( ('*' | '/' | binary '%') unary )*
     *   unary          := ('+' | '-') unary | power
     *   power          := postfix ( '^' unary )?     // right-associative
     *   postfix        := primary '!'? ( postfix '%' )*
     *   primary        := NUMBER | '(' expression ')' | constant | function '(' expression ')'
     */
    private class Parser(private val tokens: List<Token>, private val x: Double? = null) {
        private var pos: Int = 0
        private var depth = 0

        fun parse(): Double {
            val result = parseExpression()
            if (pos < tokens.size) {
                throw IllegalArgumentException("Unexpected token '${tokens[pos].text}' at position $pos.")
            }
            return result
        }

        private fun peek(offset: Int = 0): Token? {
            val idx = pos + offset
            return if (idx in tokens.indices) tokens[idx] else null
        }

        private fun consume(): Token {
            if (pos >= tokens.size) {
                throw IllegalArgumentException("Unexpected end of expression.")
            }
            return tokens[pos++]
        }

        private fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                when (peek()?.type) {
                    TokenType.PLUS -> {
                        consume()
                        left += parseTerm()
                    }
                    TokenType.MINUS -> {
                        consume()
                        left -= parseTerm()
                    }
                    else -> return left
                }
                if (!left.isFinite()) throw ArithmeticException("Arithmetic overflow.")
            }
        }

        private fun checkedResult(result: Double, canBeZero: Boolean): Double {
            if (result == 0.0 && !canBeZero) throw ArithmeticException("Arithmetic underflow.")
            return result
        }

        private fun parseTerm(): Double {
            var left = parseUnary()
            while (true) {
                when (peek()?.type) {
                    TokenType.STAR -> {
                        consume()
                        val right = parseUnary()
                        left = checkedResult(left * right, left == 0.0 || right == 0.0)
                    }
                    TokenType.SLASH -> {
                        consume()
                        val right = parseUnary()
                        if (right == 0.0) {
                            throw ArithmeticException("Division by zero.")
                        }
                        left = checkedResult(left / right, left == 0.0)
                    }
                    TokenType.PERCENT -> {
                        consume()
                        val right = parseUnary()
                        if (right == 0.0) {
                            throw ArithmeticException("Modulo by zero.")
                        }
                        left %= right
                    }
                    else -> return left
                }
                if (!left.isFinite()) throw ArithmeticException("Arithmetic overflow.")
            }
        }

        // Every recursive descent through powers, signs, functions or groups
        // passes here. Flat sums and products remain iterative.
        private fun parseUnary(): Double {
            require(++depth <= MAX_NESTING) { "Expression is nested too deeply." }
            val result = when (peek()?.type) {
                TokenType.PLUS -> {
                    consume()
                    parseUnary()
                }
                TokenType.MINUS -> {
                    consume()
                    -parseUnary()
                }
                else -> parsePower()
            }
            depth--
            return result
        }

        private fun parsePower(): Double {
            val base = parsePostfix()
            if (peek()?.type == TokenType.CARET) {
                consume()
                val exponent = parseUnary()
                val powered = base.pow(exponent)
                if (!powered.isFinite()) {
                    throw ArithmeticException("Power result is not finite.")
                }
                return checkedResult(powered, base == 0.0)
            }
            return base
        }

        private fun parsePostfix(): Double {
            var value = parsePrimary()
            if (peek()?.type == TokenType.FACTORIAL) {
                consume()
                // 170! is the largest factorial representable as a finite Double.
                require(value in 0.0..170.0 && value % 1.0 == 0.0) {
                    "Factorial needs a whole number from 0 through 170."
                }
                var product = BigInteger.ONE
                for (factor in 2..value.toInt()) {
                    product = product.multiply(BigInteger.valueOf(factor.toLong()))
                }
                value = product.toDouble()
            }
            while (peek()?.type == TokenType.PERCENT && !isBinaryModuloFollowing()) {
                consume()
                value = checkedResult(value / 100.0, value == 0.0)
            }
            return value
        }

        /**
         * Disambiguates binary modulo (`10 % 3`, `17 % (2+3)`) from postfix percentage (`50%`, `200 * 15%`, `50% + 10`).
         */
        private fun isBinaryModuloFollowing(): Boolean {
            val afterPercent = peek(1)?.type ?: return false
            return afterPercent == TokenType.NUMBER ||
                afterPercent == TokenType.IDENT ||
                afterPercent == TokenType.LPAREN
        }

        private fun parsePrimary(): Double {
            val token = peek() ?: throw IllegalArgumentException("Unexpected end of expression.")
            return when (token.type) {
                TokenType.NUMBER -> {
                    consume()
                    token.numberValue
                }
                TokenType.LPAREN -> {
                    consume()
                    val inner = parseExpression()
                    val closing = peek()
                    if (closing?.type != TokenType.RPAREN) {
                        throw IllegalArgumentException("Missing closing parenthesis ')'.")
                    }
                    consume()
                    inner
                }
                TokenType.IDENT -> {
                    consume()
                    when (token.text) {
                        "x" -> requireNotNull(x) { "Unknown identifier 'x'." }
                        "pi" -> Math.PI
                        "e" -> Math.E
                        "sqrt", "cbrt", "abs", "sin", "cos", "tan", "log", "ln" -> {
                            val open = peek()
                            if (open?.type != TokenType.LPAREN) {
                                throw IllegalArgumentException("Function '${token.text}' requires parentheses.")
                            }
                            consume()
                            val arg = parseExpression()
                            val close = peek()
                            if (close?.type != TokenType.RPAREN) {
                                throw IllegalArgumentException("Missing closing parenthesis for '${token.text}'.")
                            }
                            consume()
                            evaluateFunction(token.text, arg)
                        }
                        else -> throw IllegalArgumentException("Unknown identifier '${token.text}'.")
                    }
                }
                else -> throw IllegalArgumentException("Unexpected token '${token.text}'.")
            }
        }

        // Only snap exact quarter turns. At large angles floating point spacing can mask offsets.
        private fun isExactTrigZero(arg: Double, oddQuarterTurn: Boolean): Boolean {
            val quarterTurn = Math.PI / 2.0
            // Keep platform trig where adjacent inputs are more than a microradian apart.
            if (!arg.isFinite() || Math.ulp(arg) > 1e-6) return false
            val turns = Math.rint(arg / quarterTurn)
            return arg == turns * quarterTurn &&
                (abs(turns % 2.0) == 1.0) == oddQuarterTurn
        }

        private fun evaluateFunction(name: String, arg: Double): Double {
            return when (name) {
                "sqrt" -> {
                    if (arg < 0.0) throw ArithmeticException("Square root of negative number.")
                    sqrt(arg)
                }
                "cbrt" -> Math.cbrt(arg)
                "abs" -> abs(arg)
                "sin" -> if (isExactTrigZero(arg, false)) 0.0 else sin(arg)
                "cos" -> if (isExactTrigZero(arg, true)) 0.0 else cos(arg)
                "tan" -> when {
                    isExactTrigZero(arg, true) ->
                        throw ArithmeticException("Tangent is undefined at odd multiples of pi/2.")
                    isExactTrigZero(arg, false) -> 0.0
                    else -> tan(arg)
                }
                "log" -> {
                    if (arg <= 0.0) throw ArithmeticException("Logarithm of non-positive number.")
                    log10(arg)
                }
                "ln" -> {
                    if (arg <= 0.0) throw ArithmeticException("Natural log of non-positive number.")
                    ln(arg)
                }
                else -> throw IllegalArgumentException("Unsupported function '$name'.")
            }
        }
    }
}
